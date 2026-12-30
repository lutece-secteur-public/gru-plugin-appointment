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

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jboss.weld.proxy.WeldClientProxy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.function.Executable;

import fr.paris.lutece.plugins.appointment.business.AppointmentTest;
import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.service.FormServiceTest;
import fr.paris.lutece.plugins.appointment.service.SlotService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.portal.business.rbac.RBAC;
import fr.paris.lutece.portal.business.rbac.RBACHome;
import fr.paris.lutece.portal.business.rbac.RBACRole;
import fr.paris.lutece.portal.business.user.AdminUser;
import fr.paris.lutece.portal.service.admin.AccessDeniedException;
import fr.paris.lutece.portal.util.mvc.admin.MVCAdminJspBean;
import fr.paris.lutece.test.AdminUserUtils;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;
import fr.paris.lutece.test.mocks.MockHttpServletResponse;
import jakarta.enterprise.inject.spi.CDI;

/**
 * Fixtures of the access tests of the back office: forms, appointments, permissions given to a role, controllers ready to be called
 */
public abstract class AbstractBackOfficeAccessTest extends LuteceTestCase
{
    protected static final String ROLE = "appointment_bo_access_test";
    protected static final String ROLE_SUPER_ADMIN = "super_admin";
    protected static final String WORKGROUP_OTHER = "appointment_bo_access_test_wg";

    /**
     * The mock response does not keep the address of its redirects
     */
    private static class RedirectResponse extends MockHttpServletResponse
    {
        private String _strLocation;

        @Override
        public void sendRedirect( String strLocation )
        {
            _strLocation = strLocation;
        }
    }

    private final List<Integer> _listIdForm = new ArrayList<>( );
    private final List<Integer> _listIdAppointment = new ArrayList<>( );
    private final List<Integer> _listIdRBAC = new ArrayList<>( );

    @AfterEach
    public void cleanUpFixtures( )
    {
        for ( int nIdAppointment : _listIdAppointment )
        {
            if ( AppointmentService.findAppointmentById( nIdAppointment ) != null )
            {
                AppointmentService.deleteAppointment( nIdAppointment );
            }
        }
        _listIdForm.forEach( FormServiceTest::cleanForm );
        _listIdRBAC.forEach( RBACHome::remove );
        _listIdForm.clear( );
        _listIdAppointment.clear( );
        _listIdRBAC.clear( );
    }

    protected int createForm( String strTitle, String strWorkgroup )
    {
        AppointmentFormDTO appointmentForm = FormServiceTest.buildAppointmentForm( );
        appointmentForm.setTitle( strTitle );
        appointmentForm.setWorkgroup( strWorkgroup );
        int nIdForm = FormService.createAppointmentForm( appointmentForm );
        _listIdForm.add( nIdForm );
        return nIdForm;
    }

    protected Slot createSlot( int nIdForm )
    {
        LocalDateTime start = LocalDate.now( ).plusDays( 1 ).atTime( LocalTime.of( 10, 0 ) );
        return SlotService.saveSlot( SlotTest.buildSlot( nIdForm, start, start.plusMinutes( 30 ), 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );
    }

    protected int createAppointment( int nIdForm ) throws Exception
    {
        Slot slot = createSlot( nIdForm );
        LocalTime start = slot.getStartingDateTime( ).toLocalTime( );
        AppointmentDTO appointmentDTO = AppointmentTest.buildAppointmentDTO( nIdForm, slot, "bo.access@test.fr", "Jean", "Dupont", start,
                start.plusMinutes( 30 ), 1 );
        int nIdAppointment = AppointmentService.saveAppointment( appointmentDTO );
        _listIdAppointment.add( nIdAppointment );
        return nIdAppointment;
    }

    protected void grant( int nIdForm, String... permissions )
    {
        for ( String strPermission : permissions )
        {
            RBAC rbac = new RBAC( );
            rbac.setRoleKey( ROLE );
            rbac.setResourceTypeKey( AppointmentFormDTO.RESOURCE_TYPE );
            rbac.setResourceId( String.valueOf( nIdForm ) );
            rbac.setPermissionKey( strPermission );
            _listIdRBAC.add( RBACHome.create( rbac ).getRBACId( ) );
        }
    }

    protected static MockHttpServletRequest request( String strRole ) throws Exception
    {
        MockHttpServletRequest request = new MockHttpServletRequest( );
        AdminUser user = new AdminUser( );
        Map<String, RBACRole> roles = new HashMap<>( );
        roles.put( strRole, new RBACRole( strRole, strRole ) );
        user.setRoles( roles );
        AdminUserUtils.registerAdminUserWithRight( request, user, AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM );
        return request;
    }

    /**
     * A controller of the session scope, initialised for the request, with a response for its redirects as processController gives it
     */
    protected static <T extends MVCAdminJspBean> T bean( Class<T> beanClass, MockHttpServletRequest request ) throws Exception
    {
        T instance = CDI.current( ).select( beanClass ).get( );
        instance.init( request, AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM );
        Field fieldResponse = MVCAdminJspBean.class.getDeclaredField( "_response" );
        fieldResponse.setAccessible( true );
        fieldResponse.set( contextualInstance( instance ), new RedirectResponse( ) );
        return instance;
    }

    /**
     * The address of the last redirect of a controller given by bean( )
     */
    protected static String redirectLocation( MVCAdminJspBean instance ) throws ReflectiveOperationException
    {
        return ( (RedirectResponse) readField( instance, MVCAdminJspBean.class, "_response" ) )._strLocation;
    }

    /**
     * Read a field of the contextual instance of a controller of the session scope
     */
    protected static Object readField( Object instance, Class<?> declaringClass, String strField ) throws ReflectiveOperationException
    {
        Field field = declaringClass.getDeclaredField( strField );
        field.setAccessible( true );
        return field.get( contextualInstance( instance ) );
    }

    /**
     * Write a field of the contextual instance of a controller of the session scope
     */
    protected static void writeField( Object instance, Class<?> declaringClass, String strField, Object value ) throws ReflectiveOperationException
    {
        Field field = declaringClass.getDeclaredField( strField );
        field.setAccessible( true );
        field.set( contextualInstance( instance ), value );
    }

    private static Object contextualInstance( Object instance )
    {
        return ( instance instanceof WeldClientProxy ) ? ( (WeldClientProxy) instance ).getMetadata( ).getContextualInstance( ) : instance;
    }

    protected static void assertRefused( Executable page )
    {
        assertThrows( AccessDeniedException.class, page );
    }

    /**
     * Run a page allowed to the user: it may fail later on the admin macros, which the tests do not load, never on the access
     */
    protected static void assertAllowed( Executable page )
    {
        try
        {
            page.execute( );
        }
        catch( AccessDeniedException e )
        {
            throw new AssertionError( "refused: " + e.getMessage( ), e );
        }
        catch( Throwable e )
        {
            // the page itself (templates, workflow...) is not what these tests check
        }
    }
}
