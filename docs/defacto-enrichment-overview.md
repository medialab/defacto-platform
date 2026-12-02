# defacto-enrichment-public: overview

This document summarises what the médialab's [`defacto-enrichment-public`](https://github.com/medialab/defacto-enrichment-public) repository is for, the data it handles, how its processes work, and how it connects to the DE FACTO platform (`defacto-platform`, the XWiki application behind https://defacto-observatoire.fr/). It was written from the sources: `defacto-enrichment` 0.0.x pinned to `minall` 0.2.6, `compile-rss` 0.0.1, and the `defacto-platform` checkout at commit `314ea47`. Paths in it are relative to `defacto-enrichment-public` unless they name a platform page.

## General objectives

DE FACTO is a French digital media observatory, part of the European EDMO network, run by Sciences Po (médialab), AFP, CLEMI and XWiki SAS. The platform aggregates fact-checks published by French media and republishes them, with their ClaimReview metadata, as pages, a JSON export and an RSS feed.

This repository, maintained by the Sciences Po médialab, adds **circulation data** to those fact-checks:

- For each claim a fact-check reviews, it describes the **appearances** of that claim online (the social media post, video, channel or article where the claim was made): type, title, text, author, dates, and engagement counts such as shares, likes, comments and views.
- For each **fact-check article** itself, it measures how far it travelled (share and comment counts across platforms).
- It writes the result back in the same JSON-LD ClaimReview structure it received, so the platform can store it without a format conversion. Where schema.org has no property for a social media measure, it uses `defacto:` extensions, documented in the AFP-Medialab `defacto-rss` repository (`Defacto_rss.adoc`) and, per content type, in `schemas/schema.adoc`.
- It keeps the best data ever collected for a URL, even after the post is deleted and the platforms stop returning metadata for it (the `compile-rss` tool).

The actual collection is delegated to the médialab's [`minall`](https://github.com/medialab/minall) library, which wraps the platform clients of [`minet`](https://github.com/medialab/minet). This repository is the adapter between the DE FACTO data model and `minall`.

## Repository layout

| Path | Content |
|---|---|
| `defacto-enrichment/` | The `defacto-enrichment` Python package and CLI: flatten, enrich, rebuild. |
| `defacto-enrichment/defacto_enrichment/types/` | The three record types (`FactCheck`, `Appearance`, `SharedContent`) and their JSON and CSV conversions. |
| `defacto-enrichment/badge/` | Script and SVG badge showing the remaining Buzzsumo API quota. |
| `defacto-enrichment/tests/` | Unit tests for flatten and rebuild, run by `.github/workflows/test.yml`. |
| `compile-rss/` | The `defcomp` CLI, which merges successive enrichment outputs into one dataset. |
| `schemas/` | AsciiDoc description of the appearance schema per content type, an example appearance, and the URL decision tree. |
| `.github/workflows/update-badge.yml` | Daily job that refreshes the Buzzsumo badge and commits it (the source of the many "update badge" commits). |

## Data structures

### Input: the platform export

The enrichment takes a JSON object whose `data` key holds an array of fact-checks (a bare array is also accepted). `DataStream`/`verify_data` in `flatten/main.py` require these keys on each item:

```json
{
  "id": "Medias.Factuel.Fact-checks.Some-fact-check.WebHome",
  "url": "<DE FACTO page URL>",
  "datePublished": "<publication date>",
  "isBasedOnUrl": "<URL of the original article on the media's site>",
  "claimReviews": [
    {
      "@type": "ClaimReview",
      "claimReviewed": "...",
      "reviewRating": {"ratingValue": "1", "alternateName": "Faux"},
      "itemReviewed": {
        "@type": "Claim",
        "appearance": [{"url": "<URL where the claim appeared>"}]
      }
    }
  ]
}
```

`itemReviewed.appearance` may be a single object or a list. The platform export also carries `title`, `provider`, `leadParagraph`, `authors`, `topics`, `keywords`, `image` and `interactionStatistic`. The enrichment passes them through untouched.

### Intermediate: three flat records

Flattening turns the nested JSON into three CSV files under `./data/`, one per record type. The types are `casanova` `TabularRecord` dataclasses, each with `from_json`, `as_csv_dict_row`, `from_csv_dict_row` and `to_json`.

| Record | File | Key | One row per | Main fields |
|---|---|---|---|---|
| `FactCheck` | `fact_checks.csv` | `exact_url` (= `isBasedOnUrl`) | fact-check article | mean rating of its claim reviews, `date_published`, share/comment/like counts per platform |
| `Appearance` | `appearances.csv` | `exact_url` (the appearance URL) | appearance of a claim | `clean_url` (trimmed, validated), the claim's rating, `work_type`, `domain`, `title`, `text`, `keywords`, `hashtags`, dates, `creator_*` fields and creator counters, engagement counts |
| `SharedContent` | `shared_content.csv` | (`post_url`, `content_url`) | media item embedded in a post | `media_type`, `height`, `width` |

Engagement counts are one integer column per (service, action) pair: `facebook_share`, `youtube_watch`, `reddit_engagement` and so on. List fields are joined with `|` in the CSV.

### Output: the enriched export

`./data/enriched-urls.json` is the input object, with:

- each appearance replaced by a schema.org `CreativeWork` (`@type` such as `SocialMediaPosting`, `VideoObject`, `WebPage` or `Article`; `isPartOf`, `headline`, `text`, `datePublished`, `creator`, `interactionStatistic`), and a `sharedContent` array where media were found;
- an `interactionStatistic` array at the root of each fact-check.

Every count is an `InteractionCounter`:

```json
{
  "@type": "InteractionCounter",
  "interactionType": "ShareAction",
  "interactionService": {"@type": "WebSite", "name": "Facebook"},
  "userInteractionCount": 1234
}
```

The `defacto:` extensions in use are `defacto:EngagementAction` (Reddit), `defacto:Hashtags`, `defacto:SocialMediaAccount`, and `defacto:dateCreated` / `defacto:locationCreated` on creators.

## Key processes

### 1. Enrichment run (`defacto-enrichment`)

`main.main()` runs the four steps of `App` in order.

```mermaid
graph LR
  A["Platform export<br/>(JSON from $ENDPOINT,<br/>or --datafile .json/.xml)"] --> B["flatten_export<br/>3 CSV files"]
  B --> C["enrichment<br/>minall, 2 passes"]
  C --> D["rebuild_export<br/>CSV into in-memory SQLite,<br/>merged back into the JSON"]
  D --> E["data/enriched-urls.json"]
```

1. **Acquire** (`get_data.parse_input_data`). Reads `--datafile` (JSON, or an RSS XML file converted by `rss2json`), or else fetches the URL in the `ENDPOINT` environment variable.
2. **Flatten** (`flatten.flatten`). Validates the structure, then writes one `FactCheck` row per fact-check with a non-empty `isBasedOnUrl`, one `Appearance` row per appearance with a valid URL, and one `SharedContent` row per media item already attached to an appearance.
3. **Enrich** (`App.enrichment`). Runs `minall` twice: on `appearances.csv` with every collector and shared-content collection on, then on `fact_checks.csv` with Buzzsumo only (share counts for the article URL). `minall` picks the collectors by URL type, following `schemas/examples/decision-tree.md`: the YouTube API for videos and channels, CrowdTangle for Facebook posts, scraping for web articles, and Buzzsumo for cross-platform share counts on every URL. API credentials come from a minet configuration (YAML file, parsed object or environment variables). The enriched CSVs `minall` writes to `data/minall-output/` replace the flattened ones.
4. **Rebuild** (`rebuild.rebuild`). Loads the three enriched CSVs into an in-memory SQLite database, walks the original JSON again, and for each fact-check and appearance whose URL matches a row, overwrites it with the record's `to_json()`.

### 2. Compiling the enrichment history (`defcomp`)

A URL enriched today may return nothing next month if the post is deleted, so a later `enriched-urls.json` can hold less than an earlier one. `defcomp` keeps the best of all versions:

- `defcomp get-history --repo <git repo> --relative-file-name data/enriched-urls.json --output <dir>` writes every committed version of the file as `<date>_<commit>.json`.
- `defcomp add --output <dir> <file>` copies a single version into the same folder, prefixed with its modification date.
- `defcomp flatten -d <dir> -o <out>` flattens each version with `defacto-enrichment`'s `flatten`, then upserts the rows into SQLite tables keyed like the records above, with `COALESCE(excluded.col, col)`: a new non-empty value replaces the stored one, and an empty value keeps it. Read the second item under Known issues before relying on its output.

### 3. Monitoring and tests

`update-badge.yml` queries the remaining Buzzsumo quota every day at 12:00 UTC and commits `badge/badge.svg` when it changes. `test.yml` runs the flatten and rebuild unit tests on every push that touches the package or its tests.

## Relation to defacto-platform

`defacto-platform` is an XWiki application, packaged as XAR modules. Each fact-check is a wiki page carrying an `XWiki.DeFacto.FactCheck.FactCheckClass` object (title, `link` to the original article, `pdate`, media, themes, `interactionStatistic`, ...) and an `XWiki.DeFacto.Review.ClaimReviewClass` object whose `json` property holds the ClaimReview array. The two repositories exchange data in a round trip, and neither of them schedules it: each hand-off is a manual step.

```mermaid
graph TD
  P["defacto-platform<br/>fact-check pages<br/>FactCheckClass + ClaimReviewClass"] -->|"XWiki.DeFacto.FactCheck.Export<br/>JSON, ?key=defacto.api.key"| E["defacto-enrichment<br/>(médialab)"]
  E -->|"enriched-urls.json uploaded as an attachment of<br/>XWiki.DeFacto.FactCheck.Enrichment.ScPo"| S["XWiki.DeFacto.FactCheck.Enrichment.EnrichmentScript<br/>?action=run"]
  S -->|"writes ClaimReviewClass.json<br/>and FactCheckClass.interactionStatistic"| P
  P -->|"FactCheckSheet"| V["Fact-check page shows the appearance,<br/>its text and its interaction counts"]
```

1. **Platform to enrichment.** The `XWiki.DeFacto.FactCheck.Export` page (Groovy) serves all visible fact-checks as `{"data": [...]}` when the request's `key` parameter matches `defacto.api.key` in `xwiki.cfg`. That URL is what `ENDPOINT` points to. Each item's `id` is the serialized page reference, the key used to find the page again on the way back. The platform's RSS feed (`XWiki.DeFacto.FactCheck.Rss`) is the other possible input.
2. **Enrichment to platform.** The resulting JSON is attached to `XWiki.DeFacto.FactCheck.Enrichment.ScPo.WebHome`. An administrator opens `XWiki.DeFacto.FactCheck.Enrichment.EnrichmentScript` with `?action=run`. For each item, the script resolves `id` to a page, replaces `ClaimReviewClass.json` with the enriched `claimReviews`, stores the item's `interactionStatistic` in `FactCheckClass.interactionStatistic`, and saves the page with the comment "Statistics enrichment" if anything changed. A sibling page, `Enrichment.AFP`, lists enrichment files supplied by AFP.
3. **Display.** `FactCheckSheet` reads the stored ClaimReview JSON, and for each appearance that has interaction statistics shows its URL, its text and its counts on the fact-check page.

Since the enriched appearances live inside `ClaimReviewClass.json`, the next export carries them back to the enrichment. That is why `rebuild` updates appearances in place rather than adding a separate structure.

## Known issues

Each item below was checked against the code.

1. **Fact-check statistics do not survive a round trip.** `EnrichmentScript` writes them to `FactCheckClass.interactionStatistic`, but `Export` reads `object.getValue('locations')` to fill `interactionStatistic`. A stored value is therefore never exported again. Appearance statistics are not affected, since they travel inside the ClaimReview JSON. Check: `grep -n "getValue('locations')" Export.xml` in the platform.
2. **`defcomp flatten` outputs only the last version.** `combine_files` renames the temporary CSVs, which hold the last file it flattened, instead of exporting the coalesced SQLite tables, and `Compiler.export` is an empty stub. The merging the tool exists for is computed and then discarded.
3. **Hashtags are lost on rebuild.** `Appearance.to_json` writes the key `defacto:Hashtasg`, while `from_json` reads `defacto:Hashtags`.
4. **Wrong creator fields on rebuild.** In `Appearance.to_json`, the creator's `identifier` is taken from the post's `identifier` and the creator's `url` from the post's `exact_url`, instead of `creator_identifier` and `creator_url`.
5. **The `.xml` input cannot be flattened.** `rss2json` produces items with only `id` and `claim-review`, which fail `verify_data`'s required keys (`url`, `isBasedOnUrl`, `datePublished`, `claimReviews`).
6. **Conflicting `minall` pins.** `compile-rss/setup.py` requires `minall` at `v0.0.12` and also `defacto-enrichment`, which requires `minall` at `0.2.6`. pip cannot satisfy both.
7. **`EnrichmentScript` is single-use.** The attachment name (`data-scpo-medialab-2024-05-19_014813.json`) is hardcoded, and only the first 2000 items are processed. Each new delivery needs a code edit.
8. **Facebook collection depends on a closed API.** Facebook post metadata comes from CrowdTangle, which Meta shut down in August 2024, after this repository's last functional commit (July 2024). Facebook appearances now only get Buzzsumo's share counts, if anything.
