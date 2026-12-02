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

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.rendering.block.XDOM;
import org.xwiki.rendering.listener.reference.ResourceReference;
import org.xwiki.rendering.listener.reference.ResourceType;
import org.xwiki.rendering.renderer.BlockRenderer;
import org.xwiki.rendering.renderer.printer.DefaultWikiPrinter;
import org.xwiki.rendering.renderer.printer.WikiPrinter;
import org.xwiki.test.annotation.AllComponents;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectComponentManager;
import org.xwiki.test.mockito.MockitoComponentManager;

import com.xwiki.projects.defacto.platform.rss.core.FeedSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests {@link HtmlBodyConverter} with the real {@code html/4.01} parser and XWiki 2.1 renderer.
 *
 * @version $Id$
 */
@ComponentTest
@AllComponents
class HtmlBodyConverterTest
{
    private static final String SITE = "https://site.example/";

    @InjectComponentManager
    private MockitoComponentManager componentManager;

    private HtmlBodyConverter converter;

    private BlockRenderer renderer;

    /**
     * The URLs passed to the image importer.
     */
    private final List<String> requestedImages = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception
    {
        this.converter = this.componentManager.getInstance(HtmlBodyConverter.class);
        this.renderer = this.componentManager.getInstance(BlockRenderer.class, "xwiki/2.1");
    }

    /**
     * The warnings of the last conversion.
     */
    private final List<String> warnings = new ArrayList<>();

    /**
     * Converts with a trusted source, as DE FACTO's feeds are.
     */
    private String convert(String html, boolean factuel)
    {
        return convert(html, new FeedSource("https://site.example/feed").setSiteUrl(SITE)
            .setRemoveFirstParagraph(factuel).setTrustedHtml(true));
    }

    /**
     * Stores every image as an attachment named after its last path segment, except those whose URL ends with
     * {@code fail.jpg}, and renders the result as XWiki 2.1.
     */
    private String convert(String html, FeedSource source)
    {
        XDOM xdom = this.converter.convert(html, source, url -> {
            this.requestedImages.add(url);
            return url.endsWith("fail.jpg") ? null
                : new ResourceReference(url.substring(url.lastIndexOf('/') + 1), ResourceType.ATTACHMENT);
        }, this.warnings);
        WikiPrinter printer = new DefaultWikiPrinter();
        this.renderer.render(xdom, printer);
        return printer.toString();
    }

    @Test
    void turnsAYouTubeIframeIntoAVideoMacro()
    {
        assertEquals("Intro{{video url=\"https://www.youtube.com/embed/abc\"/}}",
            convert("<p>Intro</p><iframe width=\"560\" src=\"https://www.youtube.com/embed/abc\"></iframe>", false));
    }

    @Test
    void turnsATwitterQuoteIntoATweetMacroAndDropsTheWidgetScript()
    {
        assertEquals("""
            {{tweet url="https://twitter.com/user/status/123?ref=x"}}
            Hello

            \u2014 User (@user) January 1, 2024
            {{/tweet}}""", convert("<blockquote class=\"twitter-tweet\"><p lang=\"fr\">Hello</p>&mdash; User (@user) "
            + "<a href=\"https://twitter.com/user/status/123?ref=x\">January 1, 2024</a></blockquote>"
            + "<script async src=\"https://platform.twitter.com/widgets.js\" charset=\"utf-8\"></script>", false));
    }

    @Test
    void dropsTheXWidgetScript()
    {
        assertEquals("""
            {{tweet url="https://x.com/user/status/789"}}
            Bonjour

            \u2014 User December 1, 2026
            {{/tweet}}""", convert("<blockquote class=\"twitter-tweet\"><p>Bonjour</p>&mdash; User "
            + "<a href=\"https://x.com/user/status/789\">December 1, 2026</a></blockquote>"
            + "<script async src=\"https://platform.x.com/widgets.js\" charset=\"utf-8\"></script>"
            + "<script src=\"//platform.twitter.com/widgets.js\"></script>", false));
    }

    @Test
    void turnsQuotesAndCitesIntoGroups()
    {
        assertEquals("""
            (% class="fact-check-quote" %)
            (((
            Une citation

            (% class="source fact-check-quote-cite" %)
            (((
            Quelqu'un
            )))
            )))""",
            convert("<blockquote><p>Une citation</p><cite class=\"source\">Quelqu'un</cite></blockquote>", false));
    }

    @Test
    void turnsAnFtviIframeTweetIntoATweetMacroAndDropsTheTrackers()
    {
        assertEquals("""
            {{tweet url="https://twitter.com/user/status/456"}}
            https://twitter.com/user/status/456
            {{/tweet}}""", convert("<iframe title=\"Twitter settings iframe\" src=\"x\"></iframe>"
            + "<iframe title=\"Twitter analytics iframe\" src=\"z\"></iframe>"
            + "<iframe data-tweet-id=\"456\" src=\"y\"></iframe>", false));
    }

    @Test
    void keepsOtherScriptsAndIframesInHtmlMacros()
    {
        assertEquals("""
            Avant

            {{html clean="false"}}
            <script  type="text/javascript"><p>var a = 1;</p></script>
            {{/html}}

            {{html clean="false"}}
            <iframe  src="https://dw.example/x"></iframe>
            {{/html}}""", convert("<p>Avant</p><script type=\"text/javascript\">var a = 1;</script>"
            + "<iframe src=\"https://dw.example/x\"></iframe>", false));
    }

    @Test
    void keepsTheAttributesTheSanitizerRenames()
    {
        assertEquals("""
            {{html clean="false"}}
            <iframe allowfullscreen="allowfullscreen"  frameborder="0" height="450" src="https://fb.example/video"></iframe>
            {{/html}}

            {{html clean="false"}}
            <script async="async"  src="//www.instagram.com/embed.js"></script>
            {{/html}}""", convert("<iframe src=\"https://fb.example/video\" height=\"450\" frameborder=\"0\" "
            + "allowfullscreen></iframe><script async src=\"//www.instagram.com/embed.js\"></script>", false));
    }

    @Test
    void attachesFigureImagesRemovesFactuelLeadAndMakesLinksAbsolute()
    {
        assertEquals("""
            {{figure}}
            [[image:attach:a.jpg]]

            {{figureCaption}}
            (% data-tag="figcaption" %)
            (((
            (% itemprop="caption" %)La légende(%%) (% itemprop="credit" %)AFP
            )))
            {{/figureCaption}}
            {{/figure}}

            Fin [[lien>>url:https://site.example/article/1]]""",
            convert("<p>Lead</p><figure class=\"image\"><img src=\"https://img.example/a.jpg\" alt=\"A\"/>"
                + "<figcaption><span itemprop=\"caption\">La légende</span> <span itemprop=\"credit\">AFP</span>"
                + "</figcaption></figure><p>Fin <a href=\"/article/1\">lien</a></p>", true));
        assertEquals(List.of("https://img.example/a.jpg"), this.requestedImages);
    }

    @Test
    void leavesAFigureWhoseImageFailsAsItIs()
    {
        assertEquals("""
            (% data-tag="figure" %)
            (((
            [[image:https://img.example/fail.jpg]]
            )))""", convert("<figure><img src=\"https://img.example/fail.jpg\"/></figure>", false));
    }

    @Test
    void attachesPlainImagesAndKeepsThoseThatFail()
    {
        assertEquals("""
            Lead

            Corps [[image:attach:b.jpg]] et [[image:https://img.example/fail.jpg]]""",
            convert("<p>Lead</p><p>Corps <img src=\"https://img.example/b.jpg\"/> et "
                + "<img src=\"https://img.example/fail.jpg\"/></p>", false));
    }

    @Test
    void usesTheSourceQuoteClasses()
    {
        assertEquals("""
            (% class="q" %)
            (((
            Une citation

            (% class="c" %)
            (((
            Quelqu'un
            )))
            )))""", convert("<blockquote><p>Une citation</p><cite>Quelqu'un</cite></blockquote>",
            new FeedSource("https://site.example/feed").setQuoteClasses("q", "c")));
    }

    @Test
    void dropsScriptsAndIframesOfAnUntrustedFeedButKeepsVideosAndTweets()
    {
        assertEquals("""
            Avant{{video url="https://www.youtube.com/embed/abc"/}}

            {{tweet url="https://twitter.com/user/status/456"}}
            https://twitter.com/user/status/456
            {{/tweet}}

            Après""", convert("<p>Avant</p><script>alert(1)</script><iframe src=\"https://dw.example/x\"></iframe>"
            + "<iframe src=\"https://www.youtube.com/embed/abc\"></iframe>"
            + "<iframe data-tweet-id=\"456\" src=\"y\"></iframe><p>Après</p>",
            new FeedSource("https://site.example/feed")));
        assertEquals(List.of("Dropped a <script> element, as the feed's HTML is not trusted",
            "Dropped a <iframe> element, as the feed's HTML is not trusted"), this.warnings);
    }

    @Test
    void makesRootRelativeLinksAbsoluteWithTheirQueryAndAnchor()
    {
        assertEquals("[[a>>url:https://site.example/article?id=1#top]] [[b>>path:relative/page]] "
            + "[[c>>url:https://other.example/x]]",
            convert("<p><a href=\"/article?id=1#top\">a</a> <a href=\"relative/page\">b</a> "
                + "<a href=\"https://other.example/x\">c</a></p>", false));
    }

    @Test
    void leavesRootRelativeLinksWithoutASite()
    {
        assertEquals("[[a>>path:/article]]",
            convert("<p><a href=\"/article\">a</a></p>", new FeedSource("https://site.example/feed")));
    }

    @Test
    void protectsTheTagsTheParserWouldLose()
    {
        assertEquals("<div data-tag=\"figure\" class=\"a\"><div data-tag=\"figcaption\">c</div></div>"
            + "<div data-tag=\"blockquote\"><div data-tag=\"cite\">x</div></div>",
            HtmlBodyConverter.protect(
                "<figure class=\"a\"><figcaption>c</figcaption></figure><blockquote><cite>x</cite></blockquote>"));
    }
}
