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
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;

import jakarta.inject.Singleton;

import org.xwiki.component.annotation.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xwiki.projects.defacto.platform.rss.core.ClaimReview;

/**
 * Flattens the ClaimReview JSON-LD of a feed item ({@code schema:review}) into a {@link ClaimReview}.
 * <p>
 * Only the first ClaimReview of an array is flattened. The whole JSON is kept, pretty-printed, so that the other ones
 * survive there.
 *
 * @version $Id$
 */
@Component(roles = ClaimReviewMapper.class)
@Singleton
public class ClaimReviewMapper
{
    private static final String CLAIM_REVIEWED = "claimReviewed";

    private static final String TYPE = "@type";

    private static final String URL = "url";

    /**
     * The author type Factuel once emitted in French.
     */
    private static final String FRENCH_PERSON = "Personne";

    private static final String PERSON = "Person";

    /**
     * Part of an invalid date AFP sent; such a value is ignored.
     */
    private static final String KNOWN_BAD_DATE = "252024";

    private static final int YEAR_DIGITS = 4;

    /**
     * Accepts one- or two-digit months and days, such as {@code 2025-3-4}, which some feeds send.
     */
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("uuuu-M-d");

    /**
     * Keeps decimal numbers as they were written, {@code 4.50} included, so that the stored JSON is the feed's.
     */
    private final ObjectMapper mapper = JsonMapper.builder()
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
        .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
        .build();

    private final ObjectWriter prettyWriter = this.mapper.writer(createPrettyPrinter());

    /**
     * @param json the text of the item's {@code schema:review} element
     * @return the flattened ClaimReview
     * @throws JsonProcessingException when the text is not JSON
     */
    public ClaimReview map(String json) throws JsonProcessingException
    {
        JsonNode root = this.mapper.readTree(json.trim());
        JsonNode node = root.isArray() ? root.path(0) : root;
        if (!node.isObject()) {
            return new ClaimReview(this.prettyWriter.writeValueAsString(root), false);
        }
        JsonNode itemReviewed = node.path("itemReviewed");
        JsonNode author = itemReviewed.path("author");
        String type = text(author.path(TYPE));
        if (FRENCH_PERSON.equals(type)) {
            type = PERSON;
            replaceFrenchPersonType(root);
        }
        ClaimReview claimReview = new ClaimReview(this.prettyWriter.writeValueAsString(root), true);
        claimReview.setClaimReviewed(text(node.path(CLAIM_REVIEWED)));
        claimReview.setItemReviewedAuthorName(text(author.path("name")));
        claimReview.setItemReviewedAuthorType(type);
        claimReview.setItemReviewedAuthorUrl(text(author.path(URL)));
        claimReview.setItemReviewedAppearanceUrl(appearanceUrl(itemReviewed.path("appearance")));
        claimReview.setItemReviewedDatePublished(parseDate(text(itemReviewed.path("datePublished"))));
        JsonNode rating = node.path("reviewRating");
        claimReview.setReviewRatingValue(text(rating.path("ratingValue")));
        claimReview.setReviewRatingAlternateName(text(rating.path("alternateName")));
        return claimReview;
    }

    /**
     * The appearance may be a URL, a {@code CreativeWork} object or an array of either, as the pivot format
     * recommends. The field takes the URL of the first one.
     */
    private static String appearanceUrl(JsonNode appearance)
    {
        JsonNode first = appearance.isArray() ? appearance.path(0) : appearance;
        return first.isObject() ? text(first.path(URL)) : text(first);
    }

    /**
     * Parses the date part of {@code itemReviewed.datePublished}. A value whose year does not have four digits, such
     * as AFP's {@code 82025-01-08}, or that contains {@code 252024}, is ignored, as is any value that is not a date.
     */
    private static Date parseDate(String value)
    {
        if (value == null || value.contains(KNOWN_BAD_DATE) || value.indexOf('-') != YEAR_DIGITS) {
            return null;
        }
        int timeIndex = value.indexOf('T');
        String datePart = timeIndex < 0 ? value : value.substring(0, timeIndex);
        try {
            return Date.from(LocalDate.parse(datePart, DATE_FORMAT).atStartOfDay(ZoneId.systemDefault()).toInstant());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * Rewrites every {@code "@type": "Personne"} of the JSON as {@code "Person"}.
     */
    private static void replaceFrenchPersonType(JsonNode node)
    {
        if (node.isObject() && FRENCH_PERSON.equals(text(node.path(TYPE)))) {
            ((ObjectNode) node).put(TYPE, PERSON);
        }
        node.forEach(ClaimReviewMapper::replaceFrenchPersonType);
    }

    /**
     * @return the text of a value node, the JSON of an object or array, {@code null} when missing or null
     */
    private static String text(JsonNode node)
    {
        if (node.isMissingNode() || node.isNull()) {
            return null;
        }
        return node.isValueNode() ? node.asText() : node.toString();
    }

    /**
     * Indents by four spaces with one space after each colon, the layout of the JSON DE FACTO has stored so far, so
     * that old and new ClaimReviews read and compare alike.
     */
    private static DefaultPrettyPrinter createPrettyPrinter()
    {
        DefaultIndenter indenter = new DefaultIndenter("    ", "\n");
        Separators separators = Separators.createDefaultInstance()
            .withObjectFieldValueSpacing(Separators.Spacing.AFTER)
            .withObjectEmptySeparator("")
            .withArrayEmptySeparator("");
        return new DefaultPrettyPrinter(separators).withObjectIndenter(indenter).withArrayIndenter(indenter);
    }
}
