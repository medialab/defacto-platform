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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.xwiki.component.annotation.Component;

import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.io.FeedException;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import com.xwiki.projects.defacto.platform.rss.RssFeedImportException;

/**
 * Fetches a media's feed and parses it with ROME.
 * <p>
 * The feed is decoded by ROME's {@link XmlReader}, which takes the encoding from the byte order mark, the
 * {@code Content-Type} header and the XML declaration, and ROME's parser does not load DTDs.
 *
 * @version $Id$
 */
@Component(roles = FeedReader.class)
@Singleton
public class FeedReader
{
    @Inject
    private FeedHttpClient httpClient;

    /**
     * @param media the media
     * @return the feed's items, in feed order
     * @throws RssFeedImportException when the feed cannot be fetched or parsed
     */
    public List<SyndEntry> readEntries(MediaFeed media) throws RssFeedImportException
    {
        try {
            FeedHttpClient.HttpBody body =
                this.httpClient.get(media.getFeedUrl(), FeedHttpClient.FEED_ACCEPT, media.getCredentials());
            XmlReader reader = new XmlReader(new ByteArrayInputStream(body.getBytes()), body.getContentType(), true);
            return new SyndFeedInput().build(reader).getEntries();
        } catch (IOException | FeedException | IllegalArgumentException e) {
            throw new RssFeedImportException(String.format("Failed to read the feed [%s]", media.getFeedUrl()), e);
        }
    }
}
