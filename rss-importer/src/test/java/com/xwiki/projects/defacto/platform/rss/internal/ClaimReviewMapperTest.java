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

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;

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
    private static final String DATE_PUBLISHED = "itemReviewedDatePublished";

    private static final String APPEARANCE = "itemReviewedAppearanceUrl";

    private final ClaimReviewMapper mapper = new ClaimReviewMapper();

    @Test
    void mapsTheFieldsOfAClaimReview() throws Exception
    {
        Map<String, Object> fields = this.mapper.map("""
            {"@type": "ClaimReview", "claimReviewed": "La Terre est plate",
             "itemReviewed": {"@type": "Claim", "author": {"@type": "Organization", "name": "Un site",
               "url": "https://example.org"}, "appearance": "https://example.org/post",
               "datePublished": "2024-01-08"},
             "reviewRating": {"@type": "Rating", "ratingValue": 1, "alternateName": "Faux"}}
            """);

        assertEquals("La Terre est plate", fields.get("claimReviewed"));
        assertEquals("Un site", fields.get("itemReviewedAuthorName"));
        assertEquals("Organization", fields.get("itemReviewedAuthorType"));
        assertEquals("https://example.org", fields.get("itemReviewedAuthorUrl"));
        assertEquals("https://example.org/post", fields.get(APPEARANCE));
        assertEquals(midnight(2024, 1, 8), fields.get(DATE_PUBLISHED));
        // A JSON number reaches the StaticList field as its text.
        assertEquals("1", fields.get("reviewRatingValue"));
        assertEquals("Faux", fields.get("reviewRatingAlternateName"));
    }

    @Test
    void usesTheFirstClaimReviewOfAnArrayAndKeepsThemAllInTheJson() throws Exception
    {
        Map<String, Object> fields =
            this.mapper.map("[{\"claimReviewed\": \"first\"}, {\"claimReviewed\": \"second\"}]");

        assertEquals("first", fields.get("claimReviewed"));
        String json = (String) fields.get(ClaimReviewMapper.JSON);
        assertTrue(json.contains("second"), json);
    }

    @Test
    void keepsMissingValuesAsNull() throws Exception
    {
        Map<String, Object> fields = this.mapper.map("{\"claimReviewed\": \"claim\"}");

        assertTrue(fields.containsKey("itemReviewedAuthorName"));
        assertNull(fields.get("itemReviewedAuthorName"));
        assertNull(fields.get(APPEARANCE));
        // As in the Groovy importer, the author type and the date are only set when present.
        assertFalse(fields.containsKey("itemReviewedAuthorType"));
        assertFalse(fields.containsKey(DATE_PUBLISHED));
    }

    @Test
    void rewritesTheFrenchPersonTypeInTheFieldAndTheJson() throws Exception
    {
        Map<String, Object> fields =
            this.mapper.map("{\"itemReviewed\": {\"author\": {\"@type\": \"Personne\", \"name\": \"X\"}}}");

        assertEquals("Person", fields.get("itemReviewedAuthorType"));
        String json = (String) fields.get(ClaimReviewMapper.JSON);
        assertFalse(json.contains("Personne"), json);
        assertTrue(json.contains("\"@type\": \"Person\""), json);
    }

    @Test
    void takesTheUrlOfAnAppearanceObjectOrArray() throws Exception
    {
        assertEquals("https://a.example", this.mapper.map(
            "{\"itemReviewed\": {\"appearance\": {\"@type\": \"CreativeWork\", \"url\": \"https://a.example\"}}}")
            .get(APPEARANCE));
        assertEquals("https://b.example", this.mapper.map(
            "{\"itemReviewed\": {\"appearance\": [{\"url\": \"https://b.example\"}, {\"url\": \"https://c\"}]}}")
            .get(APPEARANCE));
        assertEquals("https://d.example",
            this.mapper.map("{\"itemReviewed\": {\"appearance\": [\"https://d.example\"]}}").get(APPEARANCE));
    }

    @Test
    void ignoresInvalidDates() throws Exception
    {
        // The year AFP once sent, five digits long.
        assertFalse(datePublished("82025-01-08").containsKey(DATE_PUBLISHED));
        assertFalse(datePublished("2025-252024").containsKey(DATE_PUBLISHED));
        assertFalse(datePublished("2025-13-45").containsKey(DATE_PUBLISHED));
        assertFalse(datePublished("hier").containsKey(DATE_PUBLISHED));
    }

    @Test
    void acceptsADateTimeAndShortMonths() throws Exception
    {
        assertEquals(midnight(2025, 3, 4), datePublished("2025-03-04T10:15:00Z").get(DATE_PUBLISHED));
        assertEquals(midnight(2025, 3, 4), datePublished("2025-3-4").get(DATE_PUBLISHED));
    }

    @Test
    void prettyPrintsTheJsonAsGroovyDid() throws Exception
    {
        String json = (String) this.mapper.map("{\"a\":1,\"b\":[1.50,\"é\"],\"c\":{},\"d\":[]}").get("json");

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

    private Map<String, Object> datePublished(String value) throws JsonProcessingException
    {
        return this.mapper.map("{\"itemReviewed\": {\"datePublished\": \"" + value + "\"}}");
    }

    private static Date midnight(int year, int month, int day)
    {
        return Date.from(LocalDate.of(year, month, day).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
