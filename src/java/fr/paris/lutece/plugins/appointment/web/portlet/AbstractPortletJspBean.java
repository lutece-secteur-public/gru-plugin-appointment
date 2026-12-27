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
package fr.paris.lutece.plugins.appointment.web.portlet;

import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;

import fr.paris.lutece.api.user.User;
import fr.paris.lutece.portal.business.portlet.Portlet;
import fr.paris.lutece.portal.business.portlet.PortletHome;
import fr.paris.lutece.portal.business.portlet.PortletType;
import fr.paris.lutece.portal.business.portlet.PortletTypeHome;
import fr.paris.lutece.portal.service.i18n.I18nService;
import fr.paris.lutece.portal.service.portlet.PortletResourceIdService;
import fr.paris.lutece.portal.service.rbac.RBACService;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import fr.paris.lutece.portal.web.constants.Messages;
import fr.paris.lutece.portal.service.security.SecurityTokenService;
import fr.paris.lutece.portal.web.portlet.PortletJspBean;

/**
 * Create and modify screens shared by the appointment portlets.
 */
public abstract class AbstractPortletJspBean extends PortletJspBean
{
    private static final Logger LOGGER = LogManager.getLogger( );

    private static final long serialVersionUID = 8507575062494354655L;
    private static final String MESSAGE_PORTLET_TYPE_NOT_FOUND = "appointment.message.portletTypeNotFound";
    private static final String MESSAGE_PORTLET_NOT_FOUND = "appointment.message.portletNotFound";

    /** Security token action of the portlet creation. */
    protected static final String ACTION_CREATE_PORTLET = "appointment.createPortlet";

    /** Security token action of the portlet modification. */
    protected static final String ACTION_MODIFY_PORTLET = "appointment.modifyPortlet";

    /** Message shown when the security token of a portlet form is missing or invalid. */
    protected static final String MESSAGE_INVALID_TOKEN = "appointment.message.error.invalidToken";

    /**
     * {@inheritDoc}
     */
    @Override
    public String getCreate( HttpServletRequest request )
    {
        String strPageId = request.getParameter( PARAMETER_PAGE_ID );
        String strPortletTypeId = request.getParameter( PARAMETER_PORTLET_TYPE_ID );

        if ( !StringUtils.isNumeric( strPageId ) || StringUtils.isEmpty( strPortletTypeId ) || PortletTypeHome.findByPrimaryKey( strPortletTypeId ) == null )
        {
            return I18nService.getLocalizedString( MESSAGE_PORTLET_TYPE_NOT_FOUND, getLocale( ) );
        }

        // the screen needs the permission the creation needs: CREATE on the type of the portlet of this bean
        if ( !StringUtils.equals( getPortletTypeId( ), strPortletTypeId ) || !isAuthorizedOnPortletType( getPortletTypeId( ), PortletResourceIdService.PERMISSION_CREATE ) )
        {
            return getAccessDeniedHtml( strPortletTypeId, PortletResourceIdService.PERMISSION_CREATE );
        }

        Map<String, Object> model = getPortletModel( );
        model.put( SecurityTokenService.MARK_TOKEN, getSecurityTokenService( ).getToken( request, ACTION_CREATE_PORTLET ) );

        return getCreateTemplate( strPageId, strPortletTypeId, model ).getHtml( );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getModify( HttpServletRequest request )
    {
        String strPortletId = request.getParameter( PARAMETER_PORTLET_ID );
        Portlet portlet = StringUtils.isNumeric( strPortletId ) ? PortletHome.findByPrimaryKey( Integer.parseInt( strPortletId ) ) : null;

        if ( portlet == null )
        {
            return I18nService.getLocalizedString( MESSAGE_PORTLET_NOT_FOUND, getLocale( ) );
        }

        // the screen needs the permission the modification needs: MANAGE on the type of the portlet
        if ( !StringUtils.equals( getPortletTypeId( ), portlet.getPortletTypeId( ) )
                || !isAuthorizedOnPortletType( portlet.getPortletTypeId( ), PortletResourceIdService.PERMISSION_MANAGE ) )
        {
            return getAccessDeniedHtml( portlet.getPortletTypeId( ), PortletResourceIdService.PERMISSION_MANAGE );
        }

        Map<String, Object> model = getPortletModel( portlet );
        model.put( SecurityTokenService.MARK_TOKEN, getSecurityTokenService( ).getToken( request, ACTION_MODIFY_PORTLET ) );

        return getModifyTemplate( portlet, model ).getHtml( );
    }

    /**
     * Returns the type of the portlets this bean creates and modifies
     *
     * @return the portlet type id
     */
    protected abstract String getPortletTypeId( );

    /**
     * Checks that the current user may create a portlet of the type of this bean on a page: CREATE on the portlet type, page in his
     * perimeter
     *
     * @param request
     *            the request
     * @param nPageId
     *            the page of the new portlet
     * @return the URL of the access denied message, or null if allowed
     */
    protected String checkCreatePermission( HttpServletRequest request, int nPageId )
    {
        return checkPortletPermission( request, getPortletTypeId( ), PortletResourceIdService.PERMISSION_CREATE, nPageId );
    }

    /**
     * Checks that the current user may modify a portlet: the portlet is of the type of this bean, MANAGE on its type, its page and the
     * posted page in his perimeter
     *
     * @param request
     *            the request
     * @param portlet
     *            the portlet, may be null
     * @return the URL of the access denied message, or null if allowed
     */
    protected String checkModifyPermission( HttpServletRequest request, Portlet portlet )
    {
        if ( portlet == null || !StringUtils.equals( getPortletTypeId( ), portlet.getPortletTypeId( ) ) )
        {
            return getPageUrl( NumberUtils.toInt( request.getParameter( PARAMETER_PAGE_ID ), -1 ) );
        }
        int nPostedPageId = NumberUtils.toInt( request.getParameter( PARAMETER_PAGE_ID ), portlet.getPageId( ) );

        return checkPortletPermission( request, portlet.getPortletTypeId( ), PortletResourceIdService.PERMISSION_MANAGE, portlet.getPageId( ), nPostedPageId );
    }

    private boolean isAuthorizedOnPortletType( String strPortletTypeId, String strPermission )
    {
        return RBACService.isAuthorized( PortletType.RESOURCE_TYPE, strPortletTypeId, strPermission, (User) getUser( ) );
    }

    private String getAccessDeniedHtml( String strPortletTypeId, String strPermission )
    {
        LOGGER.info( "Portlet screen refused: user {} may not {} a portlet of type {}", getUser( ).getUserId( ), strPermission, strPortletTypeId );

        return "<div class=\"alert alert-danger\" role=\"alert\">" + I18nService.getLocalizedString( Messages.USER_ACCESS_DENIED, getLocale( ) ) + "</div>";
    }

    /**
     * Returns the model the create and modify forms of the portlet need beyond the common portlet fields.
     *
     * @return the model, empty by default
     */
    protected Map<String, Object> getPortletModel( )
    {
        return new HashMap<>( );
    }

    /**
     * Returns the model the modify form of a portlet needs beyond the common portlet fields.
     *
     * @param portlet
     *            the portlet being modified
     * @return the model, the one of the create form by default
     */
    protected Map<String, Object> getPortletModel( Portlet portlet )
    {
        return getPortletModel( );
    }
}
