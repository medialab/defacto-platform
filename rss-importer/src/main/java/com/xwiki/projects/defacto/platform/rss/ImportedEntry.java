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

import java.util.Collections;
import java.util.List;

import org.xwiki.model.reference.DocumentReference;

/**
 * One feed item imported as a fact-check page.
 *
 * @version $Id$
 * @since 0.1
 */
public class ImportedEntry
{
    private final DocumentReference reference;

    private final String title;

    private final String content;

    private final List<String> warnings;

    /**
     * @param reference the fact-check page
     * @param title the page title, the item's title
     * @param content the generated page content, in XWiki 2.1 syntax
     * @param warnings what could not be imported, such as an image that could not be downloaded
     */
    public ImportedEntry(DocumentReference reference, String title, String content, List<String> warnings)
    {
        this.reference = reference;
        this.title = title;
        this.content = content;
        this.warnings = List.copyOf(warnings);
    }

    /**
     * @return the fact-check page
     */
    public DocumentReference getReference()
    {
        return this.reference;
    }

    /**
     * @return the page title
     */
    public String getTitle()
    {
        return this.title;
    }

    /**
     * @return the generated page content, in XWiki 2.1 syntax, or {@code null} when the item's body could not be
     *     parsed
     */
    public String getContent()
    {
        return this.content;
    }

    /**
     * @return what could not be imported for this item, empty when everything was
     */
    public List<String> getWarnings()
    {
        return Collections.unmodifiableList(this.warnings);
    }
}
