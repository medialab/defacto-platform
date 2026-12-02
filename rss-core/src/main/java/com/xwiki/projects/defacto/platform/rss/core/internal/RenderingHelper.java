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

import java.io.StringReader;

import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;

import org.slf4j.Logger;
import org.xwiki.component.annotation.Component;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.XDOM;
import org.xwiki.rendering.parser.Parser;
import org.xwiki.rendering.renderer.BlockRenderer;
import org.xwiki.rendering.renderer.printer.DefaultWikiPrinter;
import org.xwiki.rendering.renderer.printer.WikiPrinter;

/**
 * Parses HTML and renders blocks, returning {@code null} on failure, so that a fragment that cannot be converted
 * leaves a warning rather than failing the whole item.
 * <p>
 * The parser and renderers are looked up at each call rather than injected, because the {@code html/4.01} parser is
 * an installed extension: an injected one would keep the importer from loading at all when it is missing.
 *
 * @version $Id$
 */
@Component(roles = RenderingHelper.class)
@Singleton
public class RenderingHelper
{
    /**
     * The syntax of the generated page content.
     */
    public static final String XWIKI_21 = "xwiki/2.1";

    /**
     * The syntax of the feeds' HTML.
     */
    public static final String HTML_401 = "html/4.01";

    @Inject
    private Logger logger;

    @Inject
    @Named("context")
    private Provider<ComponentManager> componentManagerProvider;

    /**
     * @param html the HTML to parse
     * @return the parsed XDOM, or {@code null} when the parser is missing or fails
     */
    public XDOM parseHtml(String html)
    {
        try {
            Parser parser = this.componentManagerProvider.get().getInstance(Parser.class, HTML_401);
            return parser.parse(new StringReader(html));
        } catch (Exception e) {
            this.logger.warn("Failed to parse HTML: [{}]", e.getMessage());
            this.logger.debug("Parse failure:", e);
            return null;
        }
    }

    /**
     * @param block the block to render
     * @param syntaxId the output syntax, such as {@code xwiki/2.1}
     * @return the rendered block, or {@code null} when the renderer is missing or fails
     */
    public String render(Block block, String syntaxId)
    {
        try {
            BlockRenderer renderer = this.componentManagerProvider.get().getInstance(BlockRenderer.class, syntaxId);
            WikiPrinter printer = new DefaultWikiPrinter();
            renderer.render(block, printer);
            return printer.toString();
        } catch (Exception e) {
            this.logger.warn("Failed to render a block to [{}]: [{}]", syntaxId, e.getMessage());
            this.logger.debug("Render failure:", e);
            return null;
        }
    }

    /**
     * Parses an HTML fragment, such as a lead paragraph or an image caption. The fragment is wrapped in a
     * {@code div} before parsing, so that the XDOM is a single group whatever the fragment holds.
     *
     * @param html the HTML fragment
     * @return the parsed fragment, or {@code null} on failure
     */
    public XDOM htmlFragmentToXdom(String html)
    {
        return parseHtml("<div>" + html.trim() + "</div>");
    }
}
