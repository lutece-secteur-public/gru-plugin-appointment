/*
 * Copyright (c) 2002-2025, City of Paris
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *
 *  1. Redistributions of source code must retain the above copyright notice
 *     and the following disclaimer.
 *
 *  2. Redistributions in binary form must reproduce the above copyright notice
 *     and the following disclaimer in the documentation and/or other materials
 *     provided with the distribution.
 *
 *  3. Neither the name of 'Mairie de Paris' nor 'Lutece' nor the names of its
 *     contributors may be used to endorse or promote products derived from
 *     this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * License 1.0
 */
package fr.paris.lutece.plugins.appointment.web;

import java.util.Map;

import org.apache.commons.lang3.math.NumberUtils;

import fr.paris.lutece.api.user.User;
import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.portal.service.admin.AccessDeniedException;
import fr.paris.lutece.portal.service.admin.AdminUserService;
import fr.paris.lutece.portal.service.rbac.RBACService;
import fr.paris.lutece.portal.service.security.SecurityTokenHandler;
import fr.paris.lutece.portal.service.workgroup.AdminWorkgroupService;
import fr.paris.lutece.portal.util.mvc.admin.MVCAdminJspBean;
import fr.paris.lutece.portal.web.LocalVariables;
import fr.paris.lutece.portal.web.cdi.mvc.Models;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Common class of the back office controllers of the plugin: their security token is enabled, and every view and action uses the same token
 * key, so that a page of the plugin can post any action of the plugin (forms, modals of the calendars, confirmations of removal)
 */
public abstract class AbstractAppointmentJspBean extends MVCAdminJspBean
{
    /**
     * The key of the security token shared by the views and the actions of the back office controllers of the plugin
     */
    public static final String SECURITY_TOKEN_ACTION = "appointment.admin";

    private static final long serialVersionUID = -2410845203569818716L;

    /**
     * {@inheritDoc} The token of the page is put in the model, so that the core adds it to every form of the page
     */
    @Override
    protected String getPage( String strPageTitleProperty, String strTemplate, Map<String, Object> model )
    {
        String strToken = getPageSecurityToken( );
        if ( strToken != null && model != null && !model.containsKey( SecurityTokenHandler.MARK_CSRF_TOKEN ) )
        {
            model.put( SecurityTokenHandler.MARK_CSRF_TOKEN, strToken );
        }
        return super.getPage( strPageTitleProperty, strTemplate, model );
    }

    /**
     * {@inheritDoc} The token of the page is put in the model, so that the core adds it to every form of the page
     */
    @Override
    protected String getPage( String strPageTitleProperty, String strTemplate, Models model )
    {
        String strToken = getPageSecurityToken( );
        if ( strToken != null && model != null && model.get( SecurityTokenHandler.MARK_CSRF_TOKEN ) == null )
        {
            model.put( SecurityTokenHandler.MARK_CSRF_TOKEN, strToken );
        }
        return super.getPage( strPageTitleProperty, strTemplate, model );
    }

    /**
     * Tells whether the user of the request holds a permission on an appointment form and belongs to its workgroup: the list of the forms hides the
     * forms of the other workgroups, their pages and actions are refused too
     *
     * @param request
     *            the request
     * @param nIdForm
     *            the form id
     * @param strPermission
     *            the permission on the form
     * @return true if the form exists, the user has the permission on it and belongs to its workgroup
     */
    protected static boolean isAuthorizedForm( HttpServletRequest request, int nIdForm, String strPermission )
    {
        User user = AdminUserService.getAdminUser( request );
        Form form = FormService.findFormLightByPrimaryKey( nIdForm );

        return form != null && RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, Integer.toString( nIdForm ), strPermission, user )
                && AdminWorkgroupService.isAuthorized( form, user );
    }

    /**
     * Checks that the user of the request holds a permission on an appointment form (given by its id as posted) and belongs to its workgroup. An
     * unknown form is checked on the permission only, so that the caller can still answer it as before (list of the forms).
     *
     * @param request
     *            the request
     * @param strIdForm
     *            the form id, as posted
     * @param strPermission
     *            the permission on the form
     * @throws AccessDeniedException
     *             if the user does not hold the permission or does not belong to the workgroup of the form
     */
    protected static void checkFormPermission( HttpServletRequest request, String strIdForm, String strPermission ) throws AccessDeniedException
    {
        User user = AdminUserService.getAdminUser( request );

        if ( !RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm, strPermission, user ) )
        {
            throw new AccessDeniedException( strPermission );
        }

        Form form = FormService.findFormLightByPrimaryKey( NumberUtils.toInt( strIdForm, -1 ) );

        if ( form != null && !AdminWorkgroupService.isAuthorized( form, user ) )
        {
            throw new AccessDeniedException( strPermission );
        }
    }

    /**
     * Get the security token generated for the current view or action
     *
     * @return the token, or null when the request has none
     */
    private static String getPageSecurityToken( )
    {
        HttpServletRequest request = LocalVariables.getRequest( );
        if ( request == null )
        {
            return null;
        }
        return CDI.current( ).select( SecurityTokenHandler.class ).get( ).resolveTokenValue( request );
    }
}
