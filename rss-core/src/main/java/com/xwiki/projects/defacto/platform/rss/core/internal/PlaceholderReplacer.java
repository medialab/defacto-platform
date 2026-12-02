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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

import com.xwiki.projects.defacto.platform.rss.core.FeedSource;

/**
 * Replaces the {@code <div data-tag="...">} placeholders of a parsed feed body by what the page should hold.
 * <table>
 * <caption>Placeholder replacements</caption>
 * <tr><th>Placeholder</th><th>Becomes</th></tr>
 * <tr><td>any tag whose {@code src} contains {@code youtube}</td><td>{@code {{video url="..."}}}</td></tr>
 * <tr><td>{@code blockquote class="twitter-tweet"}</td><td>{@code {{tweet url="<last link of the quote>"}}}, with the
 * quote's text as content</td></tr>
 * <tr><td>other {@code blockquote}</td><td>a group with the source's quote class</td></tr>
 * <tr><td>{@code cite}</td><td>a group to whose classes the source's cite class is added</td></tr>
 * <tr><td>{@code tweet} (FTVI iframe tweets)</td><td>{@code {{tweet url="https://twitter.com/user/status/<id>"}}}
 * </td></tr>
 * <tr><td>{@code figure}, {@code figcaption}</td><td>left for {@link FigureImporter}</td></tr>
 * <tr><td>anything else ({@code script}, {@code iframe})</td><td>{@code {{html clean="false"}}} holding the original
 * element when the source's HTML is trusted; otherwise nothing, with a warning</td></tr>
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

    private static final String SRC = "src";

    private static final String TWEET = "tweet";

    private static final String CLOSE_DIV = "</div>";

    private static final String BLOCKQUOTE = "blockquote";

    private static final String CITE = "cite";

    /**
     * The placeholders that become something else than raw HTML.
     */
    private static final Set<String> CONVERTED_TAGS = Set.of(BLOCKQUOTE, CITE, TWEET, FIGURE, FIGCAPTION);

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
     * in a replaced one is still visited.
     *
     * @param xdom the parsed body
     * @param source the feed, which says whether its HTML is trusted and which CSS classes quotes get
     * @param warnings receives a warning for each element dropped because the HTML is not trusted
     */
    public void replace(XDOM xdom, FeedSource source, List<String> warnings)
    {
        for (Block block : HtmlBodyConverter.allBlocks(xdom)) {
            String tag = block.getParameter(DATA_TAG);
            if (tag == null) {
                continue;
            }
            if (isYouTube(block)) {
                block.getParent().replaceChild(new MacroBlock("video", parameter(URL, block.getParameter(SRC)), true),
                    block);
            } else if (CONVERTED_TAGS.contains(tag)) {
                Block replacement = replacementOfTag(block, tag, source);
                if (replacement != null) {
                    block.getParent().replaceChild(replacement, block);
                }
            } else if (source.isTrustedHtml()) {
                Block replacement = rawHtml(block, tag);
                if (replacement != null) {
                    block.getParent().replaceChild(replacement, block);
                }
            } else {
                // Without an html macro the element has no equivalent in the XDOM, and the macro would run it.
                block.getParent().removeBlock(block);
                warnings.add(String.format("Dropped a <%s> element, as the feed's HTML is not trusted", tag));
            }
        }
    }

    private static boolean isYouTube(Block block)
    {
        String src = block.getParameter(SRC);
        return src != null && src.indexOf("youtube") > 0;
    }

    private Block replacementOfTag(Block block, String tag, FeedSource source)
    {
        switch (tag) {
            case BLOCKQUOTE:
                return quote(block, source);
            case CITE:
                return group(block, appendClass(block.getParameter(CLASS), source.getCiteClass()));
            case TWEET:
                String url = "https://twitter.com/user/status/" + block.getParameter("data-tweet-id");
                return new MacroBlock(TWEET, parameter(URL, url), url, false);
            default:
                // figure and figcaption are left for FigureImporter.
                return null;
        }
    }

    /**
     * AFP and FTVI embed tweets as {@code <blockquote class="twitter-tweet">}, whose last link is the tweet. A tweet
     * quote without any link is left as it is.
     */
    private Block quote(Block block, FeedSource source)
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
        return group(block, source.getQuoteClass());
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
