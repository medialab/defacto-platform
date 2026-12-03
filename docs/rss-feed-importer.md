# RSS feed importer

This document describes the DE FACTO RSS feed importer: what it is for, what it needs, how to run it, the data it reads and writes, and how it works. It also maps it against the [fact-checking pivot format](defacto-fact-checking-pivot-format-1.1.md). The data it produces is described in [fact-check-data-structures.md](fact-check-data-structures.md), and what happens to that data afterwards (export, enrichment) in [fact-check-database-and-enrichment.md](fact-check-database-and-enrichment.md).

## Objectives

DE FACTO aggregates the fact-checks published by its partner media into one wiki, so that they can be read, curated, searched, republished and exported as a single database. Several partners make their fact-checks available as an RSS feed, and the importer turns new feed items into wiki pages.

The importer has four goals:

1. **Ingest without retyping.** Each new feed item becomes a fact-check page with its title, lead paragraph (chapeau), body, header image, authors, categories and original link, so that an editor only has to review and publish it.
2. **Keep the structured claim data.** The `schema:review` element of an item, a ClaimReview in JSON-LD, is kept verbatim and also split into searchable fields. This is what makes the collection a fact-check database rather than a set of articles.
3. **Make the content self-contained.** Images are downloaded and attached to the page, relative links are made absolute, and embeds (YouTube, tweets, iframes, figures, quotes) are converted to wiki macros so that the page renders without depending on the partner's site.
4. **Leave publication to an editor.** Imported pages are hidden and marked unpublished. Nothing reaches the public site, the outgoing RSS feed or the export until an editor publishes it.

## Prerequisites

The importer runs only inside XWiki, with the DE FACTO application installed: it writes wiki pages into XClasses that only that application defines. Its feed reader, the `rss-core` module, needs no wiki and can be used on its own (see [Code](#code)).

## How to run it

### From the wiki

Each media page shows an **Import RSS** block with the **Import latest fact-checks** button to every user who can edit that page. Clicking it imports the new items and returns to the media page, which then says how many fact-checks were imported. The new pages stay hidden and unpublished until an editor publishes each one with the **Publish** button.

### From a script or from Java

A script whose author has programming right can call the script service:

```
{{velocity}}
#set ($result = $services.defactoRssFeedImporter.importFeed('Medias.Factuel.WebHome', true))
$result.count new fact-checks
{{/velocity}}
```

The second argument asks for a dry run. The service throws `AccessDeniedException` when a right is missing and `RssFeedImportException` when the import fails. Either one makes the `{{velocity}}` macro fail, and the page shows an error box whose cause is the exception's message, such as `The media [xwiki:Main.WebHome] has no feed`. Java code can inject `RssFeedImporter` instead, and must then check the rights itself.

### Build and install

From `defacto-platform`, with JDK 17:

```
mvn clean install -B -ntp -pl rss-core,rss-importer,wikis/main
```

Installing the `wikis/main` XAR through Extension Manager also installs the two jars and `xwiki-rendering-syntax-html`, because the XAR depends on the importer jar, which depends on the others. When the XAR is imported by hand, as [install.md](../install.md) describes, the jar `com.xwiki.projects.defacto.platform:xwiki-defacto-platform-rss-importer` must be installed first, at the same version, which brings `xwiki-defacto-platform-rss-core` with it.

To try the importer on a local wiki: install the XAR through Extension Manager from a Maven repository that holds the build, create a page `Medias.<Media>.WebHome` with a `MediaClass` object giving `feed` and `site`, add an `RssAccount` page if the feed needs an account, and click the button on the media page. As checked in November 2026, the feeds of 20 Minutes, FTVI, Les Surligneurs, CheckNews and Le vrai du faux are public, and AFP Factuel's feed needs its account.

## Main data structures

The importer reads a media's settings and its feed, and writes one page per new feed item. This section says what it reads and writes. 

### What it reads

| Structure | Where | What the importer uses |
| --- | --- | --- |
| `XWiki.DeFacto.Media.MediaClass` object | `Medias.<Media>.WebHome` | `feed`, the feed URL (required), and `site`, the partner's site URL, used to make relative links absolute (optional). |
| `RssAccount` page | `Medias.<Media>.RssAccount` | Optional. Its content, `username:password`, is the HTTP basic-auth account of the feed. Its view right is restricted to `XWikiAdminGroup`, and the importer reads it through the internal API, so that the import works whoever runs it. |
| Feed item | the partner's RSS 2.0 or Atom feed | Parsed by ROME into a `SyndEntry`. The elements used are listed in [Relation to the pivot format](#relation-to-the-pivot-format). |

### What it writes

One hidden page per new item, `Medias.<Media>.Fact-checks.<Name>.WebHome`, where `<Name>` is derived from the item title (see [Processing pipeline](#processing-pipeline)):

| Part | Content |
| --- | --- |
| page title | the item title |
| page content | the body converted to XWiki 2.1 syntax (see [Content conversion](#content-conversion)) |
| `XWiki.DeFacto.FactCheck.FactCheckClass` object | the article: chapeau, raw HTML body (`contentHtml`), header image or audio with caption and credits, authors, link, guid, publication date (`pdate`), media topics, locations, tags (`categories`), the media page (`media`), and `published` set to `0` |
| `XWiki.DeFacto.Review.ClaimReviewClass` object | the claim: flat fields taken from the item's ClaimReview, and the whole ClaimReview JSON in `json` (see [ClaimReview extraction](#claimreview-extraction)) |
| attachments | the header image and the body images, each named after the last segment of its URL, cut at 200 characters |

## Relation to the pivot format

The pivot format is the contract between the partner media and the platform: it says which RSS elements a partner should emit so that ingestion can be automated. It is a recommendation, not a strict requirement (its own introduction says so), and the importer is correspondingly tolerant: every element is optional, and several media-specific deviations are worked around in code: AFP Factuel's `content:enclosed` body (in the table below), its lead repeated in the body and FTVI's tweet iframes (see [Content conversion](#content-conversion)), the French `Personne` author type and invalid claim dates (see [ClaimReview extraction](#claimreview-extraction)), and 20 Minutes' long image file names (see [Processing pipeline](#processing-pipeline)).

The importer is the consumer of the pivot format. The table below maps each pivot-format element to what the importer does with it. Feed parsing is done by ROME (`com.rometools.rome`), so standard RSS elements are read through ROME's `SyndEntry`, and extension elements through `SyndEntry.getForeignMarkup()`.

| Pivot-format element | Importer behaviour | Stored in |
| --- | --- | --- |
| `channel/title`, `link`, `language` | Ignored. The media's identity and site come from its `MediaClass` object instead. | |
| `at:deleted-entry` | Not handled. A killed item that was already imported stays in the wiki. | |
| `item/title` | Page title, and the source of the page name (see [Processing pipeline](#processing-pipeline)). An item without a title is skipped. | page title, page reference |
| `item/guid` | Read through ROME's `uri`. | `FactCheckClass.guid` |
| `item/link` | Original article URL. | `FactCheckClass.link` |
| `item/pubDate` | Read through ROME's `publishedDate`. | `FactCheckClass.pdate` |
| `atom:updateDate` | Ignored, although `FactCheckClass.updateDate` exists. | |
| `schema:version` | Ignored. An item whose page already exists is skipped, so revisions are never re-imported. | |
| `schema:review` | Parsed as JSON. The raw JSON is kept, and the first ClaimReview is split into fields. `encodingFormat` is not checked. See [ClaimReview extraction](#claimreview-extraction). | `ClaimReviewClass` |
| `content:encoded` | Main body, read through ROME's `contents`. Converted from HTML to XWiki 2.1 syntax for the page content, and kept as raw HTML too. | page content, `FactCheckClass.contentHtml` |
| `content:enclosed` (non-standard, used by AFP Factuel) | Accepted as the main body when present, overriding `content:encoded`. | same as above |
| `description` | Lead paragraph, converted from HTML to XWiki 2.1. | `FactCheckClass.chapeau` |
| `enclosure` | First enclosure only. An image is downloaded and attached, and an audio file is referenced by URL. | `headerImage` (attachment name), `headerAudio` |
| `media:content`, `media:group` | Only used to describe the enclosure: the `media:content` whose `url` equals the enclosure gives the image caption and credit. Any other `media:content` of type `audio/*` becomes the header audio. `media:player`, `media:embed` and `media:thumbnail` are ignored. | `headerImageCaption`, `headerImageCredits`, `headerAudio`, `headerAudioDescription` |
| `author` | ROME's single `author` value. How ROME joins repeated `<author>` elements was not checked. | `FactCheckClass.authors` |
| `category` | Sorted by prefix: `Media topic/...`, `Location/...`, `Tags/...`, anything else counts as a tag. The `domain` attribute is ignored, so an IPTC or ISO code arrives as a bare tag such as `16000000`. | `mediaTopics`, `locations`, `categories` |
| HTML `g2picture` / `g2video` figures | `<figure>` elements are rebuilt as `{{figure}}` macros with a `{{figureCaption}}`, and the image is downloaded and attached. The `itemprop` caption and credit markup is kept as rendered text, not split. | page content, attachments |
| IPTC `contentwarning` metadata | Not handled. | |
| MediaReview (inside `schema:review`) | Kept only inside the raw JSON. No field holds it. | `ClaimReviewClass.json` |


### Limits and gaps against the pivot format

- **No updates and no deletions.** An item is imported once. A later revision (`schema:version`, `atom:updateDate`) is never applied, and `at:deleted-entry` is ignored.
- **Deduplication by title.** A partner that changes an article's title produces a second page, while two different articles with the same title produce only one. This has happened on the live wiki: in November 2026, an AFP Factuel article about a fake press release was skipped because an earlier article from March has a title that gives the same page name (`Attention-a-ce-faux-communique...`).
- **Only the latest 30 items** are considered per import, so a media with more than 30 new items between two imports loses the older ones.
- **One ClaimReview in the fields.** A multi-claim wrap-up (pivot format, use case 3) keeps only its first claim in the structured fields. A ClaimReview wrapped in `@graph` is not unwrapped at all: its fields stay empty and the data survives only in `json`.
- **Controlled vocabularies are lost.** `category/@domain` is dropped, so IPTC and ISO codes cannot be told apart from free tags.
- **MediaReview, content warnings, `media:player` embeds** are not modelled.



## How it works

### Code

The importer is split in two jar modules.

`rss-core` (`com.xwiki.projects.defacto.platform:xwiki-defacto-platform-rss-core`) reads a feed and turns each item into a record whose HTML parts are XWiki Rendering XDOMs. It depends on XWiki Commons and XWiki Rendering only, not on XWiki Platform, so that it can be reused outside a wiki: [its README](../rss-core/README.md) shows how. Its public API is the package `com.xwiki.projects.defacto.platform.rss.core`.

`rss-importer` (`com.xwiki.projects.defacto.platform:xwiki-defacto-platform-rss-importer`) reads the media's settings from the wiki, calls `rss-core`, and writes each record to a page. Its public API is the package `com.xwiki.projects.defacto.platform.rss` and its `script` subpackage, and [its README](../rss-importer/README.md) sums up how to call it.

In both modules, everything under `internal` may change without notice.

| Class | Role |
| --- | --- |
| `RssFeedImporter` | Component role. `importFeed(DocumentReference media, boolean dryRun)` imports the feed of one media and returns an `ImportResult`. It checks no rights: the caller is responsible for them. `getFactChecksSpaceReference(media)` gives the space the pages go to. |
| `ImportResult`, `ImportedEntry` | The result: `getEntries()`, `getCount()` and `isDryRun()`, then for each page created, or that would be created in a dry run, `getReference()`, `getTitle()`, `getContent()` (the converted wiki syntax) and `getWarnings()`. |
| `RssFeedImportException` | Thrown when the import as a whole fails: the media has no feed, the feed cannot be downloaded or parsed, or a page cannot be saved. |
| `script.RssFeedImporterScriptService` | `$services.defactoRssFeedImporter.importFeed(media, dryRun)`: checks the rights (see [Request](#request)), then calls `RssFeedImporter`. |
| `internal.DefaultRssFeedImporter` | The component: loads the media, reads the feed, and creates one page per new item. |
| `internal.MediaFeedLoader`, `internal.MediaFeed` | Read the `MediaClass` object and the `RssAccount` page. `MediaFeed` holds a media's settings once loaded, and gives the `FeedSource` with DE FACTO's conversion settings: trusted HTML, the `defacto-fact-check-quote` classes, and dropping Factuel's first paragraph. |
| `internal.FactCheckNameStrategy` | Turns an item title into a page name. |
| `internal.FactCheckEntryImporter` | Fills the page, `FactCheckClass` and `ClaimReviewClass` from one record, renders its XDOMs to XWiki 2.1, and attaches the images the reader downloads (file name cut at 200 characters). |
| `core.FactCheckFeedReader` | `rss-core` component role. `readEntries(FeedSource)` downloads and parses the feed; `readRecord(SyndEntry, FeedSource, ImageStore)` converts one item. The two steps let the importer skip existing pages before any conversion or download. |
| `core.FeedSource`, `core.FeedCredentials` | The feed URL, its account and the only host it may be sent to, and the conversion options. |
| `core.FeedRecord`, `core.ClaimReview` | One converted item, and its flattened ClaimReview. |
| `core.ImageStore` | The callback that stores a downloaded image and returns the reference that replaces its URL. The reader downloads the image itself, so that the account never leaves the feed's host. |
| `core.internal.FeedHttpClient`, `core.internal.DefaultFactCheckFeedReader` | Download the feed, enclosures and images, and parse the feed with ROME. |
| `core.internal.FeedEntryMapper`, `core.internal.EntryCategories` | Read one feed item into a record, and sort its categories. |
| `core.internal.HtmlBodyConverter`, `core.internal.PlaceholderReplacer`, `core.internal.FigureImporter`, `core.internal.RenderingHelper`, `core.internal.ImageImporter` | Convert the HTML body to an XDOM (see [Content conversion](#content-conversion)). |
| `core.internal.ClaimReviewMapper` | Flattens the ClaimReview JSON (see [ClaimReview extraction](#claimreview-extraction)). |

### Request

`XWiki.DeFacto.FactCheck.RssFeedImporter` is the entry point: a short Velocity script that checks the request and calls the script service. The button calls it with `action=import`, `media=<media page reference>` and a CSRF `token`. The script does nothing unless all three are present and the token is valid. An optional `debug` parameter shows the generated wiki syntax and the warnings of each page instead of saving it. After a real import it redirects to the media page with `count=<number of new pages>`, which `MediaSheet` turns into a message.

The script service refuses the call unless the author of the calling script has programming right, the current user can view the media page, and the current user can edit the media's `Fact-checks` space. The pages are saved as the current user.

### Processing pipeline

For the media given in the request, `DefaultRssFeedImporter` runs the steps below. Each step names the module that runs it: `rss-importer` does what needs the wiki, and `rss-core` the rest.

1. **Load the media** (`rss-importer`, `MediaFeedLoader`). Reads the media's `MediaClass` object, and stops if there is no `feed`. Makes sure `site` ends with `/`, because `site` is used later to make relative links absolute. Reads the optional `RssAccount` credentials. `MediaFeed` turns these settings into the `FeedSource` that `rss-core` reads, with DE FACTO's conversion options.
2. **Fetch the feed** (`rss-core`, `readEntries`). Fetches the feed (sending `Accept: application/rss+xml, application/atom+xml, ...` and the basic-auth header when credentials exist), and parses it with ROME's `SyndFeedInput` through ROME's `XmlReader`, which takes the encoding from the HTTP header and the XML prolog. A feed that cannot be downloaded or parsed fails the whole import with `RssFeedImportException`.
3. **Pick the new entries** (`rss-importer`). Takes the **first 30 entries** of the feed. For each one it computes the target page `Medias.<Media>.Fact-checks.<Name>.WebHome` and **skips the entry if that page exists**. `<Name>` is the title transformed by the wiki's entity name strategy when name transformation is enabled in the wiki's configuration, and the title itself otherwise, cut at 200 characters. Deduplication is therefore by title, not by `guid`. An entry without a title is skipped with a warning in the log. This runs before any conversion or download, so an entry already imported costs nothing.
4. **Read the header** (`rss-core`, `readRecord`, which runs steps 4 to 7 for each new entry). When the first enclosure is an image with an absolute URL, downloads it and hands it to the importer's `ImageStore`, which attaches it to the page under the last segment of its URL, cut at 200 characters because 20 Minutes' image URLs make very long file names. An audio enclosure is kept as a URL.
5. **Walk the foreign markup** (`rss-core`). `content:enclosed` replaces the body, `schema:review` is kept for step 7, and `media:content` / `media:group` children give the image caption and credit or the header audio.
6. **Convert the HTML** (`rss-core`). The lead and the captions are parsed into XDOMs, and the body is converted (see [Content conversion](#content-conversion)), its images going to the same `ImageStore`. The raw HTML of the body, with line breaks added around block elements, is kept for `contentHtml`.
7. **Parse the ClaimReview** (`rss-core`) from `schema:review` (see [ClaimReview extraction](#claimreview-extraction)). JSON that does not parse is kept as is, with a warning.
8. **Fill the page** (`rss-importer`, `FactCheckEntryImporter`). Creates the page, sets its title, and adds a `FactCheckClass` object filled from the feed elements listed in [Relation to the pivot format](#relation-to-the-pivot-format), with the lead, captions and body rendered to XWiki 2.1, `headerImage` set to the attachment name, or to the image URL when the download failed, `media` set to the media page and `published` set to `0`. Adds a `ClaimReviewClass` object, empty when the item has no `schema:review`. Marks the page hidden.
9. **Save** (`rss-importer`). Saves the page, unless the import is a dry run. A dry run still downloads the feed and the images: it only skips the save.

What cannot be read, downloaded or converted in one entry does not fail the import. It is logged, and returned in the entry's `ImportedEntry.getWarnings()`.

### Content conversion

The body is HTML written for the partner's site. `HtmlBodyConverter` converts it to an XDOM in three stages, and `FactCheckEntryImporter` renders that XDOM to XWiki 2.1.

**Protect the elements the HTML parser would lose.** Before parsing, the converter rewrites by regular expression the tags that the `html/4.01` parser drops or flattens into `<div data-tag="...">` placeholders: `script`, `iframe`, `figure`, `figcaption`, `blockquote` and `cite`. It deletes the Twitter `widgets.js` script, from `platform.twitter.com` or `platform.x.com` (the tweet macro loads it only after cookie consent) and the FTVI Twitter tracker iframes. It rewrites FTVI iframe tweets as `<div data-tag="tweet" data-tweet-id="...">`.

**Parse, then replace the placeholders with macros.** The HTML is parsed into an XDOM, and each block carrying a `data-tag` is replaced:

| Placeholder | Becomes |
| --- | --- |
| any tag whose `src` contains `youtube` | `{{video url="..."}}` |
| `blockquote class="twitter-tweet"` | `{{tweet url="<last link in the quote>"}}`, with the quote text as content |
| other `blockquote` | a group with the source's quote class, `defacto-fact-check-quote` for DE FACTO (the quote macro does not accept wiki syntax) |
| `cite` | a group with the source's cite class added, `defacto-fact-check-quote-cite` for DE FACTO |
| `tweet` (FTVI iframe tweets) | `{{tweet url="https://twitter.com/user/status/<id>"}}` |
| `figure` with an image | `{{figure}}` holding the downloaded image and a `{{figureCaption}}` |
| anything else (`script`, `iframe`) | when the source's HTML is trusted, as DE FACTO's partner feeds are, `{{html clean="false"}}` holding the original element, with the original names of the attributes the XHTML renderer prefixes with `data-xwiki-translated-attribute-` (`allowfullscreen`, `frameborder`, `async`); otherwise nothing, with a warning, since that macro would run the element wherever the content is displayed |

When the source asks for it, the first paragraph is then dropped. DE FACTO asks for it for AFP Factuel (`Medias.Factuel`), whose body repeats the lead that already goes to `chapeau`.

**Import the images and fix the links.** If the body holds `<figure>` elements, each figure's image is downloaded, stored and wrapped in a `{{figure}}` macro with its caption. Otherwise every image in the body is downloaded and stored, and its reference replaced by what the image store returned, an attachment for DE FACTO. Finally every link whose path starts with `/` becomes a URL on the media's site, which turns the partner's root-relative links into absolute ones.

### ClaimReview extraction

`ClaimReviewMapper`, in `rss-core`, parses the text of `schema:review` with Jackson. When it is a JSON array, only its first element is used for the structured fields. The whole value is always stored, pretty-printed with four-space indents, in `ClaimReviewClass.json`, so the other array elements survive there. Numbers keep their written precision (`1.50` stays `1.50`) and non-ASCII characters are written as is, not as `\uXXXX` escapes.

| ClaimReview path | `ClaimReviewClass` field |
| --- | --- |
| `claimReviewed` | `claimReviewed` |
| `itemReviewed.author.name` | `itemReviewedAuthorName` |
| `itemReviewed.author.@type` (`Personne`, which Factuel emitted, becomes `Person`, here and everywhere in `json`) | `itemReviewedAuthorType` |
| `itemReviewed.author.url` | `itemReviewedAuthorUrl` |
| `itemReviewed.appearance` (a URL, the `url` of a `CreativeWork` object, or the first element of an array) | `itemReviewedAppearanceUrl` |
| `itemReviewed.datePublished` (its date part, before any `T`; ignored when the year does not have four digits or the value contains `252024`, two invalid forms AFP sent, such as `82025-01-08`) | `itemReviewedDatePublished` |
| `reviewRating.ratingValue` | `reviewRatingValue` |
| `reviewRating.alternateName` | `reviewRatingAlternateName` |
| the whole text | `json` |
