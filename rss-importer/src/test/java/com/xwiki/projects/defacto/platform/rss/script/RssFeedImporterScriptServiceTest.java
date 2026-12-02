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
package com.xwiki.projects.defacto.platform.rss.script;

import java.util.List;

import jakarta.inject.Named;
import jakarta.inject.Provider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.DocumentReferenceResolver;
import org.xwiki.model.reference.SpaceReference;
import org.xwiki.security.authorization.AccessDeniedException;
import org.xwiki.security.authorization.AuthorizationManager;
import org.xwiki.security.authorization.ContextualAuthorizationManager;
import org.xwiki.security.authorization.Right;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;

import com.xpn.xwiki.XWikiContext;
import com.xwiki.projects.defacto.platform.rss.ImportResult;
import com.xwiki.projects.defacto.platform.rss.RssFeedImporter;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link RssFeedImporterScriptService}.
 *
 * @version $Id$
 */
@ComponentTest
class RssFeedImporterScriptServiceTest
{
    private static final String MEDIA_STRING = "Medias.Factuel.WebHome";

    private static final DocumentReference MEDIA =
        new DocumentReference("xwiki", List.of("Medias", "Factuel"), "WebHome");

    private static final SpaceReference FACT_CHECKS = new SpaceReference("Fact-checks", MEDIA.getLastSpaceReference());

    private static final DocumentReference USER = new DocumentReference("xwiki", "XWiki", "Editor");

    @InjectMockComponents
    private RssFeedImporterScriptService scriptService;

    @MockComponent
    private RssFeedImporter importer;

    @MockComponent
    private ContextualAuthorizationManager contextualAuthorizationManager;

    @MockComponent
    private AuthorizationManager authorizationManager;

    @MockComponent
    @Named("current")
    private DocumentReferenceResolver<String> resolver;

    @MockComponent
    private Provider<XWikiContext> xcontextProvider;

    @BeforeEach
    void setUp()
    {
        when(this.resolver.resolve(MEDIA_STRING)).thenReturn(MEDIA);
        when(this.importer.getFactChecksSpaceReference(MEDIA)).thenReturn(FACT_CHECKS);
        XWikiContext xcontext = mock(XWikiContext.class);
        when(this.xcontextProvider.get()).thenReturn(xcontext);
        when(xcontext.getUserReference()).thenReturn(USER);
    }

    @Test
    void importsWhenAllRightsAreGranted() throws Exception
    {
        ImportResult result = new ImportResult(true);
        when(this.importer.importFeed(MEDIA, true)).thenReturn(result);

        assertSame(result, this.scriptService.importFeed(MEDIA_STRING, true));
        verify(this.authorizationManager).checkAccess(Right.VIEW, USER, MEDIA);
        verify(this.authorizationManager).checkAccess(Right.EDIT, USER, FACT_CHECKS);
    }

    @Test
    void refusesAScriptAuthorWithoutProgrammingRight() throws Exception
    {
        doThrow(new AccessDeniedException(Right.PROGRAM, null, null)).when(this.contextualAuthorizationManager)
            .checkAccess(Right.PROGRAM);

        assertThrows(AccessDeniedException.class, () -> this.scriptService.importFeed(MEDIA_STRING, false));
        verify(this.importer, never()).importFeed(eq(MEDIA), anyBoolean());
    }

    @Test
    void refusesAUserWhoCannotEditTheFactChecks() throws Exception
    {
        doThrow(new AccessDeniedException(Right.EDIT, USER, FACT_CHECKS)).when(this.authorizationManager)
            .checkAccess(Right.EDIT, USER, FACT_CHECKS);

        assertThrows(AccessDeniedException.class, () -> this.scriptService.importFeed(MEDIA_STRING, false));
        verify(this.importer, never()).importFeed(eq(MEDIA), anyBoolean());
    }
}
