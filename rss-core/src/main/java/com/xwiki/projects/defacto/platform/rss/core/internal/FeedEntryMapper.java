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
import java.util.List;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.jdom2.Element;
import org.jdom2.Namespace;
import org.slf4j.Logger;
import org.xwiki.component.annotation.Component;
import org.xwiki.rendering.listener.reference.ResourceReference;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.rometools.rome.feed.synd.SyndContent;
import com.rometools.rome.feed.synd.SyndEnclosure;
import com.rometools.rome.feed.synd.SyndEntry;
import com.xwiki.projects.defacto.platform.rss.core.ClaimReview;
import com.xwiki.projects.defacto.platform.rss.core.FeedRecord;
import com.xwiki.projects.defacto.platform.rss.core.FeedSource;
import com.xwiki.projects.defacto.platform.rss.core.ImageStore;

/**
 * Converts a feed item into a {@link FeedRecord}.
 * <p>
 * Besides the standard RSS elements, it reads the extension elements of the partner feeds: {@code content:enclosed},
 * which AFP Factuel once used for the body, {@code schema:review}, the ClaimReview JSON-LD, and the Media RSS
 * {@code media:content} elements, alone or in a {@code media:group}, which describe the enclosure.
 *
 * @version $Id$
 */
@Component(roles = FeedEntryMapper.class)
@Singleton
public class FeedEntryMapper
{
    private static final String MEDIA_RSS = "http://search.yahoo.com/mrss/";

    private static final String DESCRIPTION = "description";

    private static final String AUDIO = "audio";

    @Inject
    private Logger logger;

    @Inject
    private FeedHttpClient httpClient;

    @Inject
    private RenderingHelper rendering;

    @Inject
    private HtmlBodyConverter converter;

    @Inject
    private ClaimReviewMapper claimReviewMapper;

    /**
     * @param entry the feed item
     * @param source the feed the item comes from
     * @param images stores the downloaded images
     * @return the record, whose warnings list what could not be read or converted
     */
    public FeedRecord map(SyndEntry entry, FeedSource source, ImageStore images)
    {
        FeedRecord record = new FeedRecord();
        record.setTitle(entry.getTitle() == null ? null : entry.getTitle().trim());
        List<SyndEnclosure> enclosures = entry.getEnclosures();
        String enclosureUrl = null;
        if (!enclosures.isEmpty() && enclosures.get(0).getUrl() != null) {
            enclosureUrl = enclosures.get(0).getUrl();
            readEnclosure(enclosureUrl, enclosures.get(0).getType(), record, source, images);
        }
        setFeedFields(entry, record);
        ForeignMarkup markup = readForeignMarkup(entry, enclosureUrl, record);
        String content = markup.enclosedContent != null ? markup.enclosedContent : firstContent(entry);
        SyndContent description = entry.getDescription();
        if (description != null && description.getValue() != null) {
            record.setLead(this.rendering.htmlFragmentToXdom(description.getValue()));
        }
        record.setBody(this.converter.convert(content, source,
            url -> download(url, source, images, "No image found at ", record.getWarnings()), record.getWarnings()));
        if (record.getBody() == null) {
            record.getWarnings().add("The body could not be converted");
        }
        record.setHtml(spaceBlocks(content));
        if (markup.review != null) {
            record.setClaimReview(readClaimReview(markup.review, record.getWarnings()));
        }
        return record;
    }

    private static void setFeedFields(SyndEntry entry, FeedRecord record)
    {
        record.setAuthor(entry.getAuthor());
        record.setLink(entry.getLink());
        record.setGuid(entry.getUri());
        record.setPublishedDate(entry.getPublishedDate());
        EntryCategories categories = new EntryCategories(entry.getCategories());
        record.setMediaTopics(categories.getMediaTopics());
        record.setLocations(categories.getLocations());
        record.setTags(categories.getTags());
    }

    /**
     * Downloads and stores an image enclosure, or keeps the URL of an audio enclosure. An image enclosure whose URL is
     * not absolute is not downloaded.
     */
    private void readEnclosure(String url, String type, FeedRecord record, FeedSource source, ImageStore images)
    {
        if (type != null && type.startsWith("image")) {
            record.setHeaderImageUrl(url);
            if (url.startsWith("http")) {
                record.setHeaderImageReference(download(url, source, images, "No file found at ",
                    record.getWarnings()));
            }
        } else if (type != null && type.startsWith(AUDIO)) {
            record.setHeaderAudioUrl(url);
        }
    }

    /**
     * Reads the item's extension elements: {@code content:enclosed}, {@code schema:review}, and the
     * {@code media:content} elements, alone or in a {@code media:group}.
     */
    private ForeignMarkup readForeignMarkup(SyndEntry entry, String enclosureUrl, FeedRecord record)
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
                readMediaContent(element, namespace, enclosureUrl, record);
            } else if (mediaRss && "group".equals(element.getName())) {
                for (Element child : element.getChildren()) {
                    readMediaContent(child, namespace, enclosureUrl, record);
                }
            }
        }
        return markup;
    }

    /**
     * The {@code media:content} describing the enclosure gives the header image caption and credit. Another one of
     * an audio type becomes the header audio.
     */
    private void readMediaContent(Element element, Namespace namespace, String enclosureUrl, FeedRecord record)
    {
        String url = element.getAttributeValue("url");
        if (url == null) {
            return;
        }
        String description = element.getChildText(DESCRIPTION, namespace);
        if (url.equals(enclosureUrl)) {
            if (description != null) {
                record.setHeaderImageCaption(this.rendering.htmlFragmentToXdom(description));
            }
            String credit = element.getChildText("credit", namespace);
            if (credit != null) {
                record.setHeaderImageCredit(credit);
            }
        } else {
            String type = element.getAttributeValue("type");
            if (type != null && type.startsWith(AUDIO)) {
                record.setHeaderAudioUrl(url);
                if (description != null) {
                    record.setHeaderAudioDescription(this.rendering.htmlFragmentToXdom(description));
                }
            }
        }
    }

    private ClaimReview readClaimReview(String json, List<String> warnings)
    {
        try {
            return this.claimReviewMapper.map(json);
        } catch (JsonProcessingException e) {
            warnings.add("The ClaimReview is not valid JSON, it is stored as it is: " + e.getOriginalMessage());
            return new ClaimReview(json.trim(), false);
        }
    }

    /**
     * Downloads a file, sending the feed's credentials only when it is on the feed's host, and stores it.
     *
     * @return what the store returned, or {@code null} when the download failed
     */
    private ResourceReference download(String url, FeedSource source, ImageStore images, String failureMessage,
        List<String> warnings)
    {
        FeedHttpClient.HttpBody body;
        try {
            body = this.httpClient.get(url, FeedHttpClient.ANY_ACCEPT, source.getCredentials());
        } catch (IOException e) {
            warnings.add(failureMessage + url);
            this.logger.warn("Failed to download [{}]: [{}]", url, e.getMessage());
            return null;
        }
        return images.store(url, body.getBytes(), body.getContentType());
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
