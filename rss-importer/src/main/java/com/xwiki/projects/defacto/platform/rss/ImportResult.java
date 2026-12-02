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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The outcome of one import: the feed items that became pages (or would have, in a dry run).
 *
 * @version $Id$
 * @since 0.1
 */
public class ImportResult
{
    private final List<ImportedEntry> entries = new ArrayList<>();

    private final boolean dryRun;

    /**
     * @param dryRun whether the pages were left unsaved
     */
    public ImportResult(boolean dryRun)
    {
        this.dryRun = dryRun;
    }

    /**
     * @param entry an imported entry to add to the result
     */
    public void add(ImportedEntry entry)
    {
        this.entries.add(entry);
    }

    /**
     * @return the imported entries, in feed order; items whose page already existed are not listed
     */
    public List<ImportedEntry> getEntries()
    {
        return Collections.unmodifiableList(this.entries);
    }

    /**
     * @return the number of new pages, the value the media page shows after an import
     */
    public int getCount()
    {
        return this.entries.size();
    }

    /**
     * @return {@code true} when the pages were built but not saved
     */
    public boolean isDryRun()
    {
        return this.dryRun;
    }
}
