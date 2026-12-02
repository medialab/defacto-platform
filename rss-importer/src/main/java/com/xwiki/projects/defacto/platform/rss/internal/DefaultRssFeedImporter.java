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

import java.util.ArrayList;
import java.util.List;

import jakarta.inject.Inject;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.xwiki.component.annotation.Component;
import org.xwiki.model.EntityType;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.EntityReferenceProvider;
import org.xwiki.model.reference.SpaceReference;

import com.rometools.rome.feed.synd.SyndEntry;
import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.api.Document;
import com.xwiki.projects.defacto.platform.rss.ImportResult;
import com.xwiki.projects.defacto.platform.rss.ImportedEntry;
import com.xwiki.projects.defacto.platform.rss.RssFeedImportException;
import com.xwiki.projects.defacto.platform.rss.RssFeedImporter;
import com.xwiki.projects.defacto.platform.rss.core.FactCheckFeedReader;
import com.xwiki.projects.defacto.platform.rss.core.FeedReadException;

/**
 * Default {@link RssFeedImporter}: fetches the media's feed, and turns each of its first 30 items whose page does not
 * exist yet into a hidden fact-check page at {@code <media space>.Fact-checks.<item title>.WebHome}.
 * <p>
 * Deduplication is by title: an item whose page exists is skipped, so a revised item is never re-imported. An item
 * without a title is skipped too.
 *
 * @version $Id$
 */
@Component
@Singleton
public class DefaultRssFeedImporter implements RssFeedImporter
{
    /**
     * Only the first items of a feed are considered, which are the newest ones in the partners' feeds.
     */
    private static final int MAX_ENTRIES = 30;

    private static final int MAX_PAGE_NAME_LENGTH = 200;

    @Inject
    private Logger logger;

    @Inject
    private Provider<XWikiContext> xcontextProvider;

    @Inject
    private EntityReferenceProvider entityReferenceProvider;

    @Inject
    private FactCheckNameStrategy nameStrategy;

    @Inject
    private MediaFeedLoader mediaFeedLoader;

    @Inject
    private FactCheckFeedReader feedReader;

    @Inject
    private FactCheckEntryImporter entryImporter;

    @Override
    public ImportResult importFeed(DocumentReference mediaReference, boolean dryRun) throws RssFeedImportException
    {
        XWikiContext xcontext = this.xcontextProvider.get();
        MediaFeed media = this.mediaFeedLoader.load(mediaReference);
        List<SyndEntry> entries;
        try {
            entries = this.feedReader.readEntries(media.getSource());
        } catch (FeedReadException e) {
            throw new RssFeedImportException(e.getMessage(), e);
        }
        ImportResult result = new ImportResult(dryRun);
        for (SyndEntry entry : entries.subList(0, Math.min(MAX_ENTRIES, entries.size()))) {
            if (StringUtils.isBlank(entry.getTitle())) {
                this.logger.warn("Skipped an item without title in the feed of [{}]", mediaReference);
                continue;
            }
            DocumentReference reference = getFactCheckReference(mediaReference, entry.getTitle().trim());
            try {
                if (!xcontext.getWiki().exists(reference, xcontext)) {
                    result.add(importEntry(entry, reference, media, dryRun, xcontext));
                }
            } catch (XWikiException e) {
                throw new RssFeedImportException(String.format("Failed to import [%s]", reference), e);
            }
        }
        return result;
    }

    private ImportedEntry importEntry(SyndEntry entry, DocumentReference reference, MediaFeed media, boolean dryRun,
        XWikiContext xcontext) throws XWikiException
    {
        Document page = xcontext.getWiki().getDocument(reference, xcontext).newDocument(xcontext);
        List<String> warnings = new ArrayList<>();
        this.entryImporter.fill(entry, page, media, warnings);
        for (String warning : warnings) {
            this.logger.warn("[{}]: {}", reference, warning);
        }
        if (!dryRun) {
            page.save();
        }
        return new ImportedEntry(reference, page.getTitle(), page.getContent(), warnings);
    }

    private DocumentReference getFactCheckReference(DocumentReference mediaReference, String title)
    {
        String pageName = this.nameStrategy.transform(title);
        if (pageName.length() > MAX_PAGE_NAME_LENGTH) {
            pageName = pageName.substring(0, MAX_PAGE_NAME_LENGTH);
        }
        SpaceReference factCheckSpace = new SpaceReference(pageName, getFactChecksSpaceReference(mediaReference));
        String defaultName = this.entityReferenceProvider.getDefaultReference(EntityType.DOCUMENT).getName();
        return new DocumentReference(defaultName, factCheckSpace);
    }
}
