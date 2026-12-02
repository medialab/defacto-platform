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

/**
 * A feed to read, and how to convert its items. The setters return the source, so that they can be chained.
 *
 * @version $Id$
 * @since 0.1
 */
public class FeedSource
{
    /**
     * The default CSS class of the group a {@code blockquote} becomes.
     */
    public static final String DEFAULT_QUOTE_CLASS = "fact-check-quote";

    /**
     * The default CSS class added to the group a {@code cite} becomes.
     */
    public static final String DEFAULT_CITE_CLASS = "fact-check-quote-cite";

    private static final String SLASH = "/";

    private final String feedUrl;

    private FeedCredentials credentials;

    private String siteUrl;

    private boolean removeFirstParagraph;

    private boolean trustedHtml;

    private String quoteClass = DEFAULT_QUOTE_CLASS;

    private String citeClass = DEFAULT_CITE_CLASS;

    /**
     * @param feedUrl the feed URL, absolute, {@code http} or {@code https}
     */
    public FeedSource(String feedUrl)
    {
        this.feedUrl = feedUrl;
    }

    /**
     * @return the feed URL
     */
    public String getFeedUrl()
    {
        return this.feedUrl;
    }

    /**
     * @return the feed's account, or {@code null} when the feed is public
     */
    public FeedCredentials getCredentials()
    {
        return this.credentials;
    }

    /**
     * @param credentials the feed's account, sent to the feed's host only; {@code null} when the feed is public
     * @return this source
     */
    public FeedSource setCredentials(FeedCredentials credentials)
    {
        this.credentials = credentials;
        return this;
    }

    /**
     * @return the media's site, ending with {@code /}, or {@code null}
     */
    public String getSiteUrl()
    {
        return this.siteUrl;
    }

    /**
     * @param siteUrl the media's site, against which the links of the content that start with {@code /} are made
     *     absolute; {@code null} to leave them as they are. A missing final {@code /} is added.
     * @return this source
     */
    public FeedSource setSiteUrl(String siteUrl)
    {
        this.siteUrl = siteUrl == null || siteUrl.endsWith(SLASH) ? siteUrl : siteUrl + SLASH;
        return this;
    }

    /**
     * @return whether the first paragraph of the body is dropped
     */
    public boolean isRemoveFirstParagraph()
    {
        return this.removeFirstParagraph;
    }

    /**
     * @param removeFirstParagraph whether to drop the first paragraph of the body, for a feed that repeats the lead
     *     there (AFP Factuel does)
     * @return this source
     */
    public FeedSource setRemoveFirstParagraph(boolean removeFirstParagraph)
    {
        this.removeFirstParagraph = removeFirstParagraph;
        return this;
    }

    /**
     * @return whether the feed's HTML is trusted
     */
    public boolean isTrustedHtml()
    {
        return this.trustedHtml;
    }

    /**
     * Whether the feed's HTML is trusted. The {@code script} elements, and the {@code iframe} elements that are not
     * YouTube videos or tweets, have no equivalent in the XDOM. When the HTML is trusted they are kept verbatim in an
     * {@code html} macro with {@code clean="false"}, which runs them wherever the content is displayed; otherwise they
     * are dropped, with a warning. Leave it {@code false} unless every feed read with this source is controlled by a
     * known publisher.
     *
     * @param trustedHtml whether the feed's HTML is trusted, {@code false} by default
     * @return this source
     */
    public FeedSource setTrustedHtml(boolean trustedHtml)
    {
        this.trustedHtml = trustedHtml;
        return this;
    }

    /**
     * @return the CSS class of the group a {@code blockquote} becomes
     */
    public String getQuoteClass()
    {
        return this.quoteClass;
    }

    /**
     * @return the CSS class added to the group a {@code cite} becomes
     */
    public String getCiteClass()
    {
        return this.citeClass;
    }

    /**
     * @param quoteClass the CSS class of the group a {@code blockquote} becomes, {@link #DEFAULT_QUOTE_CLASS} by
     *     default
     * @param citeClass the CSS class added to the group a {@code cite} becomes, {@link #DEFAULT_CITE_CLASS} by
     *     default
     * @return this source
     */
    public FeedSource setQuoteClasses(String quoteClass, String citeClass)
    {
        this.quoteClass = quoteClass;
        this.citeClass = citeClass;
        return this;
    }
}
