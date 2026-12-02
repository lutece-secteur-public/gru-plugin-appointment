/*
 * Copyright (c) 2002-2026, City of Paris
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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.portlet.AppointmentFormListPortlet;
import fr.paris.lutece.plugins.appointment.business.portlet.AppointmentFormListPortletHome;
import fr.paris.lutece.portal.business.page.Page;
import fr.paris.lutece.portal.business.portlet.Portlet;
import fr.paris.lutece.portal.business.portlet.PortletHome;
import fr.paris.lutece.portal.business.rbac.RBAC;
import fr.paris.lutece.portal.business.rbac.RBACHome;
import fr.paris.lutece.portal.business.rbac.RBACRole;
import fr.paris.lutece.portal.business.user.AdminUser;
import fr.paris.lutece.portal.service.i18n.I18nService;
import fr.paris.lutece.portal.service.message.AdminMessage;
import fr.paris.lutece.portal.service.message.AdminMessageService;
import fr.paris.lutece.portal.service.portal.PortalService;
import fr.paris.lutece.portal.service.security.ISecurityTokenService;
import fr.paris.lutece.portal.web.LocalVariables;
import fr.paris.lutece.portal.web.constants.Messages;
import fr.paris.lutece.test.AdminUserUtils;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;
import fr.paris.lutece.test.mocks.MockHttpServletResponse;
import jakarta.enterprise.inject.spi.CDI;

/**
 * The appointment portlets are created with the CREATE permission on their type and modified with the MANAGE permission, as the portlets
 * of the core
 */
public class AppointmentPortletPermissionTest extends LuteceTestCase
{
    private static final String ROLE = "appointment_portlet_permission_test";
    private static final String RIGHT_ADMIN_SITE = "CORE_ADMIN_SITE";
    private static final String PORTLET_NAME = "AppointmentPortletPermissionTest42";

    private RBAC _rbacPage;
    private AppointmentFormListPortlet _portlet;

    @AfterEach
    public void cleanUp( )
    {
        if ( _rbacPage != null )
        {
            RBACHome.remove( _rbacPage.getRBACId( ) );
            _rbacPage = null;
        }
        if ( _portlet != null )
        {
            AppointmentFormListPortletHome.getInstance( ).remove( _portlet );
            _portlet = null;
        }
        for ( AbstractPortletJspBean bean : new AbstractPortletJspBean [ ] {
                new AppointmentPortletJspBean( ), new AppointmentFormPortletJspBean( ), new AppointmentFormListPortletJspBean( )
        } )
        {
            for ( Portlet portlet : PortletHome.findByType( bean.getPortletTypeId( ) ) )
            {
                if ( PORTLET_NAME.equals( portlet.getName( ) ) )
                {
                    PortletHome.findByPrimaryKey( portlet.getId( ) ).remove( );
                }
            }
        }
        LocalVariables.setLocal( null, null, null );
    }

    /**
     * Without the CREATE permission on the type, neither the creation screen nor the creation of the 3 appointment portlets
     *
     * @throws Exception
     *             if the beans cannot be initialized
     */
    @Test
    public void testCreationNeedsThePermissionOnTheType( ) throws Exception
    {
        grantPageView( );
        for ( AbstractPortletJspBean bean : new AbstractPortletJspBean [ ] {
                new AppointmentPortletJspBean( ), new AppointmentFormPortletJspBean( ), new AppointmentFormListPortletJspBean( )
        } )
        {
            String strType = bean.getPortletTypeId( );
            assertNotNull( strType );

            MockHttpServletRequest requestView = request( );
            requestView.addParameter( "page_id", String.valueOf( PortalService.getRootPageId( ) ) );
            requestView.addParameter( "portlet_type_id", strType );
            bean.init( requestView, RIGHT_ADMIN_SITE );
            String strHtml = bean.getCreate( requestView );
            assertTrue( strHtml.contains( accessDenied( ) ), strType + ": " + strHtml );

            MockHttpServletRequest requestDo = request( );
            requestDo.setMethod( "POST" );
            requestDo.addParameter( "page_id", String.valueOf( PortalService.getRootPageId( ) ) );
            requestDo.addParameter( "portlet_type_id", strType );
            requestDo.addParameter( "portlet_name", PORTLET_NAME );
            requestDo.addParameter( "id_form", "1" );
            requestDo.addParameter( "token", CDI.current( ).select( ISecurityTokenService.class ).get( ).getToken( requestDo,
                    AbstractPortletJspBean.ACTION_CREATE_PORTLET ) );
            bean.init( requestDo, RIGHT_ADMIN_SITE );
            bean.doCreate( requestDo );
            assertAccessDenied( requestDo, strType );
            assertTrue( PortletHome.findByType( strType ).stream( ).noneMatch( p -> PORTLET_NAME.equals( p.getName( ) ) ), strType );
        }
    }

    /**
     * Without the MANAGE permission on the type, neither the modification screen nor the modification of a portlet
     *
     * @throws Exception
     *             if the bean cannot be initialized
     */
    @Test
    public void testModificationNeedsThePermissionOnTheType( ) throws Exception
    {
        grantPageView( );
        _portlet = new AppointmentFormListPortlet( );
        _portlet.setPageId( PortalService.getRootPageId( ) );
        _portlet.setStyleId( 0 );
        _portlet.setColumn( 1 );
        _portlet.setOrder( 1 );
        _portlet.setName( "original name" );
        _portlet.setStatus( Portlet.STATUS_PUBLISHED );
        AppointmentFormListPortletHome.getInstance( ).create( _portlet );
        AppointmentFormListPortletJspBean bean = new AppointmentFormListPortletJspBean( );

        MockHttpServletRequest requestView = request( );
        requestView.addParameter( "portlet_id", String.valueOf( _portlet.getId( ) ) );
        bean.init( requestView, RIGHT_ADMIN_SITE );
        String strHtml = bean.getModify( requestView );
        assertTrue( strHtml.contains( accessDenied( ) ), strHtml );

        MockHttpServletRequest requestDo = request( );
        requestDo.setMethod( "POST" );
        requestDo.addParameter( "portlet_id", String.valueOf( _portlet.getId( ) ) );
        requestDo.addParameter( "page_id", String.valueOf( PortalService.getRootPageId( ) ) );
        requestDo.addParameter( "portlet_name", PORTLET_NAME );
        requestDo.addParameter( "token",
                CDI.current( ).select( ISecurityTokenService.class ).get( ).getToken( requestDo, AbstractPortletJspBean.ACTION_MODIFY_PORTLET ) );
        bean.init( requestDo, RIGHT_ADMIN_SITE );
        bean.doModify( requestDo );
        assertAccessDenied( requestDo, "modify" );
        assertEquals( "original name", PortletHome.findByPrimaryKey( _portlet.getId( ) ).getName( ) );
    }

    private void grantPageView( )
    {
        _rbacPage = new RBAC( );
        _rbacPage.setRoleKey( ROLE );
        _rbacPage.setResourceTypeKey( Page.RESOURCE_TYPE );
        _rbacPage.setResourceId( RBAC.WILDCARD_RESOURCES_ID );
        _rbacPage.setPermissionKey( "VIEW" );
        _rbacPage = RBACHome.create( _rbacPage );
    }

    private static MockHttpServletRequest request( )
    {
        MockHttpServletRequest request = new MockHttpServletRequest( );
        LocalVariables.setLocal( null, request, new MockHttpServletResponse( ) );
        AdminUser user = new AdminUser( );
        Map<String, RBACRole> roles = new HashMap<>( );
        roles.put( ROLE, new RBACRole( ROLE, ROLE ) );
        user.setRoles( roles );
        AdminUserUtils.registerAdminUserWithRight( request, user, RIGHT_ADMIN_SITE );
        return request;
    }

    private static String accessDenied( )
    {
        return I18nService.getLocalizedString( Messages.USER_ACCESS_DENIED, I18nService.getDefaultLocale( ) );
    }

    private static void assertAccessDenied( MockHttpServletRequest request, String strCase )
    {
        AdminMessage message = AdminMessageService.getMessage( request );
        assertNotNull( message, strCase );
        assertEquals( accessDenied( ), message.getText( I18nService.getDefaultLocale( ) ), strCase );
    }
}
