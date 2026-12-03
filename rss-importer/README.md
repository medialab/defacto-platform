# DE FACTO RSS Feed Importer

Imports the fact-checks published in the RSS feeds of the DE FACTO partner media as wiki pages. It reads a media's feed settings from the wiki, has the [`rss-core`](../rss-core/README.md) module next to it read the feed, and writes each new item to a hidden, unpublished fact-check page. The feature as a whole (objectives, the button on the media pages, the data read and written, the mapping against the pivot format, the processing pipeline) is described in [docs/rss-feed-importer.md](../docs/rss-feed-importer.md).

Coordinates: `com.xwiki.projects.defacto.platform:xwiki-defacto-platform-rss-importer`. License: LGPL 2.1 or later. Java 17.

## What it does

For a media page `Medias.<Media>.WebHome`, it:

- reads the `feed` and `site` fields of its `XWiki.DeFacto.Media.MediaClass` object, and the feed account from the optional `Medias.<Media>.RssAccount` page;
- reads the feed through `rss-core`, skipping the items whose page already exists before converting them or downloading their images;
- creates one hidden page per new item, `Medias.<Media>.Fact-checks.<Name>.WebHome`, with the body in XWiki 2.1 syntax, a `FactCheckClass` object marked unpublished, a `ClaimReviewClass` object, and the images as attachments.

It runs only inside XWiki with the DE FACTO application installed, since the XClasses it writes are defined by the `wikis/main` XAR.

## Dependencies

It depends on `rss-core`, XWiki Platform (`xwiki-platform-oldcore`, `xwiki-platform-model-validation-api`, `xwiki-platform-security-authorization-api`), `xwiki-commons-script`, `xwiki-rendering-api` and ROME, built against XWiki 17.10.13.

## Usage

From a script whose author has programming right:

```
{{velocity}}
#set ($result = $services.defactoRssFeedImporter.importFeed('Medias.Factuel.WebHome', true))
$result.count new fact-checks
{{/velocity}}
```

The second argument asks for a dry run, which returns the pages that would be created, with their converted content and warnings, without saving anything. The script service refuses the call unless the script's author has programming right, the current user can view the media page and the current user can edit the media's `Fact-checks` space. It throws `AccessDeniedException` when a right is missing and `RssFeedImportException` when the import fails.

Java code can inject the `RssFeedImporter` component role and call `importFeed(DocumentReference media, boolean dryRun)`. The component checks no rights: the caller is responsible for them.

The public API is the package `com.xwiki.projects.defacto.platform.rss` and its `script` subpackage. Everything under `internal` may change without notice.

## Build

From `defacto-platform`:

```
mvn clean install -B -ntp -pl rss-core,rss-importer,wikis/main
```

Installing the `wikis/main` XAR through Extension Manager also installs this jar and `rss-core`. When the XAR is imported by hand, install this jar first, at the same version: see [install.md](../install.md).
