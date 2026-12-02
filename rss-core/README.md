# DE FACTO RSS Feed Core

Reads fact-check RSS feeds into records whose body is an [XWiki Rendering](https://rendering.xwiki.org) XDOM. It is the part of the DE FACTO RSS importer that does not need a wiki: the `rss-importer` module next to it writes the records to XWiki pages, and another project can store them anywhere else.

Coordinates: `com.xwiki.projects.defacto.platform:xwiki-defacto-platform-rss-core`. License: LGPL 2.1 or later. Java 17.

## What it does

For a feed URL, with an optional HTTP basic authentication account, it:

- downloads the feed and parses it with ROME;
- for each item, reads the title, link, guid, author, date and categories, the lead (`description`), the body (`content:encoded`, or `content:enclosed`), the image or audio enclosure with its Media RSS caption and credit, and the schema.org `ClaimReview` found in `schema:review`;
- converts the HTML of the lead, captions and body to XDOMs, turning tweets, YouTube iframes, figures and quotes into blocks and macros, and making the root-relative links absolute against the media's site;
- downloads the header image and the images of the body, and hands each to a callback that stores it and says what the content should refer to instead.

The account is sent only to the feed's own host, never to an image hosted elsewhere, and redirects from HTTPS to HTTP are refused.

## Dependencies

It depends on XWiki Commons and XWiki Rendering (`xwiki-rendering-api` and the `html/4.01`, `xwiki/2.1`, `xhtml/1.0` and `plain/1.0` syntaxes), ROME, Jackson and commons-lang3. It does not depend on XWiki Platform. Outside XWiki, add `org.xwiki.commons:xwiki-commons-component-default` at the same version as XWiki Rendering (17.10.13 for this build) to get a component manager.

## Usage

```java
EmbeddableComponentManager componentManager = new EmbeddableComponentManager();
componentManager.initialize(MyClass.class.getClassLoader());
FactCheckFeedReader reader = componentManager.getInstance(FactCheckFeedReader.class);

String feedUrl = "https://media.example/feed.xml";
FeedSource source = new FeedSource(feedUrl)
    .setCredentials(FeedCredentials.parse("user:password", URI.create(feedUrl)))
    .setSiteUrl("https://media.example/");

for (SyndEntry entry : reader.readEntries(source)) {
    if (alreadyImported(entry.getUri())) {
        // Skipping here avoids converting the item and downloading its images.
        continue;
    }
    FeedRecord record = reader.readRecord(entry, source, (url, bytes, contentType) -> {
        String path = saveImage(url, bytes);
        return new ResourceReference(path, ResourceType.PATH);
    });
    // record.getBody() is an XDOM: render it with any BlockRenderer, e.g. "xwiki/2.1" or "xhtml/1.0".
}
```

`StandaloneUsageTest` runs the same setup, from a plain `EmbeddableComponentManager`.

A record never throws for a single item: what could not be read, downloaded or converted is listed in `getWarnings()`. Only `readEntries` throws, a `FeedReadException`, when the feed itself cannot be downloaded or parsed.

## Options of `FeedSource`

- `setTrustedHtml(boolean)`, `false` by default. The `script` elements, and the `iframe` elements that are neither YouTube videos nor tweets, have no XDOM equivalent. When the HTML is trusted they are kept verbatim in an `html` macro with `clean="false"`, which runs them wherever the content is displayed. Otherwise they are dropped, with a warning. Turn it on only for feeds whose publishers you trust, as DE FACTO does for its partner media.
- `setSiteUrl(String)`: the site against which links starting with `/` are made absolute. Without it they stay `path:` references.
- `setRemoveFirstParagraph(boolean)`: drops the first paragraph of the body, for a feed that repeats its lead there (AFP Factuel does).
- `setQuoteClasses(String, String)`: the CSS classes of the groups that `blockquote` and `cite` become, `fact-check-quote` and `fact-check-quote-cite` by default.

## Rendering the body to another syntax

The body holds XWiki macros: `{{video url}}`, `{{tweet url}}`, `{{figure}}` with a `{{figureCaption}}` (their content is XWiki 2.1 text), and, with trusted HTML, `{{html clean="false"}}`. Rendered to `xwiki/2.1` they are kept as they are. A renderer to HTML or Markdown does not know them: execute them with your own macro implementations, or replace the `MacroBlock`s of the XDOM before rendering.

## Conventions of the DE FACTO feeds

Some behaviour follows the DE FACTO pivot format and its partner feeds, and is harmless for other feeds:

- categories prefixed `Media topic/` and `Location/` become media topics and locations; `Tags/` and unprefixed categories become tags;
- in the ClaimReview, `"@type": "Personne"` is read as `"Person"`, and a `datePublished` whose year does not have four digits is ignored;
- the ClaimReview JSON is pretty-printed with four-space indents and keeps decimal numbers as written, the layout DE FACTO stores.
