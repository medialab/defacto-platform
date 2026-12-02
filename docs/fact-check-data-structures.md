# Fact-check data structures

This document describes the data structures that hold a fact-check on the DE FACTO platform: the wiki pages and XClasses, the ClaimReview JSON stored in them, and the export record built from them. It is the canonical description of these structures: [rss-feed-importer.md](rss-feed-importer.md) and [fact-check-database-and-enrichment.md](fact-check-database-and-enrichment.md) refer to it rather than repeating it.

It describes the working tree of `wikis/main` as exported from the live wiki, including changes not yet committed.

## Overview

A fact-check is one wiki page carrying two objects: a `FactCheckClass` object for the article and a `ClaimReviewClass` object for the claim it checks. The claim data exists in two forms on that object: a few flat fields for display, editing and search, and the full schema.org JSON-LD in its `json` property. Flat fields and JSON are not kept in sync: the importer fills both, editors change the fields, and the enrichment changes only the JSON.

```
Medias.<Media>.WebHome                       MediaClass (feed, site, logo, ...)
Medias.<Media>.RssAccount                    username:password for an authenticated feed (optional)
Medias.<Media>.Fact-checks.<Name>.WebHome    one fact-check
    FactCheckClass                           the article
    ClaimReviewClass                         the claim: flat fields + json (ClaimReview JSON-LD)
    XWiki.TagClass                           editorial tags (keywords)
    attachments                              header image and body images
```

`<Name>` is derived from the article title (see [rss-feed-importer.md](rss-feed-importer.md#processing-pipeline)). The media pages are wiki content, created from `XWiki.DeFacto.Media.MediaTemplate`, and are not shipped in the XAR.

## MediaClass

`XWiki.DeFacto.Media.MediaClass`, on each media's home page, describes a partner.

| Field | Type | Meaning |
| --- | --- | --- |
| `feed` | String | URL of the media's fact-check RSS feed. A media without one cannot be imported. |
| `site` | String | Home page of the media's site, used to make relative links absolute. |
| `logo` | String | Logo. |
| `copyright` | TextArea | Copyright notice. |
| `notice` | TextArea | Notice shown on the media page. |
| `title`, `description` | Computed | Placeholders with no script. |

## FactCheckClass

`XWiki.DeFacto.FactCheck.FactCheckClass` describes the fact-check article. The *Set by* column says who writes each field: the importer (`RssFeedImporter`), an editor (the edit form of `FactCheckSheet`), the publish action (`Publish`) or the enrichment (`EnrichmentScript`).

| Field | Type | Meaning | Set by |
| --- | --- | --- | --- |
| `media` | DBList on `MediaClass` pages (multi-select, relational) | The media that published the fact-check, as a page reference such as `Medias.Factuel.WebHome`. | importer, `Create` |
| `guid` | String | The feed item's `guid`. | importer |
| `link` | String | URL of the original article on the media's site. Exported as `isBasedOnUrl`, and the target of the canonical URL (`FactCheckCanonicalUrlUIX`). | importer |
| `pdate` | Date (`dd/MM/yyyy HH:mm`) | Publication date. Set from the feed's `pubDate` at import, then **overwritten with the current date on publication**, so a published fact-check carries its DE FACTO publication date. Named `pdate` because `publishedDate` caused a storage issue. | importer, publish |
| `updateDate` | Date | Update date, shown as "Mis à jour le". | editor |
| `published` | Boolean | `0` until an editor publishes the page. Goes with the page's hidden flag. | importer, publish |
| `chapeau` | TextArea (XWiki 2.1) | Lead paragraph, from the feed's `description`. | importer, editor |
| `contentHtml` | TextArea | The feed's original HTML body, kept for reference. The rendered body is the page content. | importer |
| `authors` | TextArea | Author names as given by the feed. | importer, editor |
| `subtitle` | String | Subtitle. | editor |
| `headerImage` | String | File name of the attached header image. | importer, editor |
| `headerImageCaption` | TextArea (fully rendered) | Header image caption, from `media:description`. | importer, editor |
| `headerImageCredits` | TextArea | Header image credit, from `media:credit`. | importer, editor |
| `headerAudio` | String | URL of a header audio file. | importer, editor |
| `headerAudioDescription` | TextArea | Description of the header audio. | importer |
| `headerVideo` | TextArea (pure text) | Header video. | editor |
| `mediaTopics` | TextArea, one per line | Categories prefixed `Media topic/` in the feed. Only shown for `Medias.Factuel` pages. | importer |
| `locations` | TextArea, one per line | Categories prefixed `Location/`. Only shown for `Medias.Factuel` pages. | importer |
| `categories` | TextArea, one per line | Other categories (`Tags/...` and unprefixed). | importer |
| `themes` | DBList on `ThemeClass` pages (multi-select, relational) | DE FACTO editorial themes, exported as `topics` and used as a search facet. | editor |
| `interactionStatistic` | TextArea (JSON) | Audience statistics **of the fact-check article itself**, a JSON array of `InteractionCounter` (see [Interaction statistics](#interaction-statistics)). | enrichment |
| `title`, `content` | Computed | Placeholders with no script. | |

Editorial tags are not in this class: they are in the page's standard `XWiki.TagClass` object, exported as `keywords`. Solr facets are on `themes`, `media` and the tags (`XWiki.DeFacto.Search.SolrSearchConfig`).

## ClaimReviewClass

`XWiki.DeFacto.Review.ClaimReviewClass` describes the reviewed claim, following schema.org [ClaimReview](https://schema.org/ClaimReview). Every fact-check page has one, possibly empty.

| Field | Type | ClaimReview path | Set by |
| --- | --- | --- | --- |
| `claimReviewed` | TextArea | `claimReviewed` | importer, editor |
| `claimReviewedComment` | TextArea | none (DE FACTO comment on the claim, shown for Les Surligneurs) | editor |
| `itemReviewedDatePublished` | Date (`dd/MM/yyyy`) | `itemReviewed.datePublished` | importer, editor |
| `itemReviewedAuthorName` | String | `itemReviewed.author.name` | importer, editor |
| `itemReviewedAuthorType` | StaticList `Person` \| `Organization` | `itemReviewed.author.@type` | importer, editor |
| `itemReviewedAuthorUrl` | String | `itemReviewed.author.url` | importer, editor |
| `itemReviewedAppearanceUrl` | TextArea (pure text) | `itemReviewed.appearance`, or its `url` | importer, editor |
| `itemReviewedAppearanceName` | String | `itemReviewed.appearance.name` | editor |
| `itemReviewedAppearanceHeadline` | String | `itemReviewed.appearance.headline` | none (read by the outgoing RSS only) |
| `itemReviewedAppearanceAuthorName`, `itemReviewedAppearancePublisherName`, `itemReviewedAppearanceDatePublished`, `itemReviewedAppearanceType` | String, Date, StaticList (no values) | appearance metadata | none (unused: `FactCheckSheet` lists them in a comment) |
| `reviewRatingValue` | StaticList `1` to `5` | `reviewRating.ratingValue` | importer, editor |
| `reviewRatingAlternateName` | String | `reviewRating.alternateName` | importer, editor |
| `json` | TextArea | the whole ClaimReview JSON-LD, see below | importer, enrichment |

The flat fields describe one claim. They come from the first ClaimReview of the feed item and do not follow later changes to `json`.

## The ClaimReview JSON

`ClaimReviewClass.json` holds the ClaimReview as received from the partner, pretty-printed, and after enrichment the ClaimReview list produced by the medialab. Readers accept two shapes: a single ClaimReview object, or a JSON array of ClaimReview objects (one per claim, for a thematic wrap-up). A `@graph` wrapper (pivot format, use case 3) is stored as received but not unwrapped by any reader.

The model is the pivot format's, which follows schema.org and adds a few `defacto:` terms in the namespace `https://defacto-observatoire.fr/defacto-rss`. The tree below shows the parts the platform reads or the enrichment writes.

```
ClaimReview
├── @context            "https://schema.org", or [ "https://schema.org", { "defacto": ... } ]
├── url                 the fact-check article (the Export fills it with the DE FACTO page URL when empty)
├── datePublished       date of the fact-check
├── author              Organization or Person: the fact-checker
├── claimReviewed       text of the claim
├── reviewRating        Rating
│   ├── ratingValue     1 (worst) to 5 (best), on the fact-checker's scale
│   ├── bestRating, worstRating
│   └── alternateName   the verdict in words ("Faux", "Trompeur", ...), no controlled vocabulary
├── associatedMediaReview   MediaReview (optional, not modelled in fields)
└── itemReviewed        Claim
    ├── author          Person or Organization who made the claim
    ├── datePublished   date of the claim
    └── appearance      where the claim appears: a URL, a CreativeWork, or an array of either
        ├── url, @type          CreativeWork subtype: SocialMediaPosting, VideoObject, ImageObject, WebPage, ...
        ├── isPartOf            { "@type": "WebSite", "name": <domain> }
        ├── identifier, datePublished, dateModified, headline, text, abstract, keywords, duration, countryOfOrigin
        ├── defacto:Hashtasg    hashtags (key spelt this way by the enrichment)
        ├── creator             account that posted it: @type, name, url, identifier,
        │                       defacto:dateCreated, defacto:locationCreated, interactionStatistic
        ├── interactionStatistic  [ InteractionCounter ] for the appearance
        └── sharedContent       [ { "@type": "ImageObject" | "VideoObject" | ..., "contentURL": ... } ]
```

Partners typically send `appearance` as a URL string. The Export normalises a string to `{ "url": ... }` before handing the data to the enrichment, which then fills the other `appearance` properties. Use case 5 of the [pivot format](defacto-fact-checking-pivot-format-1.1.md) shows a complete enriched record.

### Interaction statistics

Audience figures use schema.org `InteractionCounter`, in two places:

- `appearance.interactionStatistic` and `appearance.creator.interactionStatistic`, inside `ClaimReviewClass.json`: how the claim's appearance, and the account behind it, were shared, liked, commented, watched or followed.
- `FactCheckClass.interactionStatistic`: how the fact-check article itself circulated, measured on its original URL (`link`).

```json
{
  "@type": "InteractionCounter",
  "interactionType": "ShareAction",
  "interactionService": { "@type": "WebSite", "name": "Facebook" },
  "userInteractionCount": "7199"
}
```

`interactionType` is one of the schema.org actions `ShareAction`, `LikeAction`, `CommentAction`, `WatchAction`, `SubscribeAction`, `FollowAction`, `CreateAction` (videos published by a channel, with `"result": { "@type": "VideoObject" }`), or the DE FACTO term `defacto:EngagementAction` (Reddit engagement). Counts are strings or numbers depending on the source.

## Views of the same data

The structures above are projected in four ways. Each projection reads different parts, which matters when one of them looks stale.

| Projection | Page | Reads |
| --- | --- | --- |
| Page view | `XWiki.DeFacto.FactCheck.FactCheckSheet` | `FactCheckClass` fields. From `json`, the statistics box "Statistiques relatives à une ou plusieurs déclaration(s)": appearance URL, text and `interactionStatistic`, only when `json` is an array. The flat ClaimReview fields are shown only for Les Surligneurs, and edited in the form's review tab. |
| JSON-LD in the page head | `XWiki.DeFacto.Review.ClaimReviewJsonUIX` | Flat ClaimReview fields only, rebuilt into one ClaimReview, when `claimReviewed` is not empty. |
| Outgoing RSS | `XWiki.DeFacto.FactCheck.Rss` | Flat ClaimReview fields only, rebuilt into the item's `schema:review`. |
| Export record | `XWiki.DeFacto.FactCheck.Export` | `json` as is (normalised), falling back to the flat fields when `json` is empty. See below. |

So the enrichment is visible in the page view and in the export, but not in the page's JSON-LD nor in the RSS feed.

## The export record

`XWiki.DeFacto.FactCheck.Export` serialises the published fact-checks as one JSON document, the interchange format between the platform and the medialab's enrichment tool. How it is generated is described in [fact-check-database-and-enrichment.md](fact-check-database-and-enrichment.md#generating-the-database). Its vocabulary is inspired by Atom and schema.org.

```json
{
  "data": [
    {
      "id": "Medias/20-Minutes/Fact-checks/Rechauffement-climatique-...",
      "title": "Réchauffement climatique : ...",
      "url": "https://defacto-observatoire.fr/Medias/20-Minutes/Fact-checks/.../",
      "provider": { "id": "Medias/20-Minutes", "name": "Fake off - 20 Minutes", "url": "https://www.20minutes.fr/societe/desintox/" },
      "leadParagraph": "<div><p>...</p></div>",
      "datePublished": "2023-06-15T14:25:57+0000",
      "authors": "Mathilde Cousin et Emilie Jehanno (20 Minutes)",
      "topics": ["Environnement"],
      "keywords": ["Réchauffement climatique", "France"],
      "image": [ { "url": "https://defacto-observatoire.fr/download/.../image.jpg" } ],
      "claimReviews": [ { "@type": "ClaimReview", "...": "..." } ],
      "isBasedOnUrl": "https://www.20minutes.fr/planete/...",
      "interactionStatistic": null
    }
  ],
  "meta": { "schema": "0.2" }
}
```

| Key | Source |
| --- | --- |
| `id` | The page reference, serialised (`Medias/20-Minutes/Fact-checks/<Name>`). The key the enrichment uses to find the page again. |
| `title` | Page title. |
| `url` | DE FACTO page URL. |
| `provider` | The media page: reference, title and `MediaClass.site`. |
| `leadParagraph` | `chapeau`, rendered to XHTML. |
| `datePublished` | `pdate`. |
| `authors` | `authors`. |
| `topics` | Titles of the `themes` pages. |
| `keywords` | `XWiki.TagClass` tags. |
| `image` | The header image's download URL, when the attachment exists. |
| `claimReviews` | `ClaimReviewClass.json` as an array: a single object is wrapped, an empty `url` becomes the page URL, a string `appearance` becomes `{ "url": ... }`. When `json` is empty but `claimReviewed` is not, one ClaimReview is rebuilt from the flat fields. |
| `isBasedOnUrl` | `link`, the original article. |
| `interactionStatistic` | Meant to be `FactCheckClass.interactionStatistic`, but read from the wrong field (see [Known issues](fact-check-database-and-enrichment.md#known-issues)). |
| `body` | Only with `body=true`: chapeau and page content rendered to XHTML. |

## Lifecycle

| State | Page hidden | `published` | `pdate` |
| --- | --- | --- | --- |
| Imported or created | yes | `0` | feed `pubDate` (empty for `Create`) |
| Published (`Publish?action=publish`) | no | `1` | the moment of publication |
| Published and picked (`action=publish-and-pick`) | no | `1` | the moment of publication, and the page becomes `UneConfigClass.factCheckPick` (the home page's editor's choice) |
| Unpublished (`action=unpublish`) | yes | `0` | the moment of unpublication, and the pick is cleared if it was this page |

Publishing requires edit right on `XWiki.DeFacto.Une.UneConfig` and a CSRF token. Everything downstream (the public site, the outgoing RSS, the export, and therefore the enrichment) only sees pages that are not hidden.
