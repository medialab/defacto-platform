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

import java.io.ByteArrayInputStream;
import java.util.List;

import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Singleton;

import org.slf4j.Logger;
import org.xwiki.component.annotation.Component;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.listener.reference.ResourceReference;
import org.xwiki.rendering.listener.reference.ResourceType;
import org.xwiki.rendering.renderer.BlockRenderer;
import org.xwiki.rendering.renderer.printer.DefaultWikiPrinter;
import org.xwiki.rendering.renderer.printer.WikiPrinter;

import com.rometools.rome.feed.synd.SyndEntry;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.api.Document;
import com.xpn.xwiki.api.Object;
import com.xwiki.projects.defacto.platform.rss.core.ClaimReview;
import com.xwiki.projects.defacto.platform.rss.core.FactCheckFeedReader;
import com.xwiki.projects.defacto.platform.rss.core.FeedRecord;

/**
 * Fills a new fact-check page from a feed item: a {@code FactCheckClass} object, the header image, the content, the
 * images of the content as attachments, and a {@code ClaimReviewClass} object. The item is read by
 * {@link FactCheckFeedReader}, and its XDOMs are rendered as XWiki 2.1.
 * <p>
 * The page is changed through the {@link Document} API, so that saving it applies the usual rules: edit right of the
 * current user, the current user as metadata author and the calling script's author as content author.
 *
 * @version $Id$
 */
@Component(roles = FactCheckEntryImporter.class)
@Singleton
public class FactCheckEntryImporter
{
    private static final String FACT_CHECK_CLASS = "XWiki.DeFacto.FactCheck.FactCheckClass";

    private static final String CLAIM_REVIEW_CLASS = "XWiki.DeFacto.Review.ClaimReviewClass";

    private static final String NEW_LINE = "\n";

    private static final int MAX_ATTACHMENT_NAME_LENGTH = 200;

    @Inject
    private Logger logger;

    @Inject
    private FactCheckFeedReader feedReader;

    @Inject
    @Named("xwiki/2.1")
    private BlockRenderer renderer;

    /**
     * @param entry the feed item
     * @param page the new, unsaved fact-check page
     * @param media the media whose feed the item comes from
     * @param warnings receives what could not be imported
     * @throws XWikiException when an object cannot be added to the page
     */
    public void fill(SyndEntry entry, Document page, MediaFeed media, List<String> warnings) throws XWikiException
    {
        FeedRecord record =
            this.feedReader.readRecord(entry, media.getSource(), (url, content, type) -> attach(page, url, content));
        warnings.addAll(record.getWarnings());
        page.setTitle(record.getTitle());
        Object factCheck = page.newObject(FACT_CHECK_CLASS);
        setHeader(record, factCheck);
        setIfPresent(factCheck, "authors", record.getAuthor());
        setIfPresent(factCheck, "link", record.getLink());
        setIfPresent(factCheck, "guid", record.getGuid());
        // Named pdate because a field named publishedDate had a storage issue.
        setIfPresent(factCheck, "pdate", record.getPublishedDate());
        factCheck.set("mediaTopics", String.join(NEW_LINE, record.getMediaTopics()).trim());
        factCheck.set("locations", String.join(NEW_LINE, record.getLocations()).trim());
        factCheck.set("categories", String.join(NEW_LINE, record.getTags()).trim());
        factCheck.set("media", media.getSerializedReference());
        setIfPresent(factCheck, "chapeau", render(record.getLead()));
        if (record.getBody() != null) {
            String body = render(record.getBody());
            if (body != null) {
                page.setContent(body);
            } else {
                warnings.add("The body could not be converted to wiki syntax");
            }
        }
        factCheck.set("contentHtml", record.getHtml());
        factCheck.set("published", 0);
        Object claimReview = page.newObject(CLAIM_REVIEW_CLASS);
        if (record.getClaimReview() != null) {
            setClaimReview(record.getClaimReview(), claimReview);
        }
        page.setHidden(true);
    }

    /**
     * The header image holds the attachment name, or the image URL when it could not be attached.
     */
    private void setHeader(FeedRecord record, Object factCheck) throws XWikiException
    {
        if (record.getHeaderImageUrl() != null) {
            ResourceReference attached = record.getHeaderImageReference();
            factCheck.set("headerImage", attached != null ? attached.getReference() : record.getHeaderImageUrl());
        }
        setIfPresent(factCheck, "headerImageCaption", render(record.getHeaderImageCaption()));
        setIfPresent(factCheck, "headerImageCredits", record.getHeaderImageCredit());
        setIfPresent(factCheck, "headerAudio", record.getHeaderAudioUrl());
        setIfPresent(factCheck, "headerAudioDescription", render(record.getHeaderAudioDescription()));
    }

    /**
     * Missing values are set too, as {@code null}, so that the object has every field, except the author type and
     * the date, which are only set when present.
     */
    private static void setClaimReview(ClaimReview review, Object claimReview) throws XWikiException
    {
        if (review.hasFields()) {
            claimReview.set("claimReviewed", review.getClaimReviewed());
            claimReview.set("itemReviewedAuthorName", review.getItemReviewedAuthorName());
            setIfPresent(claimReview, "itemReviewedAuthorType", review.getItemReviewedAuthorType());
            claimReview.set("itemReviewedAuthorUrl", review.getItemReviewedAuthorUrl());
            claimReview.set("itemReviewedAppearanceUrl", review.getItemReviewedAppearanceUrl());
            setIfPresent(claimReview, "itemReviewedDatePublished", review.getItemReviewedDatePublished());
            claimReview.set("reviewRatingValue", review.getReviewRatingValue());
            claimReview.set("reviewRatingAlternateName", review.getReviewRatingAlternateName());
        }
        claimReview.set("json", review.getJson());
    }

    private static void setIfPresent(Object object, String field, java.lang.Object value) throws XWikiException
    {
        if (value != null) {
            object.set(field, value);
        }
    }

    /**
     * Attaches a downloaded image to the page, under the last segment of its URL.
     */
    private static ResourceReference attach(Document page, String url, byte[] content)
    {
        String fileName = url.substring(url.lastIndexOf('/') + 1);
        // 20 Minutes image URLs make very long file names.
        if (fileName.length() > MAX_ATTACHMENT_NAME_LENGTH) {
            fileName = fileName.substring(0, MAX_ATTACHMENT_NAME_LENGTH);
        }
        page.addAttachment(fileName, new ByteArrayInputStream(content));
        return new ResourceReference(fileName, ResourceType.ATTACHMENT);
    }

    /**
     * @return the block as XWiki 2.1, or {@code null} when it is {@code null} or cannot be rendered, so that one
     *     field that cannot be converted leaves a warning rather than failing the whole import
     */
    private String render(Block block)
    {
        if (block == null) {
            return null;
        }
        try {
            WikiPrinter printer = new DefaultWikiPrinter();
            this.renderer.render(block, printer);
            return printer.toString();
        } catch (Exception e) {
            this.logger.warn("Failed to render a block to XWiki 2.1: [{}]", e.getMessage());
            this.logger.debug("Render failure:", e);
            return null;
        }
    }
}
