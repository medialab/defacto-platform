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
package com.xwiki.projects.defacto.platform.rss.core;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.xwiki.component.embed.EmbeddableComponentManager;
import org.xwiki.rendering.renderer.BlockRenderer;
import org.xwiki.rendering.renderer.printer.DefaultWikiPrinter;
import org.xwiki.rendering.renderer.printer.WikiPrinter;

import com.rometools.rome.feed.synd.SyndContentImpl;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndEntryImpl;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Uses the reader as a project outside XWiki would, from a plain {@link EmbeddableComponentManager} rather than the
 * test component manager, which is what the module's README shows.
 *
 * @version $Id$
 */
class StandaloneUsageTest
{
    @Test
    void convertsAnItemWithoutAWiki() throws Exception
    {
        EmbeddableComponentManager componentManager = new EmbeddableComponentManager();
        componentManager.initialize(getClass().getClassLoader());
        FactCheckFeedReader reader = componentManager.getInstance(FactCheckFeedReader.class);

        SyndEntry entry = new SyndEntryImpl();
        entry.setTitle("Un titre");
        SyndContentImpl content = new SyndContentImpl();
        content.setValue("<p>Un <strong>corps</strong></p><script>alert(1)</script>");
        entry.setContents(List.of(content));

        FeedRecord record =
            reader.readRecord(entry, new FeedSource("https://media.example/feed"), (url, bytes, type) -> null);

        BlockRenderer renderer = componentManager.getInstance(BlockRenderer.class, "xwiki/2.1");
        WikiPrinter printer = new DefaultWikiPrinter();
        renderer.render(record.getBody(), printer);
        assertEquals("Un **corps**", printer.toString());
        assertEquals(List.of("Dropped a <script> element, as the feed's HTML is not trusted"), record.getWarnings());
    }
}
