/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package com.xwiki.projects.defacto.platform.rss.internal;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.LocalDocumentReference;
import org.xwiki.model.validation.EntityNameValidationConfiguration;
import org.xwiki.model.validation.EntityNameValidationManager;
import org.xwiki.test.LogLevel;
import org.xwiki.test.annotation.AllComponents;
import org.xwiki.test.junit5.LogCaptureExtension;
import org.xwiki.test.junit5.mockito.MockComponent;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.doc.XWikiAttachment;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.objects.BaseObject;
import com.xpn.xwiki.objects.classes.BaseClass;
import com.xpn.xwiki.test.MockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.InjectMockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.OldcoreTest;
import com.xwiki.projects.defacto.platform.rss.ImportResult;
import com.xwiki.projects.defacto.platform.rss.ImportedEntry;
import com.xwiki.projects.defacto.platform.rss.RssFeedImportException;
import com.xwiki.projects.defacto.platform.rss.RssFeedImporter;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Imports a feed served over HTTP into an in-memory wiki.
 *
 * @version $Id$
 */
@OldcoreTest
@AllComponents
class DefaultRssFeedImporterTest
{
    private static final String WIKI = "xwiki";

    private static final List<String> MEDIA_SPACE = List.of("Medias", "Factuel");

    private static final DocumentReference MEDIA = new DocumentReference(WIKI, MEDIA_SPACE, "WebHome");

    private static final DocumentReference FACT_CHECK =
        new DocumentReference(WIKI, List.of("Medias", "Factuel", "Fact-checks", "La Terre est plate ?"), "WebHome");

    private static final DocumentReference EXISTING =
        new DocumentReference(WIKI, List.of("Medias", "Factuel", "Fact-checks", "Déjà là"), "WebHome");

    private static final LocalDocumentReference FACT_CHECK_CLASS =
        new LocalDocumentReference(List.of("XWiki", "DeFacto", "FactCheck"), "FactCheckClass");

    private static final LocalDocumentReference CLAIM_REVIEW_CLASS =
        new LocalDocumentReference(List.of("XWiki", "DeFacto", "Review"), "ClaimReviewClass");

    private static final String NO_AUTHORIZATION = "none";

    private static final String SKIPPED_UNTITLED =
        "Skipped an item without title in the feed of [xwiki:Medias.Factuel.WebHome]";

    private static final String BASIC = "Basic dXNlcjpzZWNyZXQ=";

    private static final byte[] IMAGE = {1, 2, 3};

    @InjectMockitoOldcore
    private MockitoOldcore oldcore;

    @RegisterExtension
    private LogCaptureExtension logCapture = new LogCaptureExtension(LogLevel.WARN);

    @MockComponent
    private EntityNameValidationManager entityNameValidationManager;

    @MockComponent
    private EntityNameValidationConfiguration entityNameValidationConfiguration;

    private final Map<String, String> authorizations = new ConcurrentHashMap<>();

    private HttpServer server;

    private String feed;

    private RssFeedImporter importer;

    @BeforeEach
    void setUp() throws Exception
    {
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        this.server.createContext("/", this::handle);
        this.server.start();
        int port = this.server.getAddress().getPort();
        // The feed and its header image are on the feed's host; the body image is on another host name.
        this.feed = feed("http://localhost:" + port, "http://127.0.0.1:" + port);

        when(this.oldcore.getMockContextualAuthorizationManager().hasAccess(any())).thenReturn(true);
        when(this.oldcore.getMockContextualAuthorizationManager().hasAccess(any(), any())).thenReturn(true);
        // Document#save() checks edit right through the right service.
        when(this.oldcore.getMockRightService().hasAccessLevel(any(), any(), any(), any())).thenReturn(true);
        // The importer page's author has Programming Right, so the pages are saved as the current user.
        when(this.oldcore.getMockRightService().hasProgrammingRights(any())).thenReturn(true);
        when(this.entityNameValidationConfiguration.useTransformation()).thenReturn(false);

        XWikiContext xcontext = this.oldcore.getXWikiContext();
        createClass(new DocumentReference(FACT_CHECK_CLASS, this.oldcore.getXWikiContext().getWikiReference()),
            "pdate", "published");
        createClass(new DocumentReference(CLAIM_REVIEW_CLASS, xcontext.getWikiReference()),
            "itemReviewedDatePublished", null);
        createMedia("http://localhost:" + port + "/feed", "https://factuel.example");
        XWikiDocument account = new XWikiDocument(new DocumentReference(WIKI, MEDIA_SPACE, "RssAccount"));
        account.setContent("user:secret\n");
        this.oldcore.getSpyXWiki().saveDocument(account, xcontext);
        this.oldcore.getSpyXWiki().saveDocument(new XWikiDocument(EXISTING), xcontext);

        this.importer = this.oldcore.getMocker().getInstance(RssFeedImporter.class);
    }

    @AfterEach
    void tearDown()
    {
        this.server.stop(0);
    }

    @Test
    void importsTheNewItemsOfTheFeed() throws Exception
    {
        ImportResult result = this.importer.importFeed(MEDIA, false);

        // The item whose page exists and the item without a title are skipped.
        assertEquals(1, result.getCount());
        ImportedEntry entry = result.getEntries().get(0);
        assertEquals(FACT_CHECK, entry.getReference());
        assertEquals(List.of(), entry.getWarnings());

        XWikiContext xcontext = this.oldcore.getXWikiContext();
        XWikiDocument page = this.oldcore.getSpyXWiki().getDocument(FACT_CHECK, xcontext);
        assertFalse(page.isNew());
        assertTrue(page.isHidden());
        assertEquals("La Terre est plate ?", page.getTitle());
        // Factuel's first paragraph repeats the lead, so it is removed.
        assertEquals("Corps [[image:attach:body.jpg]]\n\n[[lien>>url:https://factuel.example/autre]]",
            page.getContent());
        assertAttachment(page, "header.jpg");
        assertAttachment(page, "body.jpg");

        BaseObject factCheck = page.getXObject(FACT_CHECK_CLASS);
        assertEquals("header.jpg", factCheck.getStringValue("headerImage"));
        // The fragment is wrapped in a div before parsing, as the Groovy importer did, hence the group.
        assertEquals("(((\n**Légende**\n)))", factCheck.getLargeStringValue("headerImageCaption"));
        assertEquals("AFP", factCheck.getLargeStringValue("headerImageCredits"));
        assertEquals("(((\nLe chapeau\n)))", factCheck.getLargeStringValue("chapeau"));
        assertEquals("redaction@afp.com (Jean Dupont)", factCheck.getLargeStringValue("authors"));
        assertEquals("https://factuel.afp.com/doc.afp.com.1", factCheck.getLargeStringValue("link"));
        assertEquals("http://d.afp.com/doc-1", factCheck.getLargeStringValue("guid"));
        assertNotNull(factCheck.getDateValue("pdate"));
        assertEquals("Science", factCheck.getLargeStringValue("mediaTopics"));
        assertEquals("France", factCheck.getLargeStringValue("locations"));
        assertEquals("terre\nplat", factCheck.getLargeStringValue("categories"));
        assertEquals("Medias.Factuel.WebHome", factCheck.getLargeStringValue("media"));
        assertEquals(0, factCheck.getIntValue("published"));
        assertTrue(factCheck.getLargeStringValue("contentHtml").startsWith("<p>Le chapeau\n</p>"),
            factCheck.getLargeStringValue("contentHtml"));

        BaseObject claimReview = page.getXObject(CLAIM_REVIEW_CLASS);
        assertEquals("La Terre est plate", claimReview.getLargeStringValue("claimReviewed"));
        assertEquals("1", claimReview.getLargeStringValue("reviewRatingValue"));
        assertNotNull(claimReview.getDateValue("itemReviewedDatePublished"));
        assertTrue(claimReview.getLargeStringValue("json").startsWith("[\n    {"));

        // The account goes to the feed's host only.
        assertEquals(BASIC, this.authorizations.get("/feed"));
        assertEquals(BASIC, this.authorizations.get("/header.jpg"));
        assertEquals(NO_AUTHORIZATION, this.authorizations.get("/body.jpg"));

        // A second import finds the page and skips the item.
        assertEquals(0, this.importer.importFeed(MEDIA, false).getCount());
        assertEquals(SKIPPED_UNTITLED, this.logCapture.getMessage(0));
        assertEquals(SKIPPED_UNTITLED, this.logCapture.getMessage(1));
    }

    @Test
    void dryRunDoesNotSave() throws Exception
    {
        ImportResult result = this.importer.importFeed(MEDIA, true);

        assertTrue(result.isDryRun());
        assertEquals(1, result.getCount());
        assertTrue(result.getEntries().get(0).getContent().startsWith("Corps"));
        assertTrue(this.oldcore.getSpyXWiki().getDocument(FACT_CHECK, this.oldcore.getXWikiContext()).isNew());
        assertEquals(SKIPPED_UNTITLED, this.logCapture.getMessage(0));
    }

    @Test
    void failsWhenTheMediaHasNoFeed() throws Exception
    {
        createMedia("", null);

        RssFeedImportException exception =
            assertThrows(RssFeedImportException.class, () -> this.importer.importFeed(MEDIA, false));
        assertEquals("The media [xwiki:Medias.Factuel.WebHome] has no feed", exception.getMessage());
    }

    private void assertAttachment(XWikiDocument page, String attachmentName) throws Exception
    {
        XWikiAttachment attachment = page.getAttachment(attachmentName);
        assertNotNull(attachment, attachmentName);
        assertArrayEquals(IMAGE,
            IOUtils.toByteArray(attachment.getContentInputStream(this.oldcore.getXWikiContext())));
    }

    private void handle(HttpExchange exchange) throws IOException
    {
        String path = exchange.getRequestURI().getPath();
        this.authorizations.put(path,
            exchange.getRequestHeaders().getOrDefault("Authorization", List.of(NO_AUTHORIZATION)).get(0));
        byte[] body = "/feed".equals(path) ? this.feed.getBytes(StandardCharsets.UTF_8) : IMAGE;
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
        exchange.close();
    }

    private void createClass(DocumentReference reference, String dateField, String booleanField) throws Exception
    {
        XWikiContext xcontext = this.oldcore.getXWikiContext();
        XWikiDocument classDocument = this.oldcore.getSpyXWiki().getDocument(reference, xcontext);
        BaseClass xclass = classDocument.getXClass();
        for (String field : List.of("headerImage", "headerImageCaption", "headerImageCredits", "headerAudio",
            "headerAudioDescription", "chapeau", "contentHtml", "authors", "link", "guid", "mediaTopics", "locations",
            "categories", "media", "claimReviewed", "itemReviewedAuthorName", "itemReviewedAuthorType",
            "itemReviewedAuthorUrl", "itemReviewedAppearanceUrl", "reviewRatingValue", "reviewRatingAlternateName",
            "json")) {
            xclass.addTextAreaField(field, field, 40, 5);
        }
        xclass.addDateField(dateField, dateField);
        if (booleanField != null) {
            xclass.addBooleanField(booleanField, booleanField, "yesno");
        }
        this.oldcore.getSpyXWiki().saveDocument(classDocument, xcontext);
    }

    private void createMedia(String feedUrl, String site) throws Exception
    {
        XWikiContext xcontext = this.oldcore.getXWikiContext();
        XWikiDocument media = new XWikiDocument(MEDIA);
        BaseObject mediaObject = media.newXObject(
            new LocalDocumentReference(List.of("XWiki", "DeFacto", "Media"), "MediaClass"), xcontext);
        mediaObject.setStringValue("feed", feedUrl);
        if (site != null) {
            mediaObject.setStringValue("site", site);
        }
        this.oldcore.getSpyXWiki().saveDocument(media, xcontext);
    }

    private static String feed(String feedHost, String otherHost)
    {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/"
                xmlns:media="http://search.yahoo.com/mrss/" xmlns:schema="https://schema.org/">
              <channel>
                <title>Factuel</title>
                <link>https://factuel.afp.com</link>
                <description>AFP Factuel</description>
                <item>
                  <title>  La Terre est plate ?  </title>
                  <link>https://factuel.afp.com/doc.afp.com.1</link>
                  <guid isPermaLink="false">http://d.afp.com/doc-1</guid>
                  <pubDate>Mon, 08 Jan 2024 10:00:00 GMT</pubDate>
                  <author>redaction@afp.com (Jean Dupont)</author>
                  <category>Media topic/Science</category>
                  <category>Location/France</category>
                  <category>Tags/terre</category>
                  <category>plat</category>
                  <description><![CDATA[<p>Le chapeau</p>]]></description>
                  <content:encoded><![CDATA[<p>Le chapeau</p><p>Corps <img src="OTHER/body.jpg"/></p>\
            <p><a href="/autre">lien</a></p>]]></content:encoded>
                  <enclosure url="FEED/header.jpg" type="image/jpeg" length="3"/>
                  <media:content url="FEED/header.jpg" type="image/jpeg">
                    <media:description><![CDATA[<b>Légende</b>]]></media:description>
                    <media:credit>AFP</media:credit>
                  </media:content>
                  <schema:review><![CDATA[[{"@type": "ClaimReview", "claimReviewed": "La Terre est plate",
                    "itemReviewed": {"datePublished": "2024-01-05"},
                    "reviewRating": {"ratingValue": 1, "alternateName": "Faux"}}]]]></schema:review>
                </item>
                <item>
                  <title>Déjà là</title>
                  <description>Déjà importé</description>
                </item>
                <item>
                  <description>Sans titre</description>
                </item>
              </channel>
            </rss>
            """.replace("FEED", feedHost).replace("OTHER", otherHost);
    }
}
