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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.xwiki.component.annotation.Component;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.GroupBlock;
import org.xwiki.rendering.block.LinkBlock;
import org.xwiki.rendering.block.MacroBlock;
import org.xwiki.rendering.block.XDOM;
import org.xwiki.rendering.block.match.ClassBlockMatcher;

/**
 * Replaces the {@code <div data-tag="...">} placeholders of a parsed feed body by what the page should hold.
 * <table>
 * <caption>Placeholder replacements</caption>
 * <tr><th>Placeholder</th><th>Becomes</th></tr>
 * <tr><td>any tag whose {@code src} contains {@code youtube}</td><td>{@code {{video url="..."}}}</td></tr>
 * <tr><td>{@code blockquote class="twitter-tweet"}</td><td>{@code {{tweet url="<last link of the quote>"}}}, with the
 * quote's text as content</td></tr>
 * <tr><td>other {@code blockquote}</td><td>a group with class {@code defacto-fact-check-quote}</td></tr>
 * <tr><td>{@code cite}</td><td>a group with class {@code defacto-fact-check-quote-cite}</td></tr>
 * <tr><td>{@code tweet} (FTVI iframe tweets)</td><td>{@code {{tweet url="https://twitter.com/user/status/<id>"}}}
 * </td></tr>
 * <tr><td>{@code figure}, {@code figcaption}</td><td>left for {@link FigureImporter}</td></tr>
 * <tr><td>anything else ({@code script}, {@code iframe})</td><td>{@code {{html clean="false"}}} holding the original
 * element</td></tr>
 * </table>
 *
 * @version $Id$
 */
@Component(roles = PlaceholderReplacer.class)
@Singleton
public class PlaceholderReplacer
{
    /**
     * The attribute that marks a placeholder and holds the original tag name.
     */
    static final String DATA_TAG = "data-tag";

    /**
     * The placeholder of a {@code figure} element.
     */
    static final String FIGURE = "figure";

    /**
     * The placeholder of a {@code figcaption} element.
     */
    static final String FIGCAPTION = "figcaption";

    private static final String CLASS = "class";

    private static final String URL = "url";

    private static final String TWEET = "tweet";

    private static final String CLOSE_DIV = "</div>";

    /**
     * The XHTML renderer renames each attribute the HTML sanitizer disallows (such as {@code allowfullscreen},
     * {@code frameborder} or {@code async}) by prefixing it with {@code data-xwiki-translated-attribute-}
     * ({@code XHTMLWikiPrinter.TRANSLATED_ATTRIBUTE_PREFIX}). Only the XHTML parser removes the prefix, and the raw
     * content of an {@code html} macro is never parsed, so the browser would ignore those attributes.
     */
    private static final Pattern TRANSLATED_ATTRIBUTE =
        Pattern.compile("(\\s)data-xwiki-translated-attribute-([^\\s=\"'>/]+=)");

    @Inject
    private RenderingHelper rendering;

    /**
     * Replaces every placeholder of the XDOM. The blocks are listed before any replacement, so a placeholder nested
     * in a replaced one is still visited, as in the Groovy importer.
     *
     * @param xdom the parsed body
     */
    public void replace(XDOM xdom)
    {
        for (Block block : FactCheckContentConverter.allBlocks(xdom)) {
            String tag = block.getParameter(DATA_TAG);
            if (tag != null) {
                Block replacement = replacementOf(block, tag);
                if (replacement != null) {
                    block.getParent().replaceChild(replacement, block);
                }
            }
        }
    }

    private Block replacementOf(Block block, String tag)
    {
        String src = block.getParameter("src");
        if (src != null && src.indexOf("youtube") > 0) {
            return new MacroBlock("video", parameter(URL, src), true);
        }
        return replacementOfTag(block, tag);
    }

    private Block replacementOfTag(Block block, String tag)
    {
        switch (tag) {
            case "blockquote":
                return quote(block);
            case "cite":
                return group(block, appendClass(block.getParameter(CLASS), "defacto-fact-check-quote-cite"));
            case TWEET:
                String url = "https://twitter.com/user/status/" + block.getParameter("data-tweet-id");
                return new MacroBlock(TWEET, parameter(URL, url), url, false);
            case FIGURE:
            case FIGCAPTION:
                return null;
            default:
                return rawHtml(block, tag);
        }
    }

    /**
     * AFP and FTVI embed tweets as {@code <blockquote class="twitter-tweet">}, whose last link is the tweet. A tweet
     * quote without any link is left as it is.
     */
    private Block quote(Block block)
    {
        if ("twitter-tweet".equals(block.getParameter(CLASS))) {
            List<LinkBlock> links = block.getBlocks(new ClassBlockMatcher(LinkBlock.class), Block.Axes.DESCENDANT);
            if (links.isEmpty()) {
                return null;
            }
            String url = links.get(links.size() - 1).getReference().getReference();
            String text = this.rendering.render(block, "plain/1.0");
            return new MacroBlock(TWEET, parameter(URL, url), text, false);
        }
        return group(block, "defacto-fact-check-quote");
    }

    /**
     * Wraps the original element, with its tag name restored, in an HTML macro that does not clean it. The XHTML
     * renderer is used because the HTML one adds comment characters ({@code /*~/*~}) when serializing.
     */
    private Block rawHtml(Block block, String tag)
    {
        String html = this.rendering.render(block, "xhtml/1.0");
        if (html == null) {
            return null;
        }
        html = Pattern.compile("<div([^>]*)" + DATA_TAG + "=\"" + Pattern.quote(tag) + '"').matcher(html)
            .replaceAll(Matcher.quoteReplacement('<' + tag) + "$1");
        int closing = html.lastIndexOf(CLOSE_DIV);
        if (closing >= 0) {
            html = html.substring(0, closing);
        }
        html += "</" + tag + '>';
        // Give back the original names of the attributes the renderer renamed (see TRANSLATED_ATTRIBUTE).
        html = TRANSLATED_ATTRIBUTE.matcher(html).replaceAll("$1$2");
        return new MacroBlock("html", parameter("clean", "false"), html, false);
    }

    private static Block group(Block block, String cssClass)
    {
        return new GroupBlock(new ArrayList<>(block.getChildren()), parameter(CLASS, cssClass));
    }

    private static String appendClass(String existing, String cssClass)
    {
        return existing == null ? cssClass : existing + ' ' + cssClass;
    }

    private static Map<String, String> parameter(String name, String value)
    {
        Map<String, String> parameters = new HashMap<>();
        parameters.put(name, value);
        return parameters;
    }
}
