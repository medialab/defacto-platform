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

import java.net.URI;
import java.util.List;

import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;

import org.apache.commons.lang3.StringUtils;
import org.xwiki.component.annotation.Component;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.EntityReferenceSerializer;
import org.xwiki.model.reference.LocalDocumentReference;

import com.xpn.xwiki.XWiki;
import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.objects.BaseObject;
import com.xwiki.projects.defacto.platform.rss.RssFeedImportException;
import com.xwiki.projects.defacto.platform.rss.core.FeedCredentials;

/**
 * Reads a media's feed configuration: its {@code MediaClass} object and its feed account.
 *
 * @version $Id$
 */
@Component(roles = MediaFeedLoader.class)
@Singleton
public class MediaFeedLoader
{
    private static final LocalDocumentReference MEDIA_CLASS =
        new LocalDocumentReference(List.of("XWiki", "DeFacto", "Media"), "MediaClass");

    /**
     * The page next to the media page holding the feed's account, as {@code username:password}. Its view right is
     * restricted to administrators, and it is read here without any right check, so that the import works whoever
     * runs it.
     */
    private static final String ACCOUNT_PAGE = "RssAccount";

    private static final String SLASH = "/";

    @Inject
    private Provider<XWikiContext> xcontextProvider;

    @Inject
    @Named("local")
    private EntityReferenceSerializer<String> localSerializer;

    /**
     * @param mediaReference the media page
     * @return the media's feed configuration
     * @throws RssFeedImportException when the media page has no {@code MediaClass} object with a feed, or cannot be
     *     read
     */
    public MediaFeed load(DocumentReference mediaReference) throws RssFeedImportException
    {
        XWikiContext xcontext = this.xcontextProvider.get();
        XWiki xwiki = xcontext.getWiki();
        try {
            BaseObject mediaObject = xwiki.getDocument(mediaReference, xcontext).getXObject(MEDIA_CLASS);
            String feed = mediaObject == null ? null : StringUtils.trimToNull(mediaObject.getStringValue("feed"));
            if (feed == null) {
                throw new RssFeedImportException(String.format("The media [%s] has no feed", mediaReference));
            }
            // The site makes relative links absolute, so it must end with a slash.
            String site = StringUtils.trimToNull(mediaObject.getStringValue("site"));
            if (site != null && !site.endsWith(SLASH)) {
                site += SLASH;
            }
            DocumentReference accountReference =
                new DocumentReference(ACCOUNT_PAGE, mediaReference.getLastSpaceReference());
            XWikiDocument accountPage = xwiki.getDocument(accountReference, xcontext);
            FeedCredentials credentials =
                accountPage.isNew() ? null : FeedCredentials.parse(accountPage.getContent(), URI.create(feed));
            return new MediaFeed(mediaReference, this.localSerializer.serialize(mediaReference), feed, site,
                credentials);
        } catch (XWikiException | IllegalArgumentException e) {
            throw new RssFeedImportException(String.format("Failed to read the media [%s]", mediaReference), e);
        }
    }
}
