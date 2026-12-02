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

import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;

import org.xwiki.component.annotation.Component;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.DocumentReferenceResolver;
import org.xwiki.script.service.ScriptService;
import org.xwiki.security.authorization.AccessDeniedException;
import org.xwiki.security.authorization.AuthorizationManager;
import org.xwiki.security.authorization.ContextualAuthorizationManager;
import org.xwiki.security.authorization.Right;

import com.xpn.xwiki.XWikiContext;
import com.xwiki.projects.defacto.platform.rss.ImportResult;
import com.xwiki.projects.defacto.platform.rss.RssFeedImportException;
import com.xwiki.projects.defacto.platform.rss.RssFeedImporter;

/**
 * Lets the {@code XWiki.DeFacto.FactCheck.RssFeedImporter} page import a media's feed.
 *
 * @version $Id$
 * @since 0.1
 */
@Component
@Named(RssFeedImporterScriptService.ROLE_HINT)
@Singleton
public class RssFeedImporterScriptService implements ScriptService
{
    /**
     * The hint of this script service, {@code $services.defactoRssFeedImporter}.
     */
    public static final String ROLE_HINT = "defactoRssFeedImporter";

    @Inject
    private RssFeedImporter importer;

    @Inject
    private ContextualAuthorizationManager contextualAuthorizationManager;

    @Inject
    private AuthorizationManager authorizationManager;

    @Inject
    @Named("current")
    private DocumentReferenceResolver<String> resolver;

    @Inject
    private Provider<XWikiContext> xcontextProvider;

    /**
     * Imports the first items of the media's feed that have no page yet.
     * <p>
     * The import reads the feed's account, which only administrators can view, and sends it to the feed URL set on
     * the media page. It therefore requires Programming Right of the calling script's author, the bar the Groovy
     * importer had. The current user needs view right on the media page and edit right on its fact-checks space.
     *
     * @param media the media page reference, such as {@code Medias.Factuel.WebHome}
     * @param dryRun when {@code true}, the pages are built but not saved
     * @return what was imported
     * @throws AccessDeniedException when the script's author lacks Programming Right, or the current user lacks
     *     view right on the media page or edit right on its fact-checks space
     * @throws RssFeedImportException when the media has no feed, or the feed cannot be fetched, parsed or saved
     */
    public ImportResult importFeed(String media, boolean dryRun) throws AccessDeniedException, RssFeedImportException
    {
        DocumentReference mediaReference = this.resolver.resolve(media);
        // Without an entity, the check is on the calling script's author, and it accounts for dropped permissions.
        this.contextualAuthorizationManager.checkAccess(Right.PROGRAM);
        DocumentReference user = this.xcontextProvider.get().getUserReference();
        this.authorizationManager.checkAccess(Right.VIEW, user, mediaReference);
        this.authorizationManager.checkAccess(Right.EDIT, user,
            this.importer.getFactChecksSpaceReference(mediaReference));
        return this.importer.importFeed(mediaReference, dryRun);
    }
}
