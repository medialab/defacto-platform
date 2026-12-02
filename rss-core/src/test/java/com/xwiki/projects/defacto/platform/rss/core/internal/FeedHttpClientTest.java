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
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.xwiki.projects.defacto.platform.rss.core.FeedCredentials;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Unit tests for {@link FeedHttpClient} and {@link FeedCredentials}.
 *
 * @version $Id$
 */
class FeedHttpClientTest
{
    private static final String NO_AUTHORIZATION = "none";

    private static final byte[] BODY = "body".getBytes(StandardCharsets.UTF_8);

    private final FeedHttpClient client = new FeedHttpClient();

    /**
     * The {@code Authorization} header received, by request path.
     */
    private final Map<String, String> authorizations = new ConcurrentHashMap<>();

    private HttpServer server;

    /**
     * The feed's host, to which the credentials are bound.
     */
    private String feedHost;

    /**
     * The same server under another host name, standing for a third-party host.
     */
    private String otherHost;

    private FeedCredentials credentials;

    @BeforeEach
    void startServer() throws IOException
    {
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        this.server.createContext("/", this::handle);
        this.server.start();
        int port = this.server.getAddress().getPort();
        this.feedHost = "http://localhost:" + port;
        this.otherHost = "http://127.0.0.1:" + port;
        this.credentials = FeedCredentials.parse(" user:pass:word \n", URI.create(this.feedHost + "/feed"));
    }

    @AfterEach
    void stopServer()
    {
        this.server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException
    {
        String path = exchange.getRequestURI().getPath();
        this.authorizations.put(path,
            exchange.getRequestHeaders().getOrDefault("Authorization", List.of(NO_AUTHORIZATION)).get(0));
        if (path.startsWith("/redirect")) {
            exchange.getResponseHeaders().add("Location", this.otherHost + "/image.jpg");
            exchange.sendResponseHeaders(302, -1);
        } else if (path.startsWith("/missing")) {
            exchange.sendResponseHeaders(404, -1);
        } else {
            exchange.getResponseHeaders().add("Content-Type", "application/rss+xml; charset=UTF-8");
            exchange.sendResponseHeaders(200, BODY.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(BODY);
            }
        }
        exchange.close();
    }

    @Test
    void sendsTheCredentialsToTheFeedHost() throws IOException
    {
        FeedHttpClient.HttpBody body =
            this.client.get(this.feedHost + "/feed", FeedHttpClient.FEED_ACCEPT, this.credentials);

        assertArrayEquals(BODY, body.getBytes());
        assertEquals("application/rss+xml; charset=UTF-8", body.getContentType());
        // The password may hold a colon: only the first one separates it from the user name.
        assertEquals("Basic dXNlcjpwYXNzOndvcmQ=", this.authorizations.get("/feed"));
    }

    @Test
    void doesNotSendTheCredentialsToAnotherHost() throws IOException
    {
        this.client.get(this.otherHost + "/image.jpg", FeedHttpClient.ANY_ACCEPT, this.credentials);

        assertEquals(NO_AUTHORIZATION, this.authorizations.get("/image.jpg"));
    }

    @Test
    void doesNotSendTheCredentialsAfterARedirectToAnotherHost() throws IOException
    {
        FeedHttpClient.HttpBody body =
            this.client.get(this.feedHost + "/redirect", FeedHttpClient.ANY_ACCEPT, this.credentials);

        assertArrayEquals(BODY, body.getBytes());
        assertEquals("Basic dXNlcjpwYXNzOndvcmQ=", this.authorizations.get("/redirect"));
        assertEquals(NO_AUTHORIZATION, this.authorizations.get("/image.jpg"));
    }

    @Test
    void acceptsAUrlWithSpaces() throws IOException
    {
        this.client.get(this.feedHost + "/my image.jpg", FeedHttpClient.ANY_ACCEPT, null);

        assertEquals(NO_AUTHORIZATION, this.authorizations.get("/my image.jpg"));
    }

    @Test
    void failsOnAnErrorStatus()
    {
        IOException exception = assertThrows(IOException.class,
            () -> this.client.get(this.feedHost + "/missing", FeedHttpClient.ANY_ACCEPT, null));
        assertEquals("GET [" + this.feedHost + "/missing] returned HTTP status [404]", exception.getMessage());
    }

    @Test
    void failsOnARelativeOrNonHttpUrl()
    {
        assertThrows(IOException.class, () -> this.client.get("/images/a.jpg", FeedHttpClient.ANY_ACCEPT, null));
        assertThrows(IOException.class,
            () -> this.client.get("data:image/png;base64,AAAA", FeedHttpClient.ANY_ACCEPT, null));
    }

    @Test
    void parsesOnlyCompleteAccounts()
    {
        URI feed = URI.create("https://feeds.example/rss");
        assertNull(FeedCredentials.parse(null, feed));
        assertNull(FeedCredentials.parse("  ", feed));
        assertNull(FeedCredentials.parse("user", feed));
        assertNull(FeedCredentials.parse(":pass", feed));
        assertNull(FeedCredentials.parse("user:", feed));
    }
}
