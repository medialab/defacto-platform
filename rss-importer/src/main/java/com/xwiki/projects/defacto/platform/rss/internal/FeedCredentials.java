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
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.apache.commons.lang3.StringUtils;

/**
 * The HTTP basic authentication account of a protected feed, bound to the feed's host.
 *
 * @version $Id$
 */
public final class FeedCredentials
{
    private final String username;

    private final String password;

    private final String host;

    private FeedCredentials(String username, String password, String host)
    {
        this.username = username;
        this.password = password;
        this.host = host;
    }

    /**
     * @param account the account as {@code username:password}, the content of the media's {@code RssAccount} page
     * @param feedUri the feed URL, whose host is the only one the account is sent to
     * @return the credentials, or {@code null} when the account is blank or is not {@code username:password} with
     *     both parts non-empty
     */
    public static FeedCredentials parse(String account, URI feedUri)
    {
        String trimmed = StringUtils.trim(account);
        if (StringUtils.isEmpty(trimmed) || feedUri.getHost() == null) {
            return null;
        }
        String[] parts = trimmed.split(":", 2);
        if (parts.length != 2 || parts[0].isEmpty() || parts[1].isEmpty()) {
            return null;
        }
        return new FeedCredentials(parts[0], parts[1], feedUri.getHost());
    }

    /**
     * Whether the account may be sent to the given URL. It may only go to the feed's own host: an image embedded in
     * the feed but hosted elsewhere must not receive one media's account.
     *
     * @param uri the URL about to be requested
     * @return {@code true} when the URL's host is the feed's host
     */
    public boolean appliesTo(URI uri)
    {
        return this.host.equalsIgnoreCase(uri.getHost());
    }

    /**
     * @return the value of the {@code Authorization} header
     */
    public String toAuthorizationHeader()
    {
        String pair = this.username + ':' + this.password;
        return "Basic " + Base64.getEncoder().encodeToString(pair.getBytes(StandardCharsets.UTF_8));
    }
}
