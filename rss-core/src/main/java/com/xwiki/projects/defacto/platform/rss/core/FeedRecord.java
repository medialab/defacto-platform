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

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.xwiki.rendering.block.XDOM;
import org.xwiki.rendering.listener.reference.ResourceReference;

/**
 * A fact-check read from a feed item. The HTML parts are given as XDOMs, which a caller renders to the syntax it
 * stores: the body holds XWiki macros ({@code figure}, {@code figureCaption}, {@code tweet}, {@code video}, and
 * {@code html} when the feed's HTML is trusted) that a renderer to another syntax than XWiki 2.1 has to handle.
 *
 * @version $Id$
 * @since 0.1
 */
public class FeedRecord
{
    private final List<String> warnings = new ArrayList<>();

    private String title;

    private String author;

    private String link;

    private String guid;

    private Date publishedDate;

    private List<String> mediaTopics = List.of();

    private List<String> locations = List.of();

    private List<String> tags = List.of();

    private XDOM lead;

    private XDOM body;

    private String html;

    private String headerImageUrl;

    private ResourceReference headerImageReference;

    private XDOM headerImageCaption;

    private String headerImageCredit;

    private String headerAudioUrl;

    private XDOM headerAudioDescription;

    private ClaimReview claimReview;

    /**
     * @return what could not be read or converted, in a sentence each; the list can be added to
     */
    public List<String> getWarnings()
    {
        return this.warnings;
    }

    /**
     * @return the item's title, trimmed
     */
    public String getTitle()
    {
        return this.title;
    }

    /**
     * @param title the item's title
     */
    public void setTitle(String title)
    {
        this.title = title;
    }

    /**
     * @return the item's author, or {@code null}
     */
    public String getAuthor()
    {
        return this.author;
    }

    /**
     * @param author the item's author
     */
    public void setAuthor(String author)
    {
        this.author = author;
    }

    /**
     * @return the item's link, or {@code null}
     */
    public String getLink()
    {
        return this.link;
    }

    /**
     * @param link the item's link
     */
    public void setLink(String link)
    {
        this.link = link;
    }

    /**
     * @return the item's {@code guid}, or {@code null}
     */
    public String getGuid()
    {
        return this.guid;
    }

    /**
     * @param guid the item's {@code guid}
     */
    public void setGuid(String guid)
    {
        this.guid = guid;
    }

    /**
     * @return the item's publication date, or {@code null}
     */
    public Date getPublishedDate()
    {
        return this.publishedDate;
    }

    /**
     * @param publishedDate the item's publication date
     */
    public void setPublishedDate(Date publishedDate)
    {
        this.publishedDate = publishedDate;
    }

    /**
     * @return the categories prefixed with {@code Media topic/}, without the prefix
     */
    public List<String> getMediaTopics()
    {
        return this.mediaTopics;
    }

    /**
     * @param mediaTopics the media topics
     */
    public void setMediaTopics(List<String> mediaTopics)
    {
        this.mediaTopics = mediaTopics;
    }

    /**
     * @return the categories prefixed with {@code Location/}, without the prefix
     */
    public List<String> getLocations()
    {
        return this.locations;
    }

    /**
     * @param locations the locations
     */
    public void setLocations(List<String> locations)
    {
        this.locations = locations;
    }

    /**
     * @return the categories prefixed with {@code Tags/}, without the prefix, and the categories without any of the
     *     three prefixes
     */
    public List<String> getTags()
    {
        return this.tags;
    }

    /**
     * @param tags the tags
     */
    public void setTags(List<String> tags)
    {
        this.tags = tags;
    }

    /**
     * @return the item's {@code description}, wrapped in a group, or {@code null} when it has none
     */
    public XDOM getLead()
    {
        return this.lead;
    }

    /**
     * @param lead the item's {@code description}
     */
    public void setLead(XDOM lead)
    {
        this.lead = lead;
    }

    /**
     * @return the item's body, or {@code null} when its HTML could not be parsed
     */
    public XDOM getBody()
    {
        return this.body;
    }

    /**
     * @param body the item's body
     */
    public void setBody(XDOM body)
    {
        this.body = body;
    }

    /**
     * @return the item's body as the feed gave it, with its headings, divisions and paragraphs on lines of their own
     */
    public String getHtml()
    {
        return this.html;
    }

    /**
     * @param html the item's original body
     */
    public void setHtml(String html)
    {
        this.html = html;
    }

    /**
     * @return the URL of the image enclosure, or {@code null}
     */
    public String getHeaderImageUrl()
    {
        return this.headerImageUrl;
    }

    /**
     * @param headerImageUrl the URL of the image enclosure
     */
    public void setHeaderImageUrl(String headerImageUrl)
    {
        this.headerImageUrl = headerImageUrl;
    }

    /**
     * @return what the image store returned for the image enclosure, or {@code null} when it could not be downloaded
     *     or stored
     */
    public ResourceReference getHeaderImageReference()
    {
        return this.headerImageReference;
    }

    /**
     * @param headerImageReference what the image store returned for the image enclosure
     */
    public void setHeaderImageReference(ResourceReference headerImageReference)
    {
        this.headerImageReference = headerImageReference;
    }

    /**
     * @return the {@code media:description} of the {@code media:content} describing the image enclosure, wrapped in a
     *     group, or {@code null}
     */
    public XDOM getHeaderImageCaption()
    {
        return this.headerImageCaption;
    }

    /**
     * @param headerImageCaption the header image caption
     */
    public void setHeaderImageCaption(XDOM headerImageCaption)
    {
        this.headerImageCaption = headerImageCaption;
    }

    /**
     * @return the {@code media:credit} of the {@code media:content} describing the image enclosure, or {@code null}
     */
    public String getHeaderImageCredit()
    {
        return this.headerImageCredit;
    }

    /**
     * @param headerImageCredit the header image credit
     */
    public void setHeaderImageCredit(String headerImageCredit)
    {
        this.headerImageCredit = headerImageCredit;
    }

    /**
     * @return the URL of the audio enclosure, or of a {@code media:content} of an audio type, which wins; or
     *     {@code null}
     */
    public String getHeaderAudioUrl()
    {
        return this.headerAudioUrl;
    }

    /**
     * @param headerAudioUrl the header audio URL
     */
    public void setHeaderAudioUrl(String headerAudioUrl)
    {
        this.headerAudioUrl = headerAudioUrl;
    }

    /**
     * @return the {@code media:description} of the audio {@code media:content}, wrapped in a group, or {@code null}
     */
    public XDOM getHeaderAudioDescription()
    {
        return this.headerAudioDescription;
    }

    /**
     * @param headerAudioDescription the header audio description
     */
    public void setHeaderAudioDescription(XDOM headerAudioDescription)
    {
        this.headerAudioDescription = headerAudioDescription;
    }

    /**
     * @return the item's {@code ClaimReview}, or {@code null} when it has no {@code schema:review} element
     */
    public ClaimReview getClaimReview()
    {
        return this.claimReview;
    }

    /**
     * @param claimReview the item's {@code ClaimReview}
     */
    public void setClaimReview(ClaimReview claimReview)
    {
        this.claimReview = claimReview;
    }
}
