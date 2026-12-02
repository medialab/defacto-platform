# 1. Setup of the wiki

## WAR 

XWiki Standard 13.4.5.

No specific configuration.

## Wikis

The project consists of a main wiki installed with the standard flavor.

## Extensions

Install the following extensions:

* Video macro: org.xwiki.contrib:macro-video version 1.14.1
* HTML 4.01 syntax extension: org.xwiki.rendering:xwiki-rendering-syntax-html 13.4.3
* HTTP application: org.xwiki.contrib:xwiki-http-lib version 1.0
* Relations application: org.xwiki.contrib:application-relations-ui version 3.0
* OpenCSV: com.opencsv:opencsv version 3.10
* Script Component
* Social Media Share extension: https://git.xwikisas.com/xwiki-sas-cpt/defacto/application-socialmediashare
* DE FACTO RSS Feed Importer: com.xwiki.projects.defacto.platform:xwiki-defacto-platform-rss-importer, at the version of the XAR, built from the `rss-importer` module, with `com.xwiki.projects.defacto.platform:xwiki-defacto-platform-rss-core` at the same version, built from the `rss-core` module. Importing the XAR by hand installs neither, and the media pages' import button fails without them. It needs the HTML 4.01 syntax extension above.

Uninstall the following extensions:

* XWiki Standard Tour: org.xwiki.platform:xwiki-platform-distribution-flavor-tour
* XWiki Default Templates: org.xwiki.contrib.templates:application-templates-ui

## Apache

* robots.txt: remove this line if present so that attachments get indexed and Twitter fetches the images correctly: ```Disallow: /xwiki/bin/download/```

# 2. Installation of the custom code

## File system modules 

No specific configuration.

* Fix for XWIKI-19444: copy custom upload.js located in web/resources/uicomponents/widgets over the default one and 
  remove upload.min.js

## Main wiki

### New Install

* Delete page "Main.WebHome" without deleting its children.
* Download XAR 
* Update wiki to monolingual, French only (check)
* Import XAR with Admin account, with options "reset history to 1.1", and "import as backup package" activated
* Add API key in xwiki.cfg: defacto.api.key
* Add BasicAuth accounts for protected feeds: for each such media, create the page `Medias.<Media>.RssAccount` with `username:password` as its only content, and restrict its view right to `XWikiAdminGroup`. The account is sent to the feed's host only.

### Upgrade

* Install or upgrade the DE FACTO RSS Feed Importer extension at the version of the XAR (see Extensions)
* Download XAR
* Import XAR with Admin account, with options "reset history to 1.1", and "import as backup package" activated
