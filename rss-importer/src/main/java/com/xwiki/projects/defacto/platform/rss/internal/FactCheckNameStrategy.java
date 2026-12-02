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

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.xwiki.component.annotation.Component;
import org.xwiki.model.validation.EntityNameValidation;
import org.xwiki.model.validation.EntityNameValidationConfiguration;
import org.xwiki.model.validation.EntityNameValidationManager;

/**
 * Turns an item title into a page name with the wiki's entity name strategy, as
 * {@code $services.modelvalidation.transformName(title)} does.
 *
 * @version $Id$
 */
@Component(roles = FactCheckNameStrategy.class)
@Singleton
public class FactCheckNameStrategy
{
    @Inject
    private EntityNameValidationManager entityNameValidationManager;

    @Inject
    private EntityNameValidationConfiguration entityNameValidationConfiguration;

    /**
     * @param title the item title
     * @return the title transformed by the configured name strategy, or as it is when the wiki does not transform
     *     names
     */
    public String transform(String title)
    {
        EntityNameValidation strategy = this.entityNameValidationManager.getEntityReferenceNameStrategy();
        if (this.entityNameValidationConfiguration.useTransformation() && strategy != null) {
            return strategy.transform(title);
        }
        return title;
    }
}
