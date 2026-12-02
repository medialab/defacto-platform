# RSS feed importer

This document describes the RSS feed importer, the page `XWiki.DeFacto.FactCheck.RssFeedImporter` and the `rss-importer` module behind it: what it is for, what it needs, how to run it, the data it reads and writes, and how it works. It also maps it against the [fact-checking pivot format](defacto-fact-checking-pivot-format-1.1.md). The data it produces is described in [fact-check-data-structures.md](fact-check-data-structures.md), and what happens to that data afterwards (export, enrichment) in [fact-check-database-and-enrichment.md](fact-check-database-and-enrichment.md).

## Objectives

DE FACTO aggregates the fact-checks published by its partner media (AFP Factuel, 20 Minutes, FTVI, Les Surligneurs, and others) into one wiki, so that they can be read, curated, searched, republished and exported as a single database. The partners do not write in the wiki: each one publishes an RSS feed, and the importer turns new feed items into wiki pages.

The importer has four goals:

1. **Ingest without retyping.** Each new feed item becomes a fact-check page with its title, lead paragraph (chapeau), body, header image, authors, categories and original link, so that an editor only has to review and publish it.
2. **Keep the structured claim data.** The `schema:review` element of an item, a ClaimReview in JSON-LD, is kept verbatim and also split into searchable fields. This is what makes the collection a fact-check database rather than a set of articles.
3. **Make the content self-contained.** Images are downloaded and attached to the page, relative links are made absolute, and embeds (YouTube, tweets, iframes, figures, quotes) are converted to wiki macros so that the page renders without depending on the partner's site.
4. **Leave publication to an editor.** Imported pages are hidden and marked unpublished. Nothing reaches the public site, the outgoing RSS feed or the export until an editor publishes it.

## Prerequisites

The importer runs only inside XWiki, with the DE FACTO application installed: it writes wiki pages into XClasses that only that application defines.

- **XWiki 17.10.** The module is built against 17.10.13 and has not been tried on another version.
- **The DE FACTO main wiki XAR** (`wikis/main`). It defines `MediaClass`, `FactCheckClass` and `ClaimReviewClass`, the media pages, the import page and the `tweet` and `video` macros the converted content uses. Installed through Extension Manager, it brings the `rss-importer` jar and `org.xwiki.rendering:xwiki-rendering-syntax-html`, whose HTML 4.01 parser the jar looks up at run time.
- **Programming right for whoever installs the XAR.** The script of `RssFeedImporter` calls a service that requires it from the page's author.
- **Outbound HTTPS from the wiki server** to each partner's feed host and to the hosts serving its images. A server that cannot reach an image host keeps the image as an external URL, with a warning.
- **A configured media page** for each feed: `Medias.<Media>.WebHome` with a `MediaClass` object, and an `RssAccount` page when the feed needs an account (see [What it reads](#what-it-reads)).
- **To build: JDK 17 and Maven.** XWiki 17.10 targets Java 17.

## How to run it

### From the wiki

On a media page whose `MediaClass` object has a feed, `XWiki.DeFacto.Media.MediaSheet` shows an **Import RSS** block with the **Importer les derniers fact checks** button to every user who can edit that page. Clicking it imports the new items and returns to the media page, which then says how many fact-checks were imported. The new pages stay hidden and unpublished until an editor publishes each one with the **Publier** button.

The import itself runs only when all of the following hold:

- the user is logged in: the view right on `RssFeedImporter` is limited to `XWiki.XWikiAllGroup`, which holds every registered user, and `XWiki.ConsortiumGroup`;
- the user can view the media page and edit its `Fact-checks` space. A user who can edit the media page but not that space sees the button, and the import then fails with an access error;
- the author of `XWiki.DeFacto.FactCheck.RssFeedImporter` has programming right, which holds when an administrator installed the XAR.

To preview an import, add `&debug=1` to the URL the button opens, which has this form:

```
<wiki>/bin/view/XWiki/DeFacto/FactCheck/RssFeedImporter?action=import&media=Medias.Factuel.WebHome&token=<CSRF token>&debug=1
```

The page then lists each new item with its title, its warnings and the wiki syntax it would get, and saves nothing. Images are still downloaded, so that the warnings show which ones fail.

### From a script or from Java

A script whose author has programming right can call the script service:

```
{{velocity}}
#set ($result = $services.defactoRssFeedImporter.importFeed('Medias.Factuel.WebHome', true))
$result.count new fact-checks
{{/velocity}}
```

The second argument asks for a dry run. The service throws `AccessDeniedException` when a right is missing and `RssFeedImportException` when the import fails. Either one makes the `{{velocity}}` macro fail, and the page shows an error box whose cause is the exception's message, such as `The media [xwiki:Main.WebHome] has no feed`. Java code can inject `RssFeedImporter` instead, and must then check the rights itself.

There is no scheduler job: an import happens only when someone clicks the button or calls the service. Importing without a click would take a Scheduler job that calls the script service or the component for each media page with a feed. The service checks programming right on the author of the calling script, here the job, and the view and edit rights on the user the job runs as.

### Build and install

From `defacto-platform`, with JDK 17:

```
mvn clean install -B -ntp -pl rss-importer,wikis/main
```

`-Pquality` adds the JaCoCo coverage check, whose minimum for the module is set by `xwiki.jacoco.instructionRatio` in `rss-importer/pom.xml`. The unit tests cover the HTTP client (against a local HTTP server), the ClaimReview mapping, the content conversion with the real HTML parser, the rights checks of the script service, and a whole import into an in-memory wiki.

Installing the `wikis/main` XAR through Extension Manager also installs the jar and `xwiki-rendering-syntax-html`, because the XAR depends on them. When the XAR is imported by hand, as [install.md](../install.md) describes, the jar `com.xwiki.projects.defacto.platform:xwiki-defacto-platform-rss-importer` must be installed first, at the same version.

To try the importer on a local wiki: install the XAR through Extension Manager from a Maven repository that holds the build, create a page `Medias.<Media>.WebHome` with a `MediaClass` object giving `feed` and `site`, add an `RssAccount` page if the feed needs an account, and click the button on the media page. As checked in November 2026, the feeds of 20 Minutes, FTVI, Les Surligneurs, CheckNews and Le vrai du faux are public, and AFP Factuel's feed needs its account.

### Troubleshooting

When an import fails, `RssFeedImporter` shows an error box instead of returning to the media page. Its details hold the whole chain of causes.

| Symptom | Cause | What to do |
| --- | --- | --- |
| Clicking the button shows an empty page. | The CSRF token is missing or expired, for instance in a bookmarked or shared import URL, so the script does nothing. | Reopen the media page and click the button again. |
| The media page says "Aucun nouveau fact check n'est disponible dans le flux." although the feed has new items. | Each new item's title gives the name of a page that already exists (deduplication is by title), or the new items are beyond the first 30 of the feed. | Compare the feed's titles with the pages under `Medias.<Media>.Fact-checks`. |
| An access-denied error box. | The user cannot edit the media's `Fact-checks` space or view the media page, or the author of `RssFeedImporter` lacks programming right. | Grant edit right on `Medias.<Media>.Fact-checks`, or reinstall the XAR as an administrator. |
| `The media [...] has no feed` | The media page has no `MediaClass` object, or its `feed` is empty. | Fill in `feed` on the media page. |
| `Failed to read the feed [...]`, with `GET [...] returned HTTP status [401]` in the details | The feed needs an account, and the `RssAccount` page is missing or wrong. | Create or correct `Medias.<Media>.RssAccount`. |
| `Failed to read the feed [...]` with another status or a connection error | The feed host is down, has moved, or cannot be reached from the wiki server. | Open the feed URL from the server, and check its outbound HTTPS access. |
| In `debug` mode, the warning `No file found at <url>` (header image) or `No image found at <url>` (body image), and the saved page keeps the image as an external URL | The image could not be downloaded: the partner removed it (AFP does so for older items, see [Known issues](#known-issues)), its host cannot be reached, or it is on another host of a protected feed. | Read the reason in the log. An image the partner removed cannot be recovered. |

The warnings of each page are logged at `WARN` level by `com.xwiki.projects.defacto.platform.rss.internal.DefaultRssFeedImporter`, as `[<page>]: <warning>`. The reason a download failed is logged by `FactCheckEntryImporter`, as `Failed to download [<url>]: [<reason>]`.

## Main data structures

The importer reads a media's settings and its feed, and writes one page per new feed item. This section says what it reads and writes. [fact-check-data-structures.md](fact-check-data-structures.md) is canonical for the fields of the XClasses involved.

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

The pivot format is the contract between the partner media and the platform: it says which RSS elements a partner should emit so that ingestion can be automated. It is a recommendation, not a strict requirement (its own introduction says so), and the importer is correspondingly tolerant: every element is optional, and several media-specific deviations are worked around in code (see [Media-specific workarounds](#media-specific-workarounds)).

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

## How it works

### Code

The importer is the jar module `rss-importer` (`com.xwiki.projects.defacto.platform:xwiki-defacto-platform-rss-importer`). Its public API is the package `com.xwiki.projects.defacto.platform.rss` and its `script` subpackage. Everything under `internal` may change without notice.

| Class | Role |
| --- | --- |
| `RssFeedImporter` | Component role. `importFeed(DocumentReference media, boolean dryRun)` imports the feed of one media and returns an `ImportResult`. It checks no rights: the caller is responsible for them. `getFactChecksSpaceReference(media)` gives the space the pages go to. |
| `ImportResult`, `ImportedEntry` | The result: `getEntries()`, `getCount()` and `isDryRun()`, then for each page created, or that would be created in a dry run, `getReference()`, `getTitle()`, `getContent()` (the converted wiki syntax) and `getWarnings()`. |
| `RssFeedImportException` | Thrown when the import as a whole fails: the media has no feed, the feed cannot be downloaded or parsed, or a page cannot be saved. |
| `script.RssFeedImporterScriptService` | `$services.defactoRssFeedImporter.importFeed(media, dryRun)`: checks the rights (see [Request](#request)), then calls `RssFeedImporter`. |
| `internal.DefaultRssFeedImporter` | The component: loads the media, reads the feed, and creates one page per new item. |
| `internal.MediaFeedLoader`, `internal.MediaFeed`, `internal.FeedCredentials` | Read the `MediaClass` object and the `RssAccount` page. `MediaFeed` holds a media's settings once loaded, and `FeedCredentials` the parsed account and the only host it may be sent to. |
| `internal.FeedHttpClient`, `internal.FeedReader` | Download the feed, enclosures and images, and parse the feed with ROME. |
| `internal.FactCheckNameStrategy` | Turns an item title into a page name. |
| `internal.FactCheckEntryImporter`, `internal.EntryCategories` | Fill the page, `FactCheckClass` and `ClaimReviewClass` from one feed item, and sort its categories. |
| `internal.FactCheckContentConverter`, `internal.PlaceholderReplacer`, `internal.FigureImporter`, `internal.RenderingHelper`, `internal.ImageImporter` | Convert the HTML body to XWiki 2.1 (see [Content conversion](#content-conversion)). `ImageImporter` is the callback through which the converter turns an image URL into an attachment name. |
| `internal.ClaimReviewMapper` | Splits the ClaimReview JSON into fields (see [ClaimReview extraction](#claimreview-extraction)). |

### Request

`XWiki.DeFacto.FactCheck.RssFeedImporter` is the entry point: a short Velocity script that checks the request and calls the script service. The button calls it with `action=import`, `media=<media page reference>` and a CSRF `token`. The script does nothing unless all three are present and the token is valid. An optional `debug` parameter shows the generated wiki syntax and the warnings of each page instead of saving it. After a real import it redirects to the media page with `count=<number of new pages>`, which `MediaSheet` turns into a message.

The script service refuses the call unless the author of the calling script has programming right, the current user can view the media page, and the current user can edit the media's `Fact-checks` space. The pages are saved as the current user.

### Processing pipeline

For the media given in the request, `DefaultRssFeedImporter`:

1. Reads the media's `MediaClass` object. It stops if there is no `feed`. It makes sure `site` ends with `/`, because `site` is used later to make relative links absolute.
2. Reads the optional `RssAccount` credentials.
3. Fetches the feed (sending `Accept: application/rss+xml, application/atom+xml, ...` and the basic-auth header when credentials exist), and parses it with ROME's `SyndFeedInput` through ROME's `XmlReader`, which takes the encoding from the HTTP header and the XML prolog.
4. Takes the **first 30 entries** of the feed. For each one it computes the target page `Medias.<Media>.Fact-checks.<Name>.WebHome` and **skips the entry if that page exists**. `<Name>` is the title transformed by the wiki's entity name strategy when name transformation is enabled in the wiki's configuration, and the title itself otherwise, cut at 200 characters. Deduplication is therefore by title, not by `guid`. An entry without a title is skipped with a warning in the log.
5. Creates the page, sets its title, and adds a `FactCheckClass` object filled from the feed elements listed in [Relation to the pivot format](#relation-to-the-pivot-format), with `media` set to the media page and `published` set to `0`.
6. Imports the header image: when the first enclosure is an image, downloads it and attaches it (file name cut at 200 characters) and stores the file name in `headerImage`. When the download fails, `headerImage` keeps the image URL. An audio enclosure is stored as a URL in `headerAudio`.
7. Walks the entry's foreign markup: `content:enclosed` replaces the body, `schema:review` is parsed as JSON, and `media:content` / `media:group` children fill the image caption and credit or the header audio.
8. Converts the body (see [Content conversion](#content-conversion)) and stores it as the page content. The raw HTML, with line breaks added around block elements, goes to `contentHtml`.
9. Adds a `ClaimReviewClass` object, empty when the item has no `schema:review` (see [ClaimReview extraction](#claimreview-extraction)). JSON that does not parse is stored as is in `json`.
10. Marks the page hidden and saves it.

All downloads go through `FeedHttpClient`: 50-second timeouts, at most 5 redirects, and any status other than 2xx counted as a failure. It follows redirects itself so that the basic-auth header goes to the feed's host only, decided again at each hop, and it refuses a redirect from HTTPS to HTTP.

A step that fails for one item (an image that cannot be downloaded, a body that cannot be parsed, ClaimReview JSON that does not parse) adds a warning instead of stopping the import. The warnings are logged and returned with the result, which the `debug` mode shows. A failure to read the media, download or parse the feed, or save a page stops the import, and the user gets an error instead of the redirect. The pages saved before the failure stay, and the next import skips them because they exist.

### Content conversion

The body is HTML written for the partner's site. `FactCheckContentConverter` converts it to XWiki 2.1 syntax in three stages.

**Protect the elements the HTML parser would lose.** Before parsing, the converter rewrites by regular expression the tags that the `html/4.01` parser drops or flattens into `<div data-tag="...">` placeholders: `script`, `iframe`, `figure`, `figcaption`, `blockquote` and `cite`. It deletes the Twitter `widgets.js` script, from `platform.twitter.com` or `platform.x.com` (the tweet macro loads it only after cookie consent) and the FTVI Twitter tracker iframes. It rewrites FTVI iframe tweets as `<div data-tag="tweet" data-tweet-id="...">`.

**Parse, then replace the placeholders with macros.** The HTML is parsed into an XDOM, and each block carrying a `data-tag` is replaced:

| Placeholder | Becomes |
| --- | --- |
| any tag whose `src` contains `youtube` | `{{video url="..."}}` |
| `blockquote class="twitter-tweet"` | `{{tweet url="<last link in the quote>"}}`, with the quote text as content |
| other `blockquote` | a group with class `defacto-fact-check-quote` (the quote macro does not accept wiki syntax) |
| `cite` | a group with class `defacto-fact-check-quote-cite` |
| `tweet` (FTVI iframe tweets) | `{{tweet url="https://twitter.com/user/status/<id>"}}` |
| `figure` with an image | `{{figure}}` holding the downloaded image and a `{{figureCaption}}` |
| anything else (`script`, `iframe`) | `{{html clean="false"}}` holding the original element, with the original names of the attributes the XHTML renderer prefixes with `data-xwiki-translated-attribute-` (`allowfullscreen`, `frameborder`, `async`) |

**Import the images and fix the links.** If the body holds `<figure>` elements, each figure's image is downloaded, attached and wrapped in a `{{figure}}` macro with its caption. Otherwise every image in the body is downloaded and attached, and its reference replaced by the attachment. Finally the XDOM is rendered to XWiki 2.1, and every `>>path:/` link becomes `>>url:<media site>`, which turns the partner's relative links into absolute ones.

### ClaimReview extraction

`ClaimReviewMapper` parses the text of `schema:review` with Jackson. When it is a JSON array, only its first element is used for the structured fields. The whole value is always stored, pretty-printed with four-space indents, in `ClaimReviewClass.json`, so the other array elements survive there. Numbers keep their written precision (`1.50` stays `1.50`) and non-ASCII characters are written as is, not as `\uXXXX` escapes.

| ClaimReview path | `ClaimReviewClass` field |
| --- | --- |
| `claimReviewed` | `claimReviewed` |
| `itemReviewed.author.name` | `itemReviewedAuthorName` |
| `itemReviewed.author.@type` | `itemReviewedAuthorType` |
| `itemReviewed.author.url` | `itemReviewedAuthorUrl` |
| `itemReviewed.appearance` (a URL, the `url` of a `CreativeWork` object, or the first element of an array) | `itemReviewedAppearanceUrl` |
| `itemReviewed.datePublished` (its date part, before any `T`) | `itemReviewedDatePublished` |
| `reviewRating.ratingValue` | `reviewRatingValue` |
| `reviewRating.alternateName` | `reviewRatingAlternateName` |
| the whole text | `json` |

## Media-specific workarounds

Each of these is in the code because a partner's feed deviated from the pivot format at some point. Several may no longer be needed, as the comments in the code say.

| Workaround | Reason |
| --- | --- |
| `content:enclosed` accepted as the body | AFP Factuel used this element name, by mistake, for the main content. |
| For `Medias.Factuel`, the first paragraph of the body is removed | Factuel repeats its lead paragraph in the body, and the lead already goes to `chapeau`. |
| Author type `Personne` rewritten to `Person`, in the field and in the stored JSON | Factuel emitted a French `@type`. |
| `itemReviewed.datePublished` ignored unless the year has four digits and the value does not contain `252024` | AFP sent invalid dates such as `82025-01-08`. |
| FTVI Twitter iframes removed or turned into tweet macros | FTVI used to embed tweets as iframes, and now uses `blockquote class="twitter-tweet"`. |
| Attachment names cut at 200 characters | 20 Minutes image URLs produce very long file names. |

## Limits and gaps against the pivot format

- **No updates and no deletions.** An item is imported once. A later revision (`schema:version`, `atom:updateDate`) is never applied, and `at:deleted-entry` is ignored.
- **Deduplication by title.** A partner that changes an article's title produces a second page, while two different articles with the same title produce only one. This has happened on the live wiki: in November 2026, an AFP Factuel article about a fake press release was skipped because an earlier article from March has a title that gives the same page name (`Attention-a-ce-faux-communique...`).
- **Only the latest 30 items** are considered per import, so a media with more than 30 new items between two imports loses the older ones.
- **One ClaimReview in the fields.** A multi-claim wrap-up (pivot format, use case 3) keeps only its first claim in the structured fields. A ClaimReview wrapped in `@graph` is not unwrapped at all: its fields stay empty and the data survives only in `json`.
- **Controlled vocabularies are lost.** `category/@domain` is dropped, so IPTC and ISO codes cannot be told apart from free tags.
- **MediaReview, content warnings, `media:player` embeds** are not modelled.

## Known issues

- **The feed URL decides where the account goes.** Whoever can edit a media's `MediaClass` object can point `feed` at a host they control and receive that media's `RssAccount` credentials. Edit right on the media pages should stay with administrators.
- **A late import loses images.** AFP removes the images of older items from its server. In November 2026, 49 images of a local Factuel import answered 404, while the live wiki, which had imported the same items earlier, had them attached. Such an image stays an external URL that no longer works, so each media should be imported soon after it publishes.
- **Images on another host of a protected feed.** An enclosure or body image whose host differs from the feed's is fetched without credentials. If a partner protects both its feed host and a separate image host, those images stay external URLs, each with a warning.
- **Pages imported by the former Groovy script differ slightly.** Their `json` field holds `\uXXXX` escapes where newer pages hold the characters, and their `itemReviewedAppearanceUrl` may hold a Groovy map string (`[url:..., @type:...]`) where newer pages hold the URL.

## Related pages

| Page | Role |
| --- | --- |
| `XWiki.DeFacto.FactCheck.Create` | Manual creation of a fact-check for a media without a feed: creates the same hidden page with empty `FactCheckClass` and `ClaimReviewClass` objects and opens it in edit mode. |
| `XWiki.DeFacto.FactCheck.Publish` and `PublishActionUIX` | The **Publier** / **Dépublier** button that ends the import workflow. See [fact-check-data-structures.md](fact-check-data-structures.md#lifecycle). |
| `XWiki.DeFacto.Review.ClaimReviewSnippet` | One-off tool that added an empty `ClaimReviewClass` object to fact-checks imported before the importer created one. |
| `XWiki.DeFacto.FactCheck.MetadataImporter` | One-off backfill of AFP Factuel ClaimReviews and links from a merged dump. See [fact-check-database-and-enrichment.md](fact-check-database-and-enrichment.md#historical-backfill). |
| `XWiki.DeFacto.FactCheck.Rss` | The platform's own outgoing fact-check feed, which speaks the pivot format back to EDMO and other consumers. See [fact-check-database-and-enrichment.md](fact-check-database-and-enrichment.md#outgoing-rss-feed). |
