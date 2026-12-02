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
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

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

/**
 * Splits the ClaimReview JSON-LD of a feed item ({@code schema:review}) into {@code ClaimReviewClass} fields.
 * <p>
 * Only the first ClaimReview of an array goes into the fields. The whole JSON is kept, pretty-printed, in the
 * {@code json} field, so that the other ones survive there.
 *
 * @version $Id$
 */
@Component(roles = ClaimReviewMapper.class)
@Singleton
public class ClaimReviewMapper
{
    /**
     * The field holding the whole JSON.
     */
    public static final String JSON = "json";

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
     * Accepts one- or two-digit months and days, as Joda's {@code yyyy-MM-dd} used by the Groovy importer did.
     */
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("uuuu-M-d");

    /**
     * Keeps decimal numbers as they were written, {@code 4.50} included, as Groovy's pretty printer did.
     */
    private final ObjectMapper mapper = JsonMapper.builder()
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
        .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
        .build();

    private final ObjectWriter prettyWriter = this.mapper.writer(createPrettyPrinter());

    /**
     * @param json the text of the item's {@code schema:review} element
     * @return the {@code ClaimReviewClass} field values by field name, {@code json} included; a value may be
     *     {@code null}, which the caller sets too, as the Groovy importer did
     * @throws JsonProcessingException when the text is not JSON
     */
    public Map<String, Object> map(String json) throws JsonProcessingException
    {
        JsonNode root = this.mapper.readTree(json.trim());
        Map<String, Object> fields = new LinkedHashMap<>();
        JsonNode claimReview = root.isArray() ? root.path(0) : root;
        if (claimReview.isObject()) {
            JsonNode itemReviewed = claimReview.path("itemReviewed");
            JsonNode author = itemReviewed.path("author");
            fields.put(CLAIM_REVIEWED, text(claimReview.path(CLAIM_REVIEWED)));
            fields.put("itemReviewedAuthorName", text(author.path("name")));
            String type = text(author.path(TYPE));
            if (type != null) {
                if (FRENCH_PERSON.equals(type)) {
                    type = PERSON;
                    replaceFrenchPersonType(root);
                }
                fields.put("itemReviewedAuthorType", type);
            }
            fields.put("itemReviewedAuthorUrl", text(author.path(URL)));
            fields.put("itemReviewedAppearanceUrl", appearanceUrl(itemReviewed.path("appearance")));
            Date datePublished = parseDate(text(itemReviewed.path("datePublished")));
            if (datePublished != null) {
                fields.put("itemReviewedDatePublished", datePublished);
            }
            JsonNode rating = claimReview.path("reviewRating");
            fields.put("reviewRatingValue", text(rating.path("ratingValue")));
            fields.put("reviewRatingAlternateName", text(rating.path("alternateName")));
        }
        fields.put(JSON, this.prettyWriter.writeValueAsString(root));
        return fields;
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
     * Indents by four spaces with one space after each colon, the layout of Groovy's {@code JsonOutput.prettyPrint}
     * that the stored JSON had so far.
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
