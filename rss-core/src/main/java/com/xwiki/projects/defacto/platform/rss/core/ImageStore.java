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

import org.xwiki.rendering.listener.reference.ResourceReference;

/**
 * Stores an image downloaded from a feed item, and says how the converted content refers to it.
 * <p>
 * The reader downloads the image itself, so that the feed's credentials are only ever sent to the feed's host.
 *
 * @version $Id$
 * @since 0.1
 */
@FunctionalInterface
public interface ImageStore
{
    /**
     * @param url the image URL, as found in the item
     * @param content the downloaded bytes
     * @param contentType the {@code Content-Type} the server sent, or {@code null}
     * @return the reference that replaces the image URL in the content, such as an attachment, a URL or a path; or
     *     {@code null} to keep the original URL
     */
    ResourceReference store(String url, byte[] content, String contentType);
}
