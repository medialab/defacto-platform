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

import java.util.ArrayList;
import java.util.List;

import com.rometools.rome.feed.synd.SyndCategory;

/**
 * Sorts the categories of a feed item by prefix: {@code Media topic/...}, {@code Location/...}, and {@code Tags/...}
 * or anything else as a tag. The {@code domain} attribute is ignored. The prefixes are a convention of the DE FACTO
 * pivot format, which the partner media follow in their feeds.
 *
 * @version $Id$
 */
public class EntryCategories
{
    private static final String MEDIA_TOPIC = "Media topic/";

    private static final String LOCATION = "Location/";

    private static final String TAGS = "Tags/";

    private final List<String> mediaTopics = new ArrayList<>();

    private final List<String> locations = new ArrayList<>();

    private final List<String> tags = new ArrayList<>();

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
            this.mediaTopics.add(name.substring(MEDIA_TOPIC.length()));
        } else if (name.startsWith(LOCATION)) {
            this.locations.add(name.substring(LOCATION.length()));
        } else if (name.startsWith(TAGS)) {
            this.tags.add(name.substring(TAGS.length()));
        } else {
            this.tags.add(name);
        }
    }

    /**
     * @return the media topics, in feed order
     */
    public List<String> getMediaTopics()
    {
        return this.mediaTopics;
    }

    /**
     * @return the locations, in feed order
     */
    public List<String> getLocations()
    {
        return this.locations;
    }

    /**
     * @return the tags, in feed order
     */
    public List<String> getTags()
    {
        return this.tags;
    }
}
