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

import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.business.form.FormHome;
import fr.paris.lutece.plugins.appointment.business.user.User;
import fr.paris.lutece.plugins.appointment.business.user.UserHome;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentWorkflowActionEvent;
import fr.paris.lutece.plugins.workflowcore.business.action.Action;
import fr.paris.lutece.portal.service.security.BasicLuteceUser;
import fr.paris.lutece.portal.service.security.ISecurityTokenService;
import fr.paris.lutece.portal.service.security.LuteceAuthentication;
import fr.paris.lutece.portal.service.security.SecurityTokenService;
import fr.paris.lutece.portal.service.util.AppException;
import fr.paris.lutece.portal.service.workflow.WorkflowService;
import fr.paris.lutece.portal.web.LocalVariables;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;
import fr.paris.lutece.test.mocks.MockHttpServletResponse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.enterprise.inject.Vetoed;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.servlet.http.HttpServletRequest;

/**
 * A workflow action with a task form sends the event of a workflow action once it is done, from the back office and from the front office
 */
public class WorkflowFormActionEventTest extends AbstractBackOfficeAccessTest
{
    private static final int ID_ACTION = 7;
    private static final int ID_WORKFLOW = 3;
    private static final String OWNER = "appointment.workflow.event.owner";
    private static final String ACTION_FRONT = "doProcessWorkflowAction";
    private static final String FIELD_WORKFLOW_SERVICE = "_workflowService";
    private static final long RECEIVED_MILLIS = 5000;
    private static final long NOT_SENT_MILLIS = 700;

    private FormWorkflowService _workflow;
    private int _nIdAppointment;
    private Object _backBefore;
    private Object _frontBefore;

    /**
     * Notes the events received
     */
    @ApplicationScoped
    public static class Recorder
    {
        private static final List<String> EVENTS = new CopyOnWriteArrayList<>( );

        public void onAction( @ObservesAsync AppointmentWorkflowActionEvent event )
        {
            EVENTS.add( event.getIdAppointment( ) + "/" + event.getIdAction( ) );
        }
    }

    /**
     * A workflow whose action has a task form
     */
    @Vetoed
    private static class FormWorkflowService extends WorkflowService
    {
        private String _strError;
        private boolean _bFail;
        private int _nSaved;

        @Override
        public boolean isAvailable( )
        {
            return true;
        }

        @Override
        public Collection<Action> getActions( int nIdResource, String strResourceType, int nIdWorkflow, fr.paris.lutece.api.user.User user )
        {
            Action action = new Action( );
            action.setId( ID_ACTION );
            return List.of( action );
        }

        @Override
        public boolean canProcessAction( int nIdResource, String strResourceType, int nIdAction, Integer nExternalParentId, HttpServletRequest request,
                boolean bIsAutomatic, fr.paris.lutece.api.user.User user )
        {
            return true;
        }

        @Override
        public boolean isDisplayTasksForm( int nIdAction, Locale locale )
        {
            return true;
        }

        @Override
        public String doSaveTasksForm( int nIdResource, String strResourceType, int nIdAction, Integer nExternalParentId, HttpServletRequest request,
                Locale locale, fr.paris.lutece.api.user.User user )
        {
            if ( _bFail )
            {
                throw new AppException( "action refused" );
            }
            if ( _strError == null )
            {
                _nSaved++;
            }
            return _strError;
        }
    }

    @BeforeEach
    public void createOwnedAppointment( ) throws Exception
    {
        _workflow = new FormWorkflowService( );
        _backBefore = null;
        _frontBefore = null;
        int nIdForm = createForm( "workflow event", null );
        _nIdAppointment = createAppointment( nIdForm );
        Form form = FormHome.findByPrimaryKey( nIdForm );
        form.setIdWorkflow( ID_WORKFLOW );
        FormHome.update( form );
        User user = UserHome.findByPrimaryKey( AppointmentService.findAppointmentById( _nIdAppointment ).getIdUser( ) );
        user.setGuid( OWNER );
        UserHome.update( user );
        Recorder.EVENTS.clear( );
    }

    @AfterEach
    public void restoreWorkflow( ) throws Exception
    {
        if ( _backBefore != null )
        {
            writeField( CDI.current( ).select( AppointmentJspBean.class ).get( ), AppointmentJspBean.class, FIELD_WORKFLOW_SERVICE, _backBefore );
        }
        if ( _frontBefore != null )
        {
            writeField( app( ), AppointmentApp.class, FIELD_WORKFLOW_SERVICE, _frontBefore );
        }
        LocalVariables.setLocal( null, null, null );
    }

    @Test
    public void testBackOfficeActionWithAForm( ) throws Exception
    {
        doBackOfficeAction( );

        assertEquals( 1, _workflow._nSaved );
        assertOneEvent( );
    }

    @Test
    public void testFrontOfficeActionWithAForm( ) throws Exception
    {
        doFrontOfficeAction( );

        assertEquals( 1, _workflow._nSaved );
        assertOneEvent( );
    }

    @Test
    public void testNoEventWhenTheFormIsRefused( ) throws Exception
    {
        _workflow._strError = "jsp/admin/AdminMessage.jsp";

        doBackOfficeAction( );
        assertTrue( redirectLocation( CDI.current( ).select( AppointmentJspBean.class ).get( ) ).contains( _workflow._strError ) );
        assertNoEvent( );
    }

    @Test
    public void testNoEventWhenTheActionFails( ) throws Exception
    {
        _workflow._bFail = true;

        doBackOfficeAction( );
        doFrontOfficeAction( );

        assertNoEvent( );
    }

    private void doBackOfficeAction( ) throws Exception
    {
        MockHttpServletRequest request = request( ROLE_SUPER_ADMIN );
        request.addParameter( "id_action", String.valueOf( ID_ACTION ) );
        request.addParameter( "id_appointment", String.valueOf( _nIdAppointment ) );
        AppointmentJspBean instance = bean( AppointmentJspBean.class, request );
        _backBefore = readField( instance, AppointmentJspBean.class, FIELD_WORKFLOW_SERVICE );
        writeField( instance, AppointmentJspBean.class, FIELD_WORKFLOW_SERVICE, _workflow );

        instance.doProcessWorkflowAction( request );
    }

    private void doFrontOfficeAction( ) throws Exception
    {
        _frontBefore = readField( app( ), AppointmentApp.class, FIELD_WORKFLOW_SERVICE );
        writeField( app( ), AppointmentApp.class, FIELD_WORKFLOW_SERVICE, _workflow );
        MockHttpServletRequest request = new MockHttpServletRequest( );
        LocalVariables.setLocal( null, request, new MockHttpServletResponse( ) );
        request.addParameter( "id_action", String.valueOf( ID_ACTION ) );
        request.addParameter( "refAppointment", AppointmentService.findAppointmentById( _nIdAppointment ).getReference( ) );
        request.addParameter( SecurityTokenService.PARAMETER_TOKEN,
                CDI.current( ).select( ISecurityTokenService.class ).get( ).getToken( request, ACTION_FRONT ) );
        request.getSession( true ).setAttribute( "lutece_user", new BasicLuteceUser( OWNER, authentication( ) ) );

        app( ).doProcessWorkflowAction( request );
    }

    private void assertOneEvent( ) throws InterruptedException
    {
        long lEnd = System.currentTimeMillis( ) + RECEIVED_MILLIS;
        while ( Recorder.EVENTS.isEmpty( ) && System.currentTimeMillis( ) < lEnd )
        {
            Thread.sleep( 20 );
        }
        // a second event would come now
        Thread.sleep( NOT_SENT_MILLIS );
        assertEquals( List.of( _nIdAppointment + "/" + ID_ACTION ), Recorder.EVENTS, "one event, once the action is done" );
    }

    private void assertNoEvent( ) throws InterruptedException
    {
        Thread.sleep( NOT_SENT_MILLIS );
        assertEquals( 0, _workflow._nSaved );
        assertEquals( List.of( ), Recorder.EVENTS );
    }

    private static AppointmentApp app( )
    {
        return CDI.current( ).select( AppointmentApp.class ).get( );
    }

    private static LuteceAuthentication authentication( )
    {
        return (LuteceAuthentication) Proxy.newProxyInstance( LuteceAuthentication.class.getClassLoader( ), new Class<?> [ ] {
                LuteceAuthentication.class
        }, ( proxy, method, args ) -> method.getReturnType( ) == boolean.class ? Boolean.FALSE : null );
    }
}
