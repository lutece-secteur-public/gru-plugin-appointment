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

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.service.AppointmentResourceIdService;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;

/**
 * Permissions of the summary of the appointment kept in the session, and of the download of its files
 */
public class AppointmentJspBeanRecapPermissionTest extends AbstractBackOfficeAccessTest
{
    private static final String OTHER_ROLE = "appointment_bo_access_test_other";

    @AfterEach
    public void cleanUpSession( ) throws Exception
    {
        AppointmentJspBean bean = bean( AppointmentJspBean.class, request( ROLE_SUPER_ADMIN ) );
        writeField( bean, AppointmentJspBean.class, "_validatedAppointment", null );
        writeField( bean, AppointmentJspBean.class, "_appointmentForm", null );
    }

    /**
     * A new appointment is shown to a user who may create one on its form, and refused to another user of the same session
     */
    @Test
    public void testRecapOfANewAppointment( ) throws Exception
    {
        int nIdForm = createForm( "Recap permission", null );
        grant( nIdForm, AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT );
        keepInSession( nIdForm, 0 );

        assertAllowed( ( ) -> recap( ROLE ) );
        assertAllowed( ( ) -> download( ROLE ) );
        assertRefused( ( ) -> recap( OTHER_ROLE ) );
        assertRefused( ( ) -> download( OTHER_ROLE ) );
    }

    /**
     * An existing appointment is shown to a user who may view the appointments of its form, creating them is not enough
     */
    @Test
    public void testRecapOfAnExistingAppointment( ) throws Exception
    {
        int nIdForm = createForm( "Recap permission", null );
        int nIdAppointment = createAppointment( nIdForm );
        keepInSession( nIdForm, nIdAppointment );

        grant( nIdForm, AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT );
        assertRefused( ( ) -> recap( ROLE ) );
        assertRefused( ( ) -> download( ROLE ) );

        grant( nIdForm, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        assertAllowed( ( ) -> recap( ROLE ) );
        assertAllowed( ( ) -> download( ROLE ) );
    }

    /**
     * The workgroup of the form is checked too
     */
    @Test
    public void testRecapOfAFormOfAnotherWorkgroup( ) throws Exception
    {
        int nIdForm = createForm( "Recap permission", WORKGROUP_OTHER );
        grant( nIdForm, AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT );
        keepInSession( nIdForm, 0 );

        assertRefused( ( ) -> recap( ROLE ) );
        assertRefused( ( ) -> download( ROLE ) );
    }

    private void keepInSession( int nIdForm, int nIdAppointment ) throws Exception
    {
        AppointmentDTO appointment = new AppointmentDTO( );
        appointment.setIdForm( nIdForm );
        appointment.setIdAppointment( nIdAppointment );
        appointment.setListResponse( new ArrayList<>( ) );
        Slot slot = createSlot( nIdForm );
        appointment.setSlot( new ArrayList<>( List.of( slot ) ) );

        AppointmentJspBean bean = bean( AppointmentJspBean.class, request( ROLE_SUPER_ADMIN ) );
        writeField( bean, AppointmentJspBean.class, "_validatedAppointment", appointment );
        writeField( bean, AppointmentJspBean.class, "_appointmentForm", FormService.buildAppointmentFormLight( nIdForm ) );
    }

    private static void recap( String strRole ) throws Exception
    {
        MockHttpServletRequest request = request( strRole );
        bean( AppointmentJspBean.class, request ).displayRecapAppointment( request );
    }

    private static void download( String strRole ) throws Exception
    {
        MockHttpServletRequest request = request( strRole );
        request.addParameter( "idResponse", "735" );
        bean( AppointmentJspBean.class, request ).getDownloadFileFromSession( request );
    }
}
