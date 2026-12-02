# Fact-check database and enrichment

This document describes how the DE FACTO fact-check database is generated from the wiki, how the Sciences Po médialab enriches it, and how the enrichment is written back into the fact-checks. The structures involved (pages, `FactCheckClass`, `ClaimReviewClass`, the ClaimReview JSON, the export record) are described in [fact-check-data-structures.md](fact-check-data-structures.md), and the import that feeds the database in [rss-feed-importer.md](rss-feed-importer.md).

It describes the working tree of `wikis/main` as exported from the live wiki, including changes not yet committed, and the medialab's [`defacto-enrichment-public`](https://github.com/medialab/defacto-enrichment-public) repository as cloned next to this one.

## Overview

The database is not a separate store: it is the set of published fact-check pages in the wiki. It leaves the wiki through two outputs, an export endpoint and an RSS feed, and the enrichment is a round trip from the export back into the pages.

```mermaid
flowchart LR
  feeds[Partner RSS feeds<br>pivot format] --> importer[RssFeedImporter]
  importer --> pages[(Fact-check pages<br>FactCheckClass +<br>ClaimReviewClass)]
  editors[Editors: review,<br>publish] --> pages
  pages --> export[Export<br>JSON / CSV]
  pages --> rss[FactCheck/Rss<br>outgoing RSS]
  export --> enrich[defacto-enrichment<br>flatten, minall, rebuild]
  enrich --> json[enriched JSON]
  json -->|attached to<br>Enrichment.ScPo| script[EnrichmentScript]
  script --> pages
```

1. Partner feeds are imported into hidden pages, which editors review and publish.
2. `Export` serialises the published pages into one JSON document (or CSV).
3. The medialab's `defacto-enrichment` tool reads that JSON, collects audience and metadata for every claim appearance and for every fact-check article, and writes an enriched JSON of the same shape.
4. The enriched JSON is uploaded as an attachment to `XWiki.DeFacto.FactCheck.Enrichment.ScPo`, and `EnrichmentScript` copies the enriched parts back into each page.

Because the next export carries the enriched ClaimReviews, each round of enrichment starts from the previous one and refreshes it.

## Generating the database

### The Export endpoint

`XWiki.DeFacto.FactCheck.Export` (titled "Export des données au format JSON") is a Groovy page with a required programming right. It answers only when the request's `key` parameter equals `defacto.api.key` from `xwiki.cfg`, and shows an information box otherwise.

| Parameter | Values | Effect |
| --- | --- | --- |
| `key` | the API key | Required. |
| `format` | `json` (default), anything else means CSV | Output format. |
| `body` | `true` | Adds each fact-check's rendered body (chapeau and content, XHTML) as `body`. JSON only. |

The endpoint writes the response itself, as `application/json` or `text/csv` in UTF-8, and finishes the request, so it is used through `/xwiki/bin/get/XWiki/DeFacto/FactCheck/Export?key=...`.

### Selection

One HQL query selects the database: every page with a `FactCheckClass` object that is **not hidden**, whose reference does not start with `Medias.FTVI.`, ordered by `pdate`, latest first. Not hidden means published (see [the lifecycle](fact-check-data-structures.md#lifecycle)), so drafts never reach the database. FTVI fact-checks are excluded on purpose, without a comment saying why. There is no paging: every published fact-check is exported in one response.

### Record construction

Each page becomes one record of the shape described in [The export record](fact-check-data-structures.md#the-export-record). The ClaimReviews get the most work:

- `ClaimReviewClass.json` is parsed, and a single object is wrapped in an array, so `claimReviews` is always a list.
- A ClaimReview with an empty `url` gets the DE FACTO page URL.
- A string `appearance` is turned into `{ "url": "..." }`, the object form the enrichment expects.
- When `json` is empty but `claimReviewed` is not (fact-checks created by hand or edited in the form), one ClaimReview is rebuilt from the flat fields.

The document ends with `"meta": { "schema": "0.2" }`, the version of the export format.

### CSV variant

With `format=csv`, each fact-check becomes one row: media, ID, title, DE FACTO URL, original URL, DE FACTO publication date, then appearance, claim, rating value and rating label for each ClaimReview, up to five. The CSV is serialised by `services.defactoCsvExporter`, a script component that `XWiki.DeFacto.FactCheck.CsvExporter` used to define. That page is deleted in the working tree, so the CSV export works only while the component is still installed in the live wiki (see [Known issues](#known-issues)).

### Outgoing RSS feed

`XWiki.DeFacto.FactCheck.Rss` is the platform's own fact-check feed, in the pivot format, for EDMO and other aggregators. It lists the published fact-checks, latest first, optionally restricted to one media (`media=<page reference>`). It returns 20 items by default, and `limit=<n>` with the API key returns more (#227). Each item carries the DE FACTO URL, the chapeau as `description`, the header image as `enclosure`, `schema:provider`, `schema:inLanguage` and a `schema:review` rebuilt from the flat ClaimReview fields. Shared code (channel, entries, output) is in `XWiki.DeFacto.RssUtils`, which only includes pages that guests can view. The enrichment tool can also read such a feed instead of the export (`rss2json` in `get_data.py`), but the result carries only `id` and `claim-review`, too little for the rest of the pipeline.

## Producing the enrichment

The enrichment is run by the médialab outside the platform, with the `defacto-enrichment` package of [`defacto-enrichment-public`](https://github.com/medialab/defacto-enrichment-public). It relies on [`minall`](https://github.com/medialab/minall), which uses the platform API clients of [`minet`](https://github.com/medialab/minet) (and Buzzsumo) to collect data about URLs. [defacto-enrichment-overview.md](defacto-enrichment-overview.md) describes that repository, its data structures and processes, and its known issues.

### Input

`get_data.parse_input_data` takes the export either from a file (`--datafile export.json`, or an RSS `.xml`) or, by default, from the URL in the `ENDPOINT` environment variable, which is the Export URL with its key. It requires the `data` key. `flatten.verify_data` checks that each record has `id`, `url`, `isBasedOnUrl`, `datePublished` and `claimReviews`.

### Steps

`App` in `defacto_enrichment/main.py` runs three steps, writing to a `data/` directory under the current one:

| Step | Code | Result |
| --- | --- | --- |
| Flatten | `App.flatten_export`, `flatten.flatten` | Three CSV files: `fact_checks.csv` (one row per record with an `isBasedOnUrl`), `appearances.csv` (one row per ClaimReview appearance with a valid URL), `shared_content.csv` (media shared in appearances). |
| Enrich | `App.enrichment` | `minall` runs twice. On `appearances.csv` with every collector: platform metadata, creator, interaction counts and shared content. On `fact_checks.csv` with Buzzsumo only: how the fact-check article circulated. |
| Rebuild | `App.rebuild_export`, `rebuild.rebuild` | The CSV files are loaded into an in-memory SQLite database and joined back onto the JSON by URL. The result is written to `data/enriched-urls.json`. |

### What the enrichment adds

The enriched JSON keeps the export's shape and adds two layers.

**On each fact-check record**, `interactionStatistic` is set to the article's own audience, an array of `InteractionCounter` built by `FactCheck.to_json` from the Buzzsumo counts on `isBasedOnUrl` (Facebook comments, likes and shares, Pinterest, Twitter, TikTok, Reddit, YouTube).

**On each appearance**, in `claimReviews[].itemReviewed.appearance`, `Appearance.to_json` adds, when the platform provides them:

- the work's type (`@type`, such as `SocialMediaPosting` or `VideoObject`), its site (`isPartOf`), `identifier`, `datePublished`, `dateModified`, `headline`, `keywords`, `defacto:Hashtasg`, `duration`, `countryOfOrigin`, `abstract` and `text`,
- its `creator`: type, name, URL, identifier, `defacto:dateCreated`, `defacto:locationCreated`, and the account's own `interactionStatistic` (followers, subscribers, videos created),
- its `interactionStatistic`: shares, likes, comments, views per platform,
- `sharedContent`: the images and videos the post shares.

Use case 5 of the [pivot format](defacto-fact-checking-pivot-format-1.1.md) is an enriched record. The JSON terms are specified in the pivot format's `schema:review` chapter and in the repository's `schemas/schema.adoc`.

## Integrating the enrichment

### Delivery

The space `XWiki.DeFacto.FactCheck.Enrichment` is the drop zone. Its preferences grant view and edit to `XWiki.ConsortiumGroup`, and its `ScPo` sub-space grants edit to the médialab's account `XWiki.scpomedialab`, which uploads the enriched JSON as an attachment of `XWiki.DeFacto.FactCheck.Enrichment.ScPo.WebHome`. That page lists its attachments, latest first. The `AFP` sub-space is a similar attachment page for AFP. The attachments are wiki data and are not in the XAR.

### EnrichmentScript

`XWiki.DeFacto.FactCheck.Enrichment.EnrichmentScript` applies one delivery. It is run by opening the page with `action=run`. The attachment it reads is **written in the script**, currently `data-scpo-medialab-2024-05-19_014813.json`, so applying a new delivery means editing the script to name the new file.

For each record of the attachment, the script:

1. resolves the record's `id` (such as `Medias/20-Minutes/Fact-checks/<Name>`) to a page reference and loads the page,
2. replaces `ClaimReviewClass.json` with the record's `claimReviews`, pretty-printed, when it differs from the stored value,
3. replaces `FactCheckClass.interactionStatistic` with the record's `interactionStatistic`, pretty-printed, when the record has one and it differs,
4. saves the page with the comment "Statistics enrichment" when either changed, and prints a table row `Updated` or `Not updated` with a link to the page.

The script processes the first 2000 records only (`index < 2000`). The previous version processed records from index 1000 on, which suggests a large delivery is applied in slices by editing that test.

What the enrichment changes, and what it leaves alone:

| Data | Changed by the enrichment |
| --- | --- |
| `ClaimReviewClass.json` | Replaced by the enriched ClaimReviews. |
| `FactCheckClass.interactionStatistic` | Replaced by the article's audience. |
| Flat `ClaimReviewClass` fields (`claimReviewed`, rating, author, appearance URL) | No. They keep what the import or the editor set. |
| Page content, chapeau, images, tags, themes | No. |
| Page publication state, `pdate` | No. A save does not touch them. |

### Where the enrichment shows

| Consumer | Uses the enrichment |
| --- | --- |
| Fact-check page (`FactCheckSheet`) | Yes: for each ClaimReview whose appearance has an `interactionStatistic`, a statistics box with the appearance URL, its text and one line per counter. Labels are `<service> : <interaction type>`, with a translation for `Twitter : ShareAction`. The box appears only when `json` is an array, which is the case after enrichment. |
| Export | Yes for `claimReviews`, which are passed through. No for the article's `interactionStatistic`, read from the wrong field. |
| Outgoing RSS, JSON-LD in the page head | No: both rebuild the ClaimReview from the flat fields. |

## Historical backfill

`XWiki.DeFacto.FactCheck.MetadataImporter` is a one-off tool from early 2022 for AFP Factuel. Run with `action=run`, it reads `factchecks_merge_afp_defacto.json` from `Administration.Data.WebHome` (a copy is attached to the MetadataImporter page itself), and for the first 200 records sets the ClaimReview fields and JSON from the merged AFP data and rewrites `link` to the new Factuel URL scheme for articles published after 21 January 2022. It is kept for reference: the importer now does both at import time.

## Known issues

| Issue | Effect | Fix |
| --- | --- | --- |
| `Export` reads `interactionStatistic` from `object.getValue('locations')`, since commit `314ea47` (#236). | The article-level statistics written by the enrichment never reach the export: `interactionStatistic` is `null`, unless a page's `locations` happens to contain `InteractionCounter`. | Read `getValue('interactionStatistic')`. |
| The fallback ClaimReview in `Export` reads `getValue('reviewRatingAlternateName"')`, with a stray quote. | Fact-checks without `json` are exported with `alternateName: null`. | Remove the quote. |
| The CSV header repeats `Rating value 3`, `4` and `5` where `Rating label` is meant. | Misleading column names for the third to fifth ClaimReviews. | Rename the columns. |
| `CsvExporter.xml`, which defined `services.defactoCsvExporter`, is deleted in the working tree. | Once the XAR is installed on a wiki without the component, `format=csv` shows the export error box. | Restore the page, or serialise the CSV in `Export`. |
| `EnrichmentScript` names the attachment in its code. | Each delivery needs a code edit by someone with programming right. | Take the attachment name as a parameter, or use the latest attachment of `ScPo`. |
| `EnrichmentScript` and `MetadataImporter` change pages on a GET with `action=run` and no CSRF token. | A consortium member who follows a crafted link re-applies a delivery without meaning to. The data is the trusted attachment, so the harm is limited to unwanted page versions. | Require `services.csrf.isTokenValid`, as `RssFeedImporter` does. |
| The flat ClaimReview fields are not updated by the enrichment. | The page head's JSON-LD and the outgoing RSS keep publishing the partner's original ClaimReview, while the page view and the export show the enriched one. | Either accept this as the split between "published by the partner" and "enriched by DE FACTO", or regenerate the flat fields from the first enriched ClaimReview. |
