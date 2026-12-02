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

import java.util.Map;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.xwiki.component.annotation.Component;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.ImageBlock;
import org.xwiki.rendering.block.MacroBlock;
import org.xwiki.rendering.block.XDOM;
import org.xwiki.rendering.block.match.ClassBlockMatcher;
import org.xwiki.rendering.listener.reference.ResourceReference;
import org.xwiki.rendering.listener.reference.ResourceType;

/**
 * Turns the {@code figure} placeholders of a parsed body (AFP Factuel wraps its images in
 * {@code <figure class="image">}) into {@code {{figure}}} macros holding the attached image and a
 * {@code {{figureCaption}}}.
 *
 * @version $Id$
 */
@Component(roles = FigureImporter.class)
@Singleton
public class FigureImporter
{
    @Inject
    private RenderingHelper rendering;

    /**
     * Replaces each figure whose image could be downloaded and attached; a figure whose image could not is left as
     * it is. The caption is the figure's {@code figcaption} rendered as it is, so its {@code data-tag} group and its
     * {@code itemprop} markup stay in the caption.
     *
     * @param xdom the parsed body, whose other placeholders are already replaced
     * @param images downloads and attaches an image
     */
    public void importFigures(XDOM xdom, ImageImporter images)
    {
        for (Block block : FactCheckContentConverter.allBlocks(xdom)) {
            if (PlaceholderReplacer.FIGURE.equals(block.getParameter(PlaceholderReplacer.DATA_TAG))) {
                ImageBlock imageBlock =
                    block.getFirstBlock(new ClassBlockMatcher(ImageBlock.class), Block.Axes.DESCENDANT);
                if (imageBlock != null && imageBlock.getReference() != null) {
                    String fileName = images.importImage(imageBlock.getReference().getReference());
                    if (fileName != null) {
                        block.getParent().replaceChild(figureMacro(block, fileName), block);
                    }
                }
            }
        }
    }

    private Block figureMacro(Block figure, String fileName)
    {
        String caption = "";
        for (Block child : figure.getChildren()) {
            if (PlaceholderReplacer.FIGCAPTION.equals(child.getParameter(PlaceholderReplacer.DATA_TAG))) {
                caption = this.rendering.render(child, RenderingHelper.XWIKI_21);
            }
        }
        String image = this.rendering.render(attachmentImage(fileName), RenderingHelper.XWIKI_21);
        String captionMacro = this.rendering.render(new MacroBlock("figureCaption", Map.of(), caption, false),
            RenderingHelper.XWIKI_21);
        return new MacroBlock("figure", Map.of(), image + "\n\n" + captionMacro, false);
    }

    /**
     * @param fileName the name of an attachment of the page
     * @return an image block showing that attachment
     */
    static ImageBlock attachmentImage(String fileName)
    {
        return new ImageBlock(new ResourceReference(fileName, ResourceType.ATTACHMENT), false);
    }
}
