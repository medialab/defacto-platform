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

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;

import jakarta.inject.Singleton;

import org.xwiki.component.annotation.Component;

import com.xwiki.projects.defacto.platform.rss.core.FeedCredentials;

/**
 * Downloads a feed or a file over HTTP, sending the feed's credentials to the feed's host only.
 * <p>
 * Redirects are followed here rather than by the HTTP client, so that the credentials are decided again for each
 * hop: a redirect to another host does not carry them. As with {@link HttpClient.Redirect#NORMAL}, a redirect from
 * HTTPS to HTTP is refused.
 *
 * @version $Id$
 */
@Component(roles = FeedHttpClient.class)
@Singleton
public class FeedHttpClient
{
    /**
     * The value of the {@code Accept} header sent for a feed.
     */
    public static final String FEED_ACCEPT =
        "application/rss+xml, application/atom+xml, application/xml;q=0.9, */*;q=0.8";

    /**
     * The value of the {@code Accept} header sent for any other file.
     */
    public static final String ANY_ACCEPT = "*/*";

    /**
     * Connection and request timeout, generous because some partner sites answer slowly.
     */
    private static final Duration TIMEOUT = Duration.ofSeconds(50);

    private static final int MAX_REDIRECTS = 5;

    private static final Set<Integer> REDIRECT_STATUSES = Set.of(301, 302, 303, 307, 308);

    private static final String HTTPS = "https";

    private static final int SUCCESS_MIN = 200;

    private static final int SUCCESS_MAX = 299;

    private final HttpClient client =
        HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(TIMEOUT).build();

    /**
     * Downloads the given URL.
     *
     * @param url the URL, absolute, {@code http} or {@code https}
     * @param accept the value of the {@code Accept} header
     * @param credentials the feed's credentials, {@code null} when the feed has none
     * @return the response body and content type
     * @throws IOException when the URL is not an absolute HTTP URL, when the request fails, when the final status is
     *     not 2xx, or after too many redirects
     */
    public HttpBody get(String url, String accept, FeedCredentials credentials) throws IOException
    {
        URI current = toUri(url);
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpRequest.Builder builder =
                HttpRequest.newBuilder(current).timeout(TIMEOUT).GET().header("Accept", accept);
            if (credentials != null && credentials.appliesTo(current)) {
                builder.header("Authorization", credentials.toAuthorizationHeader());
            }
            HttpResponse<byte[]> response = send(builder.build());
            int status = response.statusCode();
            if (REDIRECT_STATUSES.contains(status)) {
                current = redirectTarget(current, response);
            } else if (status < SUCCESS_MIN || status > SUCCESS_MAX) {
                throw new IOException(String.format("GET [%s] returned HTTP status [%d]", current, status));
            } else {
                return new HttpBody(response.body(), response.headers().firstValue("Content-Type").orElse(null));
            }
        }
        throw new IOException(String.format("Too many redirects for [%s]", url));
    }

    private HttpResponse<byte[]> send(HttpRequest request) throws IOException
    {
        try {
            return this.client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(String.format("Interrupted while downloading [%s]", request.uri()), e);
        }
    }

    private URI redirectTarget(URI current, HttpResponse<byte[]> response) throws IOException
    {
        String location = response.headers().firstValue("Location")
            .orElseThrow(() -> new IOException(String.format("Redirect without location from [%s]", current)));
        URI target;
        try {
            target = current.resolve(location);
        } catch (IllegalArgumentException e) {
            throw new IOException(String.format("Invalid redirect location [%s] from [%s]", location, current), e);
        }
        if (HTTPS.equalsIgnoreCase(current.getScheme()) && !HTTPS.equalsIgnoreCase(target.getScheme())) {
            throw new IOException(String.format("Refused redirect from [%s] to [%s]", current, target));
        }
        return checkHttp(target, location);
    }

    private static URI toUri(String url) throws IOException
    {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            // Image URLs taken from the feed's HTML may hold spaces, which browsers accept: encode them rather than
            // lose the image.
            try {
                uri = URI.create(url.replace(" ", "%20"));
            } catch (IllegalArgumentException e2) {
                throw new IOException(String.format("Invalid URL [%s]", url), e2);
            }
        }
        return checkHttp(uri, url);
    }

    private static URI checkHttp(URI uri, String url) throws IOException
    {
        String scheme = uri.getScheme();
        if (uri.getHost() == null || !("http".equalsIgnoreCase(scheme) || HTTPS.equalsIgnoreCase(scheme))) {
            throw new IOException(String.format("Not an absolute HTTP URL [%s]", url));
        }
        return uri;
    }

    /**
     * A downloaded body.
     *
     * @version $Id$
     */
    public static final class HttpBody
    {
        private final byte[] bytes;

        private final String contentType;

        HttpBody(byte[] bytes, String contentType)
        {
            this.bytes = bytes;
            this.contentType = contentType;
        }

        /**
         * @return the response body
         */
        public byte[] getBytes()
        {
            return this.bytes;
        }

        /**
         * @return the {@code Content-Type} header, or {@code null}
         */
        public String getContentType()
        {
            return this.contentType;
        }
    }
}
