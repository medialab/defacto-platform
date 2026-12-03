# DE FACTO main wiki

The XAR of the DE FACTO main wiki: the application code (classes, sheets, templates, macros, scripts) and the structural pages of the public site. The fact-checks, media pages and other content items themselves are wiki content and are not shipped here.

Coordinates: `com.xwiki.projects.defacto.platform:xwiki-defacto-platform-wikis-main`, packaging `xar`. Default language: French.

## What it contains

| Space | Role |
| --- | --- |
| `XWiki.DeFacto.FactCheck` | Fact-checks: `FactCheckClass`, sheet, template, creation and **Publish** actions, the `RssFeedImporter` entry point that calls the [rss-importer](../../rss-importer/README.md) script service, the outgoing RSS feed, the JSON export of the database and the enrichment pages (`Enrichment`). |
| `XWiki.DeFacto.Review` | `ClaimReviewClass`, which holds the ClaimReview JSON of a fact-check and its flat fields. |
| `XWiki.DeFacto.Media` | `MediaClass` (feed URL, partner site) and the sheet of the `Medias.<Media>` pages, which shows the RSS import block. |
| `XWiki.DeFacto.News`, `Publication`, `Resource`, `Software`, `Theme` | The other content types, each with its class, sheet, template and translations. |
| `XWiki.DeFacto.Une`, `Actus`, `Comprendre`, `Explorer` | The configurable home page (`UneConfig`) and the sheets of the site's sections. |
| `XWiki.DeFacto.Search`, `Main.SolrSearch` | The customized Solr search and its facets. |
| `XWiki.DeFacto.LnF`, `XWiki.Carousel`, `XWiki.TweetMacro`, `Macros` | Look and feel (style, logos, UI extensions) and the macros used in content (page, resource and fact-check boxes, carousel, tweet, video). |
| `XWiki.DeFacto.Stats` | Visit statistics. |
| `Main`, `Actus`, `Comprendre`, `Explorer`, `Themes`, `Medias`, `About`, `A-propos`, `Mentions-legales`, `Administration` | The structural pages of the public site, which apply the sheets above. |
| `XWiki.XWikiPreferences`, `XWiki.PWA`, `XWiki.Relations`, `XWiki.Notifications`, `XWiki.Like`, `XWiki.EntityNameValidation`, `XWiki.ConsortiumGroup` | Wiki configuration, the PWA, customizations of installed extensions, and the consortium group. |

The pom sets the XAR entry types. `XWikiPreferences`, `UneConfig` and `ConsortiumGroup` are of type `configuration`, which an upgrade never touches, so the wiki keeps its own settings. `Main.WebHome` and two extension configurations use types from `org.xwiki.contrib:api-extra-xar-entry-types`, named after what they allow (whether the page can be edited or deleted, and whether an upgrade overwrites it).

The pom also lists the content pages (the sections, `Themes`, `Medias`, the legal pages and the help page): those are visible, and every other page is a hidden technical page, which `xar:verify` checks.

## Dependencies

The XAR depends on the [rss-importer](../../rss-importer/README.md) jar, which `XWiki.DeFacto.FactCheck.RssFeedImporter` calls, and through it on [rss-core](../../rss-core/README.md). It also needs the extensions listed in [install.md](../../install.md).

## Build

From `defacto-platform`, with JDK 17:

```
mvn clean install -B -ntp -pl rss-core,rss-importer,wikis/main
```

After editing a page's XML, run `mvn xar:format` then `mvn xar:verify` from this module.

## Install

Installing the XAR through Extension Manager also installs the two jars. When it is imported by hand, the importer jar must be installed first: [install.md](../../install.md) gives both procedures.

## Further reading

- [docs/fact-check-data-structures.md](../../docs/fact-check-data-structures.md): the pages, XClasses and ClaimReview JSON of a fact-check.
- [docs/rss-feed-importer.md](../../docs/rss-feed-importer.md): the RSS import, from the button on a media page to the pages it writes.
- [docs/fact-check-database-and-enrichment.md](../../docs/fact-check-database-and-enrichment.md): the export and the enrichment.
