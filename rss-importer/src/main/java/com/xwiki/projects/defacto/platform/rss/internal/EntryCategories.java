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

import java.util.List;

import com.rometools.rome.feed.synd.SyndCategory;

/**
 * Sorts the categories of a feed item by prefix: {@code Media topic/...}, {@code Location/...}, and {@code Tags/...}
 * or anything else as a tag. The {@code domain} attribute is ignored.
 *
 * @version $Id$
 */
public class EntryCategories
{
    private static final String MEDIA_TOPIC = "Media topic/";

    private static final String LOCATION = "Location/";

    private static final String TAGS = "Tags/";

    private final StringBuilder mediaTopics = new StringBuilder();

    private final StringBuilder locations = new StringBuilder();

    private final StringBuilder tags = new StringBuilder();

    /**
     * @param categories the item's categories, may be {@code null}
     */
    public EntryCategories(List<SyndCategory> categories)
    {
        if (categories != null) {
            for (SyndCategory category : categories) {
                add(category.getName());
            }
        }
    }

    private void add(String name)
    {
        if (name == null) {
            return;
        }
        if (name.startsWith(MEDIA_TOPIC)) {
            this.mediaTopics.append(name.substring(MEDIA_TOPIC.length())).append('\n');
        } else if (name.startsWith(LOCATION)) {
            this.locations.append(name.substring(LOCATION.length())).append('\n');
        } else if (name.startsWith(TAGS)) {
            this.tags.append(name.substring(TAGS.length())).append('\n');
        } else {
            this.tags.append(name).append('\n');
        }
    }

    /**
     * @return the media topics, one per line
     */
    public String getMediaTopics()
    {
        return this.mediaTopics.toString().trim();
    }

    /**
     * @return the locations, one per line
     */
    public String getLocations()
    {
        return this.locations.toString().trim();
    }

    /**
     * @return the tags, one per line
     */
    public String getTags()
    {
        return this.tags.toString().trim();
    }
}
