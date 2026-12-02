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

import java.util.Date;

/**
 * The schema.org {@code ClaimReview} of a feed item, from its {@code schema:review} element, flattened. Each property
 * is named after its path in the JSON. When the JSON is an array, the properties are those of its first element.
 *
 * @version $Id$
 * @since 0.1
 */
public class ClaimReview
{
    private final String json;

    private final boolean fields;

    private String claimReviewed;

    private String itemReviewedAuthorName;

    private String itemReviewedAuthorType;

    private String itemReviewedAuthorUrl;

    private String itemReviewedAppearanceUrl;

    private Date itemReviewedDatePublished;

    private String reviewRatingValue;

    private String reviewRatingAlternateName;

    /**
     * @param json the JSON, normalized, or the element's text as it was when it is not JSON
     * @param fields whether the JSON held a {@code ClaimReview} object, from which the other properties are read
     */
    public ClaimReview(String json, boolean fields)
    {
        this.json = json;
        this.fields = fields;
    }

    /**
     * @return the whole JSON, normalized: indented by four spaces, with French {@code "@type": "Personne"} rewritten
     *     as {@code "Person"} and decimal numbers kept as they were written. When the element's text is not JSON,
     *     that text, trimmed.
     */
    public String getJson()
    {
        return this.json;
    }

    /**
     * @return {@code true} when the JSON held a {@code ClaimReview} object, from which the other properties are
     *     read; {@code false} when it is not JSON or holds no object, and every other property is {@code null}
     */
    public boolean hasFields()
    {
        return this.fields;
    }

    /**
     * @return {@code claimReviewed}
     */
    public String getClaimReviewed()
    {
        return this.claimReviewed;
    }

    /**
     * @param claimReviewed {@code claimReviewed}
     */
    public void setClaimReviewed(String claimReviewed)
    {
        this.claimReviewed = claimReviewed;
    }

    /**
     * @return {@code itemReviewed.author.name}
     */
    public String getItemReviewedAuthorName()
    {
        return this.itemReviewedAuthorName;
    }

    /**
     * @param itemReviewedAuthorName {@code itemReviewed.author.name}
     */
    public void setItemReviewedAuthorName(String itemReviewedAuthorName)
    {
        this.itemReviewedAuthorName = itemReviewedAuthorName;
    }

    /**
     * @return {@code itemReviewed.author.@type}, with {@code Personne} read as {@code Person}
     */
    public String getItemReviewedAuthorType()
    {
        return this.itemReviewedAuthorType;
    }

    /**
     * @param itemReviewedAuthorType {@code itemReviewed.author.@type}
     */
    public void setItemReviewedAuthorType(String itemReviewedAuthorType)
    {
        this.itemReviewedAuthorType = itemReviewedAuthorType;
    }

    /**
     * @return {@code itemReviewed.author.url}
     */
    public String getItemReviewedAuthorUrl()
    {
        return this.itemReviewedAuthorUrl;
    }

    /**
     * @param itemReviewedAuthorUrl {@code itemReviewed.author.url}
     */
    public void setItemReviewedAuthorUrl(String itemReviewedAuthorUrl)
    {
        this.itemReviewedAuthorUrl = itemReviewedAuthorUrl;
    }

    /**
     * @return the URL of the first {@code itemReviewed.appearance}, which may be a URL, a {@code CreativeWork} or an
     *     array of either
     */
    public String getItemReviewedAppearanceUrl()
    {
        return this.itemReviewedAppearanceUrl;
    }

    /**
     * @param itemReviewedAppearanceUrl the URL of the first {@code itemReviewed.appearance}
     */
    public void setItemReviewedAppearanceUrl(String itemReviewedAppearanceUrl)
    {
        this.itemReviewedAppearanceUrl = itemReviewedAppearanceUrl;
    }

    /**
     * @return the date of {@code itemReviewed.datePublished}, at midnight in the default time zone; {@code null} when
     *     missing or not a date with a four-digit year
     */
    public Date getItemReviewedDatePublished()
    {
        return this.itemReviewedDatePublished;
    }

    /**
     * @param itemReviewedDatePublished the date of {@code itemReviewed.datePublished}
     */
    public void setItemReviewedDatePublished(Date itemReviewedDatePublished)
    {
        this.itemReviewedDatePublished = itemReviewedDatePublished;
    }

    /**
     * @return {@code reviewRating.ratingValue}, a JSON number given as its text
     */
    public String getReviewRatingValue()
    {
        return this.reviewRatingValue;
    }

    /**
     * @param reviewRatingValue {@code reviewRating.ratingValue}
     */
    public void setReviewRatingValue(String reviewRatingValue)
    {
        this.reviewRatingValue = reviewRatingValue;
    }

    /**
     * @return {@code reviewRating.alternateName}
     */
    public String getReviewRatingAlternateName()
    {
        return this.reviewRatingAlternateName;
    }

    /**
     * @param reviewRatingAlternateName {@code reviewRating.alternateName}
     */
    public void setReviewRatingAlternateName(String reviewRatingAlternateName)
    {
        this.reviewRatingAlternateName = reviewRatingAlternateName;
    }
}
