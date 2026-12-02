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
import java.io.IOException;
import java.util.List;
import java.util.Map;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.jdom2.Element;
import org.jdom2.Namespace;
import org.slf4j.Logger;
import org.xwiki.component.annotation.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.rometools.rome.feed.synd.SyndContent;
import com.rometools.rome.feed.synd.SyndEnclosure;
import com.rometools.rome.feed.synd.SyndEntry;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.api.Document;
import com.xpn.xwiki.api.Object;

/**
 * Fills a new fact-check page from a feed item: a {@code FactCheckClass} object, the header image, the content, the
 * images of the content as attachments, and a {@code ClaimReviewClass} object.
 * <p>
 * The page is changed through the {@link Document} API, as the Groovy importer did, so that saving it keeps the same
 * rules: edit right of the current user, the current user as metadata author and the calling script's author as
 * content author.
 *
 * @version $Id$
 */
@Component(roles = FactCheckEntryImporter.class)
@Singleton
public class FactCheckEntryImporter
{
    private static final String FACT_CHECK_CLASS = "XWiki.DeFacto.FactCheck.FactCheckClass";

    private static final String CLAIM_REVIEW_CLASS = "XWiki.DeFacto.Review.ClaimReviewClass";

    private static final String MEDIA_RSS = "http://search.yahoo.com/mrss/";

    private static final String DESCRIPTION = "description";

    private static final String AUDIO = "audio";

    private static final String HEADER_AUDIO = "headerAudio";

    private static final int MAX_ATTACHMENT_NAME_LENGTH = 200;

    @Inject
    private Logger logger;

    @Inject
    private FeedHttpClient httpClient;

    @Inject
    private RenderingHelper rendering;

    @Inject
    private FactCheckContentConverter converter;

    @Inject
    private ClaimReviewMapper claimReviewMapper;

    /**
     * @param entry the feed item
     * @param page the new, unsaved fact-check page
     * @param media the media whose feed the item comes from
     * @param warnings receives what could not be imported
     * @throws XWikiException when an object cannot be added to the page
     */
    public void fill(SyndEntry entry, Document page, MediaFeed media, List<String> warnings) throws XWikiException
    {
        page.setTitle(entry.getTitle().trim());
        Object factCheck = page.newObject(FACT_CHECK_CLASS);

        String enclosureUrl = null;
        List<SyndEnclosure> enclosures = entry.getEnclosures();
        if (!enclosures.isEmpty() && enclosures.get(0).getUrl() != null) {
            enclosureUrl = enclosures.get(0).getUrl();
            importEnclosure(enclosureUrl, enclosures.get(0).getType(), page, factCheck, media, warnings);
        }
        setFeedFields(entry, factCheck, media);

        ForeignMarkup markup = readForeignMarkup(entry, enclosureUrl, factCheck);
        String content = markup.enclosedContent != null ? markup.enclosedContent : firstContent(entry);

        SyndContent description = entry.getDescription();
        if (description != null && description.getValue() != null) {
            factCheck.set("chapeau", this.rendering.htmlFragmentToWiki(description.getValue()));
        }
        String body = this.converter.convert(content, media.isFactuel(), media.getSiteUrl(),
            url -> attach(page, url, media, "No image found at ", warnings));
        if (body != null) {
            page.setContent(body);
        } else {
            warnings.add("The body could not be converted to wiki syntax");
        }
        factCheck.set("contentHtml", spaceBlocks(content));
        factCheck.set("published", 0);

        Object claimReview = page.newObject(CLAIM_REVIEW_CLASS);
        if (markup.review != null) {
            setClaimReview(markup.review, claimReview, warnings);
        }
        page.setHidden(true);
    }

    private void setFeedFields(SyndEntry entry, Object factCheck, MediaFeed media) throws XWikiException
    {
        if (entry.getAuthor() != null) {
            factCheck.set("authors", entry.getAuthor());
        }
        if (entry.getLink() != null) {
            factCheck.set("link", entry.getLink());
        }
        if (entry.getUri() != null) {
            factCheck.set("guid", entry.getUri());
        }
        if (entry.getPublishedDate() != null) {
            // Named pdate because a field named publishedDate had a storage issue.
            factCheck.set("pdate", entry.getPublishedDate());
        }
        EntryCategories categories = new EntryCategories(entry.getCategories());
        factCheck.set("mediaTopics", categories.getMediaTopics());
        factCheck.set("locations", categories.getLocations());
        factCheck.set("categories", categories.getTags());
        factCheck.set("media", media.getSerializedReference());
    }

    /**
     * Attaches an image enclosure and stores its file name in {@code headerImage}, or stores an audio enclosure's
     * URL in {@code headerAudio}. When the image cannot be downloaded, {@code headerImage} holds its URL.
     */
    private void importEnclosure(String url, String type, Document page, Object factCheck, MediaFeed media,
        List<String> warnings) throws XWikiException
    {
        if (type != null && type.startsWith("image")) {
            String fileName = url;
            if (url.startsWith("http")) {
                String attached = attach(page, url, media, "No file found at ", warnings);
                if (attached != null) {
                    fileName = attached;
                }
            }
            factCheck.set("headerImage", fileName);
        } else if (type != null && type.startsWith(AUDIO)) {
            factCheck.set(HEADER_AUDIO, url);
        }
    }

    /**
     * Reads the item's extension elements: {@code content:enclosed}, which AFP Factuel once used for the body,
     * {@code schema:review}, and the {@code media:content} elements, alone or in a {@code media:group}.
     */
    private ForeignMarkup readForeignMarkup(SyndEntry entry, String enclosureUrl, Object factCheck)
        throws XWikiException
    {
        ForeignMarkup markup = new ForeignMarkup();
        for (Element element : entry.getForeignMarkup()) {
            Namespace namespace = element.getNamespace();
            boolean mediaRss = MEDIA_RSS.equals(namespace.getURI());
            if ("enclosed".equals(element.getName())) {
                markup.enclosedContent = element.getText();
            } else if ("review".equals(element.getName())) {
                markup.review = element.getText();
            } else if (mediaRss && "content".equals(element.getName())) {
                readMediaContent(element, namespace, enclosureUrl, factCheck);
            } else if (mediaRss && "group".equals(element.getName())) {
                for (Element child : element.getChildren()) {
                    readMediaContent(child, namespace, enclosureUrl, factCheck);
                }
            }
        }
        return markup;
    }

    /**
     * The {@code media:content} describing the enclosure gives the header image caption and credit. Another one of
     * an audio type becomes the header audio.
     */
    private void readMediaContent(Element element, Namespace namespace, String enclosureUrl, Object factCheck)
        throws XWikiException
    {
        String url = element.getAttributeValue("url");
        if (url == null) {
            return;
        }
        String description = element.getChildText(DESCRIPTION, namespace);
        if (url.equals(enclosureUrl)) {
            if (description != null) {
                factCheck.set("headerImageCaption", this.rendering.htmlFragmentToWiki(description));
            }
            String credit = element.getChildText("credit", namespace);
            if (credit != null) {
                factCheck.set("headerImageCredits", credit);
            }
        } else {
            String type = element.getAttributeValue("type");
            if (type != null && type.startsWith(AUDIO)) {
                factCheck.set(HEADER_AUDIO, url);
                if (description != null) {
                    factCheck.set("headerAudioDescription", this.rendering.htmlFragmentToWiki(description));
                }
            }
        }
    }

    private void setClaimReview(String json, Object claimReview, List<String> warnings) throws XWikiException
    {
        try {
            for (Map.Entry<String, java.lang.Object> field : this.claimReviewMapper.map(json).entrySet()) {
                claimReview.set(field.getKey(), field.getValue());
            }
        } catch (JsonProcessingException e) {
            warnings.add("The ClaimReview is not valid JSON, it is stored as it is: " + e.getOriginalMessage());
            claimReview.set(ClaimReviewMapper.JSON, json.trim());
        }
    }

    /**
     * Downloads a file and attaches it to the page.
     *
     * @return the attachment name, or {@code null} when the download failed
     */
    private String attach(Document page, String url, MediaFeed media, String failureMessage, List<String> warnings)
    {
        byte[] bytes;
        try {
            bytes = this.httpClient.get(url, FeedHttpClient.ANY_ACCEPT, media.getCredentials()).getBytes();
        } catch (IOException e) {
            warnings.add(failureMessage + url);
            this.logger.warn("Failed to download [{}]: [{}]", url, e.getMessage());
            return null;
        }
        String fileName = url.substring(url.lastIndexOf('/') + 1);
        // 20 Minutes image URLs make very long file names.
        if (fileName.length() > MAX_ATTACHMENT_NAME_LENGTH) {
            fileName = fileName.substring(0, MAX_ATTACHMENT_NAME_LENGTH);
        }
        page.addAttachment(fileName, new ByteArrayInputStream(bytes));
        return fileName;
    }

    private static String firstContent(SyndEntry entry)
    {
        List<SyndContent> contents = entry.getContents();
        if (contents != null && !contents.isEmpty() && contents.get(0).getValue() != null) {
            return contents.get(0).getValue();
        }
        return "";
    }

    /**
     * Puts the headings, divisions and paragraphs of the original HTML on lines of their own, for reading.
     */
    private static String spaceBlocks(String html)
    {
        String result = html;
        for (String tag : List.of("h2", "h3", "div", "p")) {
            result = result.replace('<' + tag, "\n\n<" + tag).replace("</" + tag + '>', "\n</" + tag + '>');
        }
        return result.trim();
    }

    private static final class ForeignMarkup
    {
        private String enclosedContent;

        private String review;
    }
}
