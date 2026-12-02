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

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.xwiki.projects.defacto.platform.rss.core.ClaimReview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link ClaimReviewMapper}.
 *
 * @version $Id$
 */
class ClaimReviewMapperTest
{
    private final ClaimReviewMapper mapper = new ClaimReviewMapper();

    @Test
    void mapsTheFieldsOfAClaimReview() throws Exception
    {
        ClaimReview review = this.mapper.map("""
            {"@type": "ClaimReview", "claimReviewed": "La Terre est plate",
             "itemReviewed": {"@type": "Claim", "author": {"@type": "Organization", "name": "Un site",
               "url": "https://example.org"}, "appearance": "https://example.org/post",
               "datePublished": "2024-01-08"},
             "reviewRating": {"@type": "Rating", "ratingValue": 1, "alternateName": "Faux"}}
            """);

        assertTrue(review.hasFields());
        assertEquals("La Terre est plate", review.getClaimReviewed());
        assertEquals("Un site", review.getItemReviewedAuthorName());
        assertEquals("Organization", review.getItemReviewedAuthorType());
        assertEquals("https://example.org", review.getItemReviewedAuthorUrl());
        assertEquals("https://example.org/post", review.getItemReviewedAppearanceUrl());
        assertEquals(midnight(2024, 1, 8), review.getItemReviewedDatePublished());
        // A JSON number is given as its text.
        assertEquals("1", review.getReviewRatingValue());
        assertEquals("Faux", review.getReviewRatingAlternateName());
    }

    @Test
    void usesTheFirstClaimReviewOfAnArrayAndKeepsThemAllInTheJson() throws Exception
    {
        ClaimReview review = this.mapper.map("[{\"claimReviewed\": \"first\"}, {\"claimReviewed\": \"second\"}]");

        assertEquals("first", review.getClaimReviewed());
        assertTrue(review.getJson().contains("second"), review.getJson());
    }

    @Test
    void keepsMissingValuesAsNull() throws Exception
    {
        ClaimReview review = this.mapper.map("{\"claimReviewed\": \"claim\"}");

        assertTrue(review.hasFields());
        assertNull(review.getItemReviewedAuthorName());
        assertNull(review.getItemReviewedAuthorType());
        assertNull(review.getItemReviewedAppearanceUrl());
        assertNull(review.getItemReviewedDatePublished());
    }

    @Test
    void hasNoFieldsWhenTheJsonHoldsNoObject() throws Exception
    {
        ClaimReview review = this.mapper.map("[1, 2]");

        assertFalse(review.hasFields());
        assertNull(review.getClaimReviewed());
        assertEquals("""
            [
                1,
                2
            ]""", review.getJson());
    }

    @Test
    void rewritesTheFrenchPersonTypeInTheFieldAndTheJson() throws Exception
    {
        ClaimReview review =
            this.mapper.map("{\"itemReviewed\": {\"author\": {\"@type\": \"Personne\", \"name\": \"X\"}}}");

        assertEquals("Person", review.getItemReviewedAuthorType());
        assertFalse(review.getJson().contains("Personne"), review.getJson());
        assertTrue(review.getJson().contains("\"@type\": \"Person\""), review.getJson());
    }

    @Test
    void takesTheUrlOfAnAppearanceObjectOrArray() throws Exception
    {
        assertEquals("https://a.example", this.mapper.map(
            "{\"itemReviewed\": {\"appearance\": {\"@type\": \"CreativeWork\", \"url\": \"https://a.example\"}}}")
            .getItemReviewedAppearanceUrl());
        assertEquals("https://b.example", this.mapper.map(
            "{\"itemReviewed\": {\"appearance\": [{\"url\": \"https://b.example\"}, {\"url\": \"https://c\"}]}}")
            .getItemReviewedAppearanceUrl());
        assertEquals("https://d.example",
            this.mapper.map("{\"itemReviewed\": {\"appearance\": [\"https://d.example\"]}}")
                .getItemReviewedAppearanceUrl());
    }

    @Test
    void ignoresInvalidDates() throws Exception
    {
        // The year AFP once sent, five digits long.
        assertNull(datePublished("82025-01-08"));
        assertNull(datePublished("2025-252024"));
        assertNull(datePublished("2025-13-45"));
        assertNull(datePublished("hier"));
    }

    @Test
    void acceptsADateTimeAndShortMonths() throws Exception
    {
        assertEquals(midnight(2025, 3, 4), datePublished("2025-03-04T10:15:00Z"));
        assertEquals(midnight(2025, 3, 4), datePublished("2025-3-4"));
    }

    @Test
    void prettyPrintsTheJsonWithFourSpacesAndKeepsDecimals() throws Exception
    {
        String json = this.mapper.map("{\"a\":1,\"b\":[1.50,\"é\"],\"c\":{},\"d\":[]}").getJson();

        assertEquals("""
            {
                "a": 1,
                "b": [
                    1.50,
                    "é"
                ],
                "c": {},
                "d": []
            }""", json);
    }

    @Test
    void rejectsInvalidJson()
    {
        assertThrows(JsonProcessingException.class, () -> this.mapper.map("{not json"));
    }

    private Date datePublished(String value) throws JsonProcessingException
    {
        return this.mapper.map("{\"itemReviewed\": {\"datePublished\": \"" + value + "\"}}")
            .getItemReviewedDatePublished();
    }

    private static Date midnight(int year, int month, int day)
    {
        return Date.from(LocalDate.of(year, month, day).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
