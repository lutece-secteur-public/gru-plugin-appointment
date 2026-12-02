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
package fr.paris.lutece.plugins.appointment.web;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import org.jboss.weld.proxy.WeldClientProxy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.api.user.User;
import fr.paris.lutece.plugins.appointment.business.AppointmentTest;
import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.service.FormServiceTest;
import fr.paris.lutece.plugins.appointment.service.SlotService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.plugins.workflowcore.business.action.Action;
import fr.paris.lutece.portal.service.message.SiteMessage;
import fr.paris.lutece.portal.service.message.SiteMessageException;
import fr.paris.lutece.portal.service.message.SiteMessageService;
import fr.paris.lutece.portal.service.security.BasicLuteceUser;
import fr.paris.lutece.portal.service.security.ISecurityTokenService;
import fr.paris.lutece.portal.service.security.LuteceAuthentication;
import fr.paris.lutece.portal.service.security.LuteceUser;
import fr.paris.lutece.portal.service.security.SecurityService;
import fr.paris.lutece.portal.service.security.SecurityTokenService;
import fr.paris.lutece.portal.service.security.UserNotSignedException;
import fr.paris.lutece.portal.service.workflow.WorkflowService;
import fr.paris.lutece.portal.web.LocalVariables;
import fr.paris.lutece.portal.web.xpages.XPage;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;
import fr.paris.lutece.test.mocks.MockHttpServletResponse;
import fr.paris.lutece.util.html.exception.LuteceFreemarkerException;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Access controls of the front office of the appointments: back link of the cancellation page, calendar of a form restricted to
 * signed-in users or to a role, workflow actions of the front office
 */
public class AppointmentAppFrontAccessTest extends LuteceTestCase
{
    private static final String PARAMETER_ID_FORM = "id_form";
    private static final String PARAMETER_ID_ACTION = "id_action";
    private static final String PARAMETER_REF_APPOINTMENT = "refAppointment";
    private static final String ACTION_DO_PROCESS_WORKFLOW_ACTION = "doProcessWorkflowAction";
    private static final String ROLE = "appointment_front_access_role";
    private static final String OWNER = "appointment.front.access.owner";
    private static final int ID_ACTION_OFFERED = 7;
    private static final int ID_ACTION_OTHER = 8;
    private static final String ATTRIBUTE_LUTECE_USER = "lutece_user";

    private final List<Integer> _listIdForm = new ArrayList<>( );
    private final List<Integer> _listIdAppointment = new ArrayList<>( );
    private LuteceAuthentication _authenticationBefore;
    private boolean _bEnableBefore;
    private boolean _bAuthenticationChanged;
    private WorkflowService _workflowServiceBefore;

    @AfterEach
    public void cleanUp( ) throws Exception
    {
        if ( _bAuthenticationChanged )
        {
            setStatic( "_authenticationService", _authenticationBefore );
            setStatic( "_bEnable", _bEnableBefore );
            _bAuthenticationChanged = false;
        }
        if ( _workflowServiceBefore != null )
        {
            setAppField( "_workflowService", _workflowServiceBefore );
            _workflowServiceBefore = null;
        }
        _listIdAppointment.forEach( AppointmentService::deleteAppointment );
        _listIdAppointment.clear( );
        _listIdForm.forEach( FormServiceTest::cleanForm );
        _listIdForm.clear( );
        LocalVariables.setLocal( null, null, null );
    }

    // ------------------------------------------------------------------ A01-7

    /**
     * The back link of the cancellation page never leads to another site
     *
     * @throws Exception
     *             if the page cannot be built
     */
    @Test
    public void testCanceledPageKeepsTheBackLinkOnTheSite( ) throws Exception
    {
        int nIdForm = createForm( false, null, 0 );
        MockHttpServletRequest request = newRequest( );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        request.addParameter( "fromMyappointments", "true" );
        request.addParameter( "fromUrl", "http://evil.example/phishing" );

        XPage page = app( ).getAppointmentCanceled( request );

        assertFalse( page.getContent( ), page.getContent( ).contains( "evil.example" ) );
        assertTrue( page.getContent( ), page.getContent( ).contains( "getMyAppointments" ) );
    }

    // ------------------------------------------------------------------ A01-5

    /**
     * The calendar of a form that needs an authentication is not shown to an anonymous visitor
     *
     * @throws Exception
     *             if the authentication cannot be set up
     */
    @Test
    public void testCalendarOfAnAuthenticatedFormNeedsASignedInUser( ) throws Exception
    {
        enableAuthentication( );
        int nIdForm = createForm( true, null, 0 );
        MockHttpServletRequest request = newRequest( );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );

        assertThrows( UserNotSignedException.class, ( ) -> app( ).getViewAppointmentCalendar( request ) );
    }

    /**
     * The calendar of a form restricted to a role is shown only to the users who have this role
     *
     * @throws Exception
     *             if the authentication cannot be set up
     */
    @Test
    public void testCalendarOfARoleFormNeedsTheRole( ) throws Exception
    {
        enableAuthentication( );
        int nIdForm = createForm( true, ROLE, 0 );

        MockHttpServletRequest requestWithoutRole = newRequest( );
        requestWithoutRole.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        signIn( requestWithoutRole, "appointment.front.access.norole" );
        assertThrows( SiteMessageException.class, ( ) -> app( ).getViewAppointmentCalendar( requestWithoutRole ) );

        MockHttpServletRequest requestWithRole = newRequest( );
        requestWithRole.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        signIn( requestWithRole, "appointment.front.access.role", ROLE );
        try
        {
            app( ).getViewAppointmentCalendar( requestWithRole );
        }
        catch( LuteceFreemarkerException e )
        {
            // the test form has no calendar template file: the access checks are made before the page is rendered
        }
    }

    // ------------------------------------------------------------------ A01-6

    /**
     * An anonymous visitor cannot open the workflow action form of an appointment, nor run the action
     *
     * @throws Exception
     *             if the fixtures cannot be created
     */
    @Test
    public void testWorkflowActionOfAnAnonymousVisitorIsRefused( ) throws Exception
    {
        int nIdForm = createForm( false, null, 0 );
        String strReference = createAppointment( nIdForm, OWNER );

        MockHttpServletRequest request = actionRequest( strReference, ID_ACTION_OFFERED );
        assertAccessDenied( request, ( ) -> app( ).getWorkflowActionForm( request ) );

        MockHttpServletRequest requestDo = actionRequest( strReference, ID_ACTION_OFFERED );
        requestDo.setMethod( "POST" );
        requestDo.addParameter( SecurityTokenService.PARAMETER_TOKEN, tokenService( ).getToken( requestDo, ACTION_DO_PROCESS_WORKFLOW_ACTION ) );
        assertAccessDenied( requestDo, ( ) -> app( ).doProcessWorkflowAction( requestDo ) );
    }

    /**
     * The owner of an appointment runs only the actions its workflow offers in the current state: not an action of a form without workflow,
     * not another action
     *
     * @throws Exception
     *             if the fixtures cannot be created
     */
    @Test
    public void testWorkflowActionMustBeOfferedToTheOwner( ) throws Exception
    {
        stubWorkflowService( );
        int nIdFormWithoutWorkflow = createForm( false, null, 0 );
        String strReferenceWithoutWorkflow = createAppointment( nIdFormWithoutWorkflow, OWNER );
        MockHttpServletRequest requestNoWorkflow = actionRequest( strReferenceWithoutWorkflow, ID_ACTION_OFFERED );
        signIn( requestNoWorkflow, OWNER );
        assertAccessDenied( requestNoWorkflow, ( ) -> app( ).getWorkflowActionForm( requestNoWorkflow ) );

        int nIdForm = createForm( false, null, 3 );
        String strReference = createAppointment( nIdForm, OWNER );
        MockHttpServletRequest requestOtherAction = actionRequest( strReference, ID_ACTION_OTHER );
        signIn( requestOtherAction, OWNER );
        assertAccessDenied( requestOtherAction, ( ) -> app( ).getWorkflowActionForm( requestOtherAction ) );

        MockHttpServletRequest requestOtherUser = actionRequest( strReference, ID_ACTION_OFFERED );
        signIn( requestOtherUser, "appointment.front.access.other" );
        assertAccessDenied( requestOtherUser, ( ) -> app( ).getWorkflowActionForm( requestOtherUser ) );

        // the action offered to the owner: its confirmation, which posts a token of the action
        MockHttpServletRequest request = actionRequest( strReference, ID_ACTION_OFFERED );
        signIn( request, OWNER );
        assertThrows( SiteMessageException.class, ( ) -> app( ).getWorkflowActionForm( request ) );
        SiteMessage message = SiteMessageService.getMessage( request );
        assertEquals( SiteMessage.TYPE_CONFIRMATION, message.getType( ) );
        assertTrue( message.getUrl( ).contains( "action=" + ACTION_DO_PROCESS_WORKFLOW_ACTION ), message.getUrl( ) );
        assertNotNull( message.getRequestParameters( ).get( SecurityTokenService.PARAMETER_TOKEN ) );
    }

    // ------------------------------------------------------------------ helpers

    private static void assertAccessDenied( MockHttpServletRequest request, org.junit.jupiter.api.function.Executable executable )
    {
        assertThrows( SiteMessageException.class, executable );
        SiteMessage message = SiteMessageService.getMessage( request );
        assertNotNull( message );
        assertEquals( SiteMessage.TYPE_STOP, message.getType( ), "the action must be refused, not confirmed" );
    }

    private int createForm( boolean bAuthentication, String strRole, int nIdWorkflow )
    {
        AppointmentFormDTO appointmentForm = FormServiceTest.buildAppointmentForm( );
        appointmentForm.setActiveAuthentication( bAuthentication );
        if ( strRole != null )
        {
            appointmentForm.setRole( strRole );
        }
        appointmentForm.setIdWorkflow( nIdWorkflow );
        int nIdForm = FormService.createAppointmentForm( appointmentForm );
        _listIdForm.add( nIdForm );
        return nIdForm;
    }

    private String createAppointment( int nIdForm, String strGuid ) throws Exception
    {
        LocalDateTime start = LocalDate.now( ).plusDays( 2 ).atTime( LocalTime.of( 10, 0 ) );
        Slot slot = SlotService.saveSlot( SlotTest.buildSlot( nIdForm, start, start.plusMinutes( 30 ), 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );
        AppointmentDTO appointmentDTO = AppointmentTest.buildAppointmentDTO( nIdForm, slot, "front.access@test.fr", "Jean", "Dupont",
                start.toLocalTime( ), start.toLocalTime( ).plusMinutes( 30 ), 1 );
        appointmentDTO.setGuid( strGuid );
        int nIdAppointment = AppointmentService.saveAppointment( appointmentDTO );
        _listIdAppointment.add( nIdAppointment );
        return AppointmentService.findAppointmentById( nIdAppointment ).getReference( );
    }

    private static MockHttpServletRequest newRequest( )
    {
        MockHttpServletRequest request = new MockHttpServletRequest( );
        LocalVariables.setLocal( null, request, new MockHttpServletResponse( ) );
        return request;
    }

    private static MockHttpServletRequest actionRequest( String strReference, int nIdAction )
    {
        MockHttpServletRequest request = newRequest( );
        request.addParameter( PARAMETER_ID_ACTION, String.valueOf( nIdAction ) );
        request.addParameter( PARAMETER_REF_APPOINTMENT, strReference );
        return request;
    }

    private static void signIn( HttpServletRequest request, String strName, String... roles )
    {
        LuteceUser user = new BasicLuteceUser( strName, newAuthentication( ) );
        user.setRoles( Arrays.asList( roles ) );
        request.getSession( true ).setAttribute( ATTRIBUTE_LUTECE_USER, user );
    }

    private void enableAuthentication( ) throws ReflectiveOperationException
    {
        _authenticationBefore = (LuteceAuthentication) getStatic( "_authenticationService" );
        _bEnableBefore = (Boolean) getStatic( "_bEnable" );
        _bAuthenticationChanged = true;
        LuteceAuthentication authentication = newAuthentication( );
        setStatic( "_authenticationService", authentication );
        setStatic( "_bEnable", Boolean.TRUE );
    }

    private static LuteceAuthentication newAuthentication( )
    {
        return (LuteceAuthentication) Proxy.newProxyInstance( LuteceAuthentication.class.getClassLoader( ),
                new Class<?> [ ] {
                        LuteceAuthentication.class
                }, ( proxy, method, args ) -> {
                    switch( method.getName( ) )
                    {
                        case "isUserInRole":
                            String [ ] roles = ( (LuteceUser) args [0] ).getRoles( );
                            return roles != null && Arrays.asList( roles ).contains( args [2] );
                        case "isExternalAuthentication":
                        case "isDelegatedAuthentication":
                        case "isMultiAuthenticationSupported":
                        case "isUsersListAvailable":
                        case "findResetPassword":
                            return Boolean.FALSE;
                        case "hashCode":
                            return System.identityHashCode( proxy );
                        case "equals":
                            return proxy == args [0];
                        case "toString":
                        case "getName":
                        case "getAuthServiceName":
                            return "appointment front access test authentication";
                        default:
                            return null;
                    }
                } );
    }

    private void stubWorkflowService( ) throws ReflectiveOperationException
    {
        _workflowServiceBefore = (WorkflowService) getAppField( "_workflowService" );
        WorkflowService stub = new WorkflowService( )
        {
            @Override
            public boolean isAvailable( )
            {
                return true;
            }

            @Override
            public Collection<Action> getActions( int nIdResource, String strResourceType, int nIdWorkflow, User user )
            {
                Action action = new Action( );
                action.setId( ID_ACTION_OFFERED );
                return new ArrayList<>( List.of( action ) );
            }

            @Override
            public boolean canProcessAction( int nIdResource, String strResourceType, int nIdAction, Integer nExternalParentId,
                    HttpServletRequest request, boolean bIsAutomatic, User user )
            {
                return true;
            }

            @Override
            public boolean isDisplayTasksForm( int nIdAction, Locale locale )
            {
                return false;
            }
        };
        setAppField( "_workflowService", stub );
    }

    private static AppointmentApp app( )
    {
        return CDI.current( ).select( AppointmentApp.class ).get( );
    }

    private static ISecurityTokenService tokenService( )
    {
        return CDI.current( ).select( ISecurityTokenService.class ).get( );
    }

    private static Object getAppField( String strField ) throws ReflectiveOperationException
    {
        Field field = AppointmentApp.class.getDeclaredField( strField );
        field.setAccessible( true );
        return field.get( ( (WeldClientProxy) app( ) ).getMetadata( ).getContextualInstance( ) );
    }

    private static void setAppField( String strField, Object value ) throws ReflectiveOperationException
    {
        Field field = AppointmentApp.class.getDeclaredField( strField );
        field.setAccessible( true );
        field.set( ( (WeldClientProxy) app( ) ).getMetadata( ).getContextualInstance( ), value );
    }

    private static Object getStatic( String strField ) throws ReflectiveOperationException
    {
        Field field = SecurityService.class.getDeclaredField( strField );
        field.setAccessible( true );
        return field.get( null );
    }

    private static void setStatic( String strField, Object value ) throws ReflectiveOperationException
    {
        Field field = SecurityService.class.getDeclaredField( strField );
        field.setAccessible( true );
        field.set( null, value );
    }
}
