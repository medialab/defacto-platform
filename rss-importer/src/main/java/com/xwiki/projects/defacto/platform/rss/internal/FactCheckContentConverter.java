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

import java.util.List;
import java.util.regex.Pattern;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.xwiki.component.annotation.Component;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.ImageBlock;
import org.xwiki.rendering.block.ParagraphBlock;
import org.xwiki.rendering.block.XDOM;
import org.xwiki.rendering.block.match.AnyBlockMatcher;
import org.xwiki.rendering.block.match.ClassBlockMatcher;

/**
 * Converts the HTML body of a feed item to the XWiki 2.1 content of a fact-check page.
 * <p>
 * The conversion has three stages:
 * <ol>
 * <li>The tags that the {@code html/4.01} parser drops or flattens ({@code script}, {@code iframe}, {@code figure},
 * {@code figcaption}, {@code blockquote}, {@code cite}) are rewritten as {@code <div data-tag="...">} placeholders,
 * after removing the Twitter widget script and the FTVI Twitter tracker iframes.</li>
 * <li>The HTML is parsed and each placeholder is replaced by a macro or a group, see {@link PlaceholderReplacer}.</li>
 * <li>The images are downloaded and attached: inside {@code {{figure}}} macros when the body has figures, in place
 * otherwise. The XDOM is rendered, and the relative links ({@code >>path:/}) are made absolute against the media's
 * site.</li>
 * </ol>
 *
 * @version $Id$
 */
@Component(roles = FactCheckContentConverter.class)
@Singleton
public class FactCheckContentConverter
{
    private static final String DATA_TAG_DIV = "<div data-tag=\"";

    private static final String CLOSE_DIV = "</div>";

    private static final String FIGURE_MARKER = "data-tag=\"figure\"";

    private static final String RELATIVE_LINK = ">>path:/";

    /**
     * The rewrites of the first stage, applied in this order.
     */
    private static final List<Rewrite> PROTECTIONS = List.of(
        // Do not keep the Twitter widget script: the tweet macro loads it only once cookies are accepted. AFP now
        // serves it from platform.x.com, sometimes with a protocol-relative URL.
        new Rewrite("<script[^>]*src=\"(https:)?//platform\\.(twitter|x)\\.com/widgets\\.js\"[^>]*></script>", ""),
        new Rewrite("<script", DATA_TAG_DIV + "script\""),
        new Rewrite("</script>", CLOSE_DIV),
        // FTVI used to embed tweets as iframes, with tracker iframes around them. It now uses
        // <blockquote class="twitter-tweet">, so these four rewrites may no longer be needed.
        new Rewrite("<iframe[^>]*title=\"Twitter settings iframe\"[^>]*></iframe>", ""),
        new Rewrite("<iframe[^>]*title=\"Twitter analytics iframe\"[^>]*></iframe>", ""),
        // Only the tweet ID matters, not the user, in the tweet URL.
        new Rewrite("<iframe[^>]*data-tweet-id=\"([^\"]*)\"[^>]*></iframe>",
            DATA_TAG_DIV + "tweet\" data-tweet-id=\"$1\">$1</div>"),
        new Rewrite("<iframe", DATA_TAG_DIV + "iframe\""),
        new Rewrite("</iframe>", CLOSE_DIV),
        // Keeps the attributes of the figure elements.
        new Rewrite("<figure", DATA_TAG_DIV + "figure\""),
        new Rewrite("</figure>", CLOSE_DIV),
        new Rewrite("<figcaption", DATA_TAG_DIV + "figcaption\""),
        new Rewrite("</figcaption>", CLOSE_DIV),
        // The quote macro does not accept wiki syntax, so quotes become groups.
        new Rewrite("<blockquote", DATA_TAG_DIV + "blockquote\""),
        new Rewrite("</blockquote>", CLOSE_DIV),
        new Rewrite("<cite", DATA_TAG_DIV + "cite\""),
        new Rewrite("</cite>", CLOSE_DIV));

    @Inject
    private RenderingHelper rendering;

    @Inject
    private PlaceholderReplacer placeholders;

    @Inject
    private FigureImporter figures;

    /**
     * @param html the item's HTML body
     * @param removeFirstParagraph whether to drop the first paragraph, which Factuel repeats from the lead
     * @param siteUrl the media's site, ending with {@code /}, against which relative links are made absolute;
     *     {@code null} to leave them relative
     * @param images downloads and attaches an image
     * @return the page content in XWiki 2.1 syntax, or {@code null} when the HTML could not be parsed
     */
    public String convert(String html, boolean removeFirstParagraph, String siteUrl, ImageImporter images)
    {
        String protectedHtml = protect(html);
        XDOM xdom = this.rendering.parseHtml(protectedHtml);
        if (xdom == null) {
            return null;
        }
        this.placeholders.replace(xdom);
        if (removeFirstParagraph) {
            Block firstParagraph =
                xdom.getFirstBlock(new ClassBlockMatcher(ParagraphBlock.class), Block.Axes.DESCENDANT);
            if (firstParagraph != null) {
                firstParagraph.getParent().removeBlock(firstParagraph);
            }
        }
        if (protectedHtml.contains(FIGURE_MARKER)) {
            this.figures.importFigures(xdom, images);
        } else {
            importImages(xdom, images);
        }
        String body = this.rendering.render(xdom, RenderingHelper.XWIKI_21);
        if (body != null && siteUrl != null) {
            body = body.replace(RELATIVE_LINK, ">>url:" + siteUrl);
        }
        return body;
    }

    /**
     * Rewrites the tags the HTML parser would lose as placeholders.
     *
     * @param html the HTML body
     * @return the rewritten HTML
     */
    static String protect(String html)
    {
        String result = html;
        for (Rewrite rewrite : PROTECTIONS) {
            result = rewrite.pattern.matcher(result).replaceAll(rewrite.replacement);
        }
        return result;
    }

    /**
     * Downloads and attaches every image of a body without figures, and points the image at the attachment. An image
     * that cannot be downloaded keeps its original reference.
     */
    private void importImages(XDOM xdom, ImageImporter images)
    {
        List<ImageBlock> imageBlocks = xdom.getBlocks(new ClassBlockMatcher(ImageBlock.class), Block.Axes.DESCENDANT);
        for (ImageBlock imageBlock : imageBlocks) {
            if (imageBlock.getReference() != null) {
                String fileName = images.importImage(imageBlock.getReference().getReference());
                if (fileName != null) {
                    imageBlock.getParent().replaceChild(FigureImporter.attachmentImage(fileName), imageBlock);
                }
            }
        }
    }

    /**
     * Lists every block of the XDOM, before any replacement.
     *
     * @param xdom the XDOM
     * @return its descendant blocks, in document order
     */
    static List<Block> allBlocks(XDOM xdom)
    {
        return xdom.getBlocks(new AnyBlockMatcher(), Block.Axes.DESCENDANT);
    }

    private static final class Rewrite
    {
        private final Pattern pattern;

        private final String replacement;

        Rewrite(String regex, String replacement)
        {
            this.pattern = Pattern.compile(regex);
            this.replacement = replacement;
        }
    }
}
