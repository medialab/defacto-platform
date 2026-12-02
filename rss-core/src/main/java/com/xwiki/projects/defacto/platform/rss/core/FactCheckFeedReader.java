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

import java.util.List;

import org.xwiki.component.annotation.Role;

import com.rometools.rome.feed.synd.SyndEntry;

/**
 * Reads a fact-check RSS feed and turns its items into {@link FeedRecord}s, whose body is an XWiki Rendering XDOM.
 * <p>
 * Reading takes two steps so that a caller can skip the items it already has before {@link #readRecord} converts
 * them and downloads their images, which is the costly part.
 * <p>
 * This component depends on XWiki Commons and XWiki Rendering only. Outside a wiki, get it from an
 * {@code EmbeddableComponentManager} (in {@code xwiki-commons-component-default}) initialized with the class loader
 * that holds this module.
 *
 * @version $Id$
 * @since 0.1
 */
@Role
public interface FactCheckFeedReader
{
    /**
     * Downloads and parses the feed.
     *
     * @param source the feed
     * @return the feed's items, in feed order
     * @throws FeedReadException when the feed cannot be downloaded or parsed
     */
    List<SyndEntry> readEntries(FeedSource source) throws FeedReadException;

    /**
     * Converts one item. The header image and the images of the body are downloaded, with the source's credentials
     * when they are on the feed's host, and handed to the image store. What could not be converted is listed in
     * {@link FeedRecord#getWarnings()} rather than thrown.
     *
     * @param entry an item returned by {@link #readEntries}
     * @param source the feed the item comes from
     * @param images stores the downloaded images and says how the record refers to them
     * @return the record
     */
    FeedRecord readRecord(SyndEntry entry, FeedSource source, ImageStore images);
}
