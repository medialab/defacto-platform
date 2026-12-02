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
package com.xwiki.projects.defacto.platform.rss.core.internal;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.listener.reference.ResourceReference;
import org.xwiki.rendering.listener.reference.ResourceType;
import org.xwiki.rendering.renderer.BlockRenderer;
import org.xwiki.rendering.renderer.printer.DefaultWikiPrinter;
import org.xwiki.rendering.renderer.printer.WikiPrinter;
import org.xwiki.test.LogLevel;
import org.xwiki.test.annotation.AllComponents;
import org.xwiki.test.junit5.LogCaptureExtension;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectComponentManager;
import org.xwiki.test.mockito.MockitoComponentManager;

import com.rometools.rome.feed.synd.SyndEntry;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.xwiki.projects.defacto.platform.rss.core.ClaimReview;
import com.xwiki.projects.defacto.platform.rss.core.FactCheckFeedReader;
import com.xwiki.projects.defacto.platform.rss.core.FeedCredentials;
import com.xwiki.projects.defacto.platform.rss.core.FeedReadException;
import com.xwiki.projects.defacto.platform.rss.core.FeedRecord;
import com.xwiki.projects.defacto.platform.rss.core.FeedSource;
import com.xwiki.projects.defacto.platform.rss.core.ImageStore;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests {@link DefaultFactCheckFeedReader} and {@link FeedEntryMapper} against a local HTTP server.
 *
 * @version $Id$
 */
@ComponentTest
@AllComponents
class DefaultFactCheckFeedReaderTest
{
    private static final String NO_AUTHORIZATION = "none";

    private static final String BASIC = "Basic dXNlcjpzZWNyZXQ=";

    private static final byte[] IMAGE = {1, 2, 3};

    private static final String JPEG = "image/jpeg";

    @InjectComponentManager
    private MockitoComponentManager componentManager;

    @RegisterExtension
    private LogCaptureExtension logCapture = new LogCaptureExtension(LogLevel.WARN);

    /**
     * The {@code Authorization} header received, by request path.
     */
    private final Map<String, String> authorizations = new ConcurrentHashMap<>();

    /**
     * The URLs handed to the image store.
     */
    private final List<String> stored = new ArrayList<>();

    private final ImageStore images = (url, content, contentType) -> {
        assertArrayEquals(IMAGE, content);
        assertEquals(JPEG, contentType);
        this.stored.add(url);
        return new ResourceReference(url.substring(url.lastIndexOf('/') + 1), ResourceType.ATTACHMENT);
    };

    private HttpServer server;

    private String feedHost;

    private String otherHost;

    private String feed;

    private FactCheckFeedReader reader;

    private BlockRenderer renderer;

    @BeforeEach
    void setUp() throws Exception
    {
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        this.server.createContext("/", this::handle);
        this.server.start();
        int port = this.server.getAddress().getPort();
        // The feed and its header image are on the feed's host; the body image is on another host name.
        this.feedHost = "http://localhost:" + port;
        this.otherHost = "http://127.0.0.1:" + port;
        this.feed = feed(this.feedHost, this.otherHost);
        this.reader = this.componentManager.getInstance(FactCheckFeedReader.class);
        this.renderer = this.componentManager.getInstance(BlockRenderer.class, "xwiki/2.1");
    }

    @AfterEach
    void tearDown()
    {
        this.server.stop(0);
    }

    private FeedSource source()
    {
        String feedUrl = this.feedHost + "/feed";
        return new FeedSource(feedUrl).setCredentials(FeedCredentials.parse("user:secret", URI.create(feedUrl)))
            .setSiteUrl("https://factuel.example").setRemoveFirstParagraph(true);
    }

    @Test
    void readsAFactCheckWithItsImagesAndClaimReview() throws Exception
    {
        FeedSource source = source();
        List<SyndEntry> entries = this.reader.readEntries(source);
        assertEquals(3, entries.size());

        FeedRecord record = this.reader.readRecord(entries.get(0), source, this.images);

        assertEquals(List.of(), record.getWarnings());
        assertEquals("La Terre est plate ?", record.getTitle());
        assertEquals("redaction@afp.com (Jean Dupont)", record.getAuthor());
        assertEquals("https://factuel.afp.com/doc.afp.com.1", record.getLink());
        assertEquals("http://d.afp.com/doc-1", record.getGuid());
        assertNotNull(record.getPublishedDate());
        assertEquals(List.of("Science"), record.getMediaTopics());
        assertEquals(List.of("France"), record.getLocations());
        assertEquals(List.of("terre", "plat"), record.getTags());
        assertEquals("(((\nLe chapeau\n)))", render(record.getLead()));
        // The first paragraph repeats the lead, so it is removed.
        assertEquals("Corps [[image:attach:body.jpg]]\n\n[[lien>>url:https://factuel.example/autre]]",
            render(record.getBody()));
        assertTrue(record.getHtml().startsWith("<p>Le chapeau\n</p>"), record.getHtml());

        assertEquals(this.feedHost + "/header.jpg", record.getHeaderImageUrl());
        assertEquals(new ResourceReference("header.jpg", ResourceType.ATTACHMENT), record.getHeaderImageReference());
        assertEquals("(((\n**Légende**\n)))", render(record.getHeaderImageCaption()));
        assertEquals("AFP", record.getHeaderImageCredit());
        assertNull(record.getHeaderAudioUrl());
        assertEquals(List.of(this.feedHost + "/header.jpg", this.otherHost + "/body.jpg"), this.stored);

        ClaimReview review = record.getClaimReview();
        assertTrue(review.hasFields());
        assertEquals("La Terre est plate", review.getClaimReviewed());
        assertEquals("1", review.getReviewRatingValue());
        assertTrue(review.getJson().startsWith("[\n    {"), review.getJson());

        // The account goes to the feed's host only.
        assertEquals(BASIC, this.authorizations.get("/feed"));
        assertEquals(BASIC, this.authorizations.get("/header.jpg"));
        assertEquals(NO_AUTHORIZATION, this.authorizations.get("/body.jpg"));
    }

    @Test
    void readsTheAudioAndTheEnclosedBodyAndKeepsAnInvalidClaimReview() throws Exception
    {
        FeedSource source = source();

        FeedRecord record = this.reader.readRecord(this.reader.readEntries(source).get(1), source, this.images);

        // The audio media:content of the media:group wins over the audio enclosure.
        assertEquals("https://audio.example/b.mp3", record.getHeaderAudioUrl());
        assertEquals("(((\nÉcouter\n)))", render(record.getHeaderAudioDescription()));
        assertNull(record.getHeaderImageUrl());
        // content:enclosed is the body, rather than content:encoded; its first paragraph is removed.
        assertEquals("Le corps enclos", render(record.getBody()));
        assertNull(record.getLead());
        assertFalse(record.getClaimReview().hasFields());
        assertEquals("{not json", record.getClaimReview().getJson());
        assertEquals(1, record.getWarnings().size());
        assertTrue(record.getWarnings().get(0).startsWith("The ClaimReview is not valid JSON, it is stored as it is: "),
            record.getWarnings().get(0));
        assertEquals(List.of(), this.stored);
    }

    @Test
    void keepsTheUrlsOfTheImagesThatCannotBeDownloaded() throws Exception
    {
        FeedSource source = source().setRemoveFirstParagraph(false);

        FeedRecord record = this.reader.readRecord(this.reader.readEntries(source).get(2), source, this.images);

        String header = this.feedHost + "/missing/header.jpg";
        String body = this.otherHost + "/missing/body.jpg";
        assertEquals(header, record.getHeaderImageUrl());
        assertNull(record.getHeaderImageReference());
        assertEquals("[[image:" + body + "]]", render(record.getBody()));
        assertEquals(List.of("No file found at " + header, "No image found at " + body), record.getWarnings());
        assertNull(record.getClaimReview());
        assertEquals(List.of(), this.stored);
        assertTrue(this.logCapture.getMessage(0).startsWith("Failed to download [" + header + "]"));
        assertTrue(this.logCapture.getMessage(1).startsWith("Failed to download [" + body + "]"));
    }

    @Test
    void failsWhenTheFeedCannotBeRead()
    {
        FeedReadException exception = assertThrows(FeedReadException.class,
            () -> this.reader.readEntries(new FeedSource(this.feedHost + "/missing/feed")));

        assertEquals("Failed to read the feed [" + this.feedHost + "/missing/feed]", exception.getMessage());
    }

    private String render(Block block)
    {
        WikiPrinter printer = new DefaultWikiPrinter();
        this.renderer.render(block, printer);
        return printer.toString();
    }

    private void handle(HttpExchange exchange) throws IOException
    {
        String path = exchange.getRequestURI().getPath();
        this.authorizations.put(path,
            exchange.getRequestHeaders().getOrDefault("Authorization", List.of(NO_AUTHORIZATION)).get(0));
        if (path.startsWith("/missing")) {
            exchange.sendResponseHeaders(404, -1);
        } else {
            byte[] body = "/feed".equals(path) ? this.feed.getBytes(StandardCharsets.UTF_8) : IMAGE;
            exchange.getResponseHeaders().add("Content-Type", "/feed".equals(path) ? "application/rss+xml" : JPEG);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        }
        exchange.close();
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
                  <title>Un podcast</title>
                  <content:encoded><![CDATA[<p>Ignoré</p>]]></content:encoded>
                  <content:enclosed><![CDATA[<p>Le chapeau</p><p>Le corps enclos</p>]]></content:enclosed>
                  <enclosure url="https://audio.example/a.mp3" type="audio/mpeg" length="3"/>
                  <media:group>
                    <media:content url="https://audio.example/b.mp3" type="audio/mpeg">
                      <media:description>Écouter</media:description>
                    </media:content>
                  </media:group>
                  <schema:review><![CDATA[ {not json ]]></schema:review>
                </item>
                <item>
                  <title>Images manquantes</title>
                  <content:encoded><![CDATA[<p><img src="OTHER/missing/body.jpg"/></p>]]></content:encoded>
                  <enclosure url="FEED/missing/header.jpg" type="image/jpeg" length="3"/>
                </item>
              </channel>
            </rss>
            """.replace("FEED", feedHost).replace("OTHER", otherHost);
    }
}
