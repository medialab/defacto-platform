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

import org.xwiki.model.reference.DocumentReference;

import com.xwiki.projects.defacto.platform.rss.core.FeedCredentials;
import com.xwiki.projects.defacto.platform.rss.core.FeedSource;

/**
 * What the import of one media's feed needs to know about the media.
 *
 * @version $Id$
 */
public class MediaFeed
{
    /**
     * Factuel repeats its lead paragraph as the first paragraph of the body.
     */
    private static final String FACTUEL = "Factuel";

    /**
     * The CSS class of the quotes, which DE FACTO's skin styles.
     */
    private static final String QUOTE_CLASS = "defacto-fact-check-quote";

    /**
     * The CSS class of the quote sources, which DE FACTO's skin styles.
     */
    private static final String CITE_CLASS = "defacto-fact-check-quote-cite";

    private final DocumentReference reference;

    private final String serializedReference;

    private final String feedUrl;

    private final String siteUrl;

    private final FeedCredentials credentials;

    /**
     * @param reference the media page
     * @param serializedReference the media page reference as stored in {@code FactCheckClass.media}
     * @param feedUrl the feed URL
     * @param siteUrl the media's site, ending with {@code /}, or {@code null} when the media has none
     * @param credentials the feed's account, or {@code null}
     */
    public MediaFeed(DocumentReference reference, String serializedReference, String feedUrl, String siteUrl,
        FeedCredentials credentials)
    {
        this.reference = reference;
        this.serializedReference = serializedReference;
        this.feedUrl = feedUrl;
        this.siteUrl = siteUrl;
        this.credentials = credentials;
    }

    /**
     * @return the media page
     */
    public DocumentReference getReference()
    {
        return this.reference;
    }

    /**
     * @return the media page reference as stored in {@code FactCheckClass.media}, such as
     *     {@code Medias.Factuel.WebHome}
     */
    public String getSerializedReference()
    {
        return this.serializedReference;
    }

    /**
     * @return the feed URL
     */
    public String getFeedUrl()
    {
        return this.feedUrl;
    }

    /**
     * @return the media's site, ending with {@code /}, or {@code null}
     */
    public String getSiteUrl()
    {
        return this.siteUrl;
    }

    /**
     * @return the feed's account, or {@code null}
     */
    public FeedCredentials getCredentials()
    {
        return this.credentials;
    }

    /**
     * @return whether the media is AFP Factuel ({@code Medias.Factuel}), whose body repeats its lead paragraph
     */
    public boolean isFactuel()
    {
        return FACTUEL.equals(this.reference.getLastSpaceReference().getName());
    }

    /**
     * The partner media are known publishers, so their HTML is trusted: their embeds ({@code script},
     * {@code iframe}) are kept as raw HTML.
     *
     * @return the feed to read, with how DE FACTO converts its items
     */
    public FeedSource getSource()
    {
        return new FeedSource(this.feedUrl).setCredentials(this.credentials).setSiteUrl(this.siteUrl)
            .setRemoveFirstParagraph(isFactuel()).setTrustedHtml(true).setQuoteClasses(QUOTE_CLASS, CITE_CLASS);
    }
}
