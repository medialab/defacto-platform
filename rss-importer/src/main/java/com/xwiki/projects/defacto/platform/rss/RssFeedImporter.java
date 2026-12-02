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
package com.xwiki.projects.defacto.platform.rss;

import org.xwiki.component.annotation.Role;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.SpaceReference;

/**
 * Imports the new items of a partner media's RSS feed as hidden, unpublished fact-check pages.
 * <p>
 * The media is a page holding a {@code XWiki.DeFacto.Media.MediaClass} object, whose {@code feed} property is the
 * feed URL and whose {@code site} property is the media's site, used to make the relative links of the imported
 * content absolute. A feed behind HTTP basic authentication has its account, as {@code username:password}, in the
 * content of the {@code RssAccount} page next to the media page.
 * <p>
 * This component does not check any right: callers do. The script service requires Programming Right of the calling
 * script's author, and view right on the media page and edit right on its fact-checks space for the current user.
 *
 * @version $Id$
 * @since 0.1
 */
@Role
public interface RssFeedImporter
{
    /**
     * Name of the space, under the media's space, that holds the imported fact-checks.
     */
    String FACT_CHECKS_SPACE = "Fact-checks";

    /**
     * Imports the first items of the feed of the given media. An item whose target page already exists is skipped.
     *
     * @param mediaReference the media page, holding the {@code MediaClass} object
     * @param dryRun when {@code true}, the pages are built but not saved, so that their content can be inspected
     * @return what was imported
     * @throws RssFeedImportException when the media has no feed, or when the feed cannot be fetched, parsed or saved
     */
    ImportResult importFeed(DocumentReference mediaReference, boolean dryRun) throws RssFeedImportException;

    /**
     * @param mediaReference the media page
     * @return the space that holds the fact-checks imported for the media, {@code <media space>.Fact-checks}
     */
    default SpaceReference getFactChecksSpaceReference(DocumentReference mediaReference)
    {
        return new SpaceReference(FACT_CHECKS_SPACE, mediaReference.getLastSpaceReference());
    }
}
