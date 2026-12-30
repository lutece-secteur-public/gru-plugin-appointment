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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentResponseHome;
import fr.paris.lutece.plugins.appointment.service.AppointmentResourceIdService;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFilterDTO;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;

/**
 * The pages and actions of the appointments of a form check the form of the appointment designated by id, the workgroup of the form, and
 * the number of consecutive slots asked for
 */
public class AppointmentObjectAccessTest extends AbstractBackOfficeAccessTest
{
    private static final String PARAMETER_ID_FORM = "id_form";
    private static final String PARAMETER_ID_APPOINTMENT = "id_appointment";
    private static final int ID_RESPONSE_UNLINKED = 987654321;
    private static final int ID_RESPONSE_LINKED = 987654322;

    /**
     * The search of the list cannot point the filter at another form (idForm is a property of the filter, any spelling is populated)
     */
    @Test
    public void testSearchKeepsTheCheckedForm( ) throws Exception
    {
        int nIdFormAllowed = createForm( "Allowed form", null );
        int nIdFormOther = createForm( "Other form", null );
        grant( nIdFormAllowed, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdFormAllowed ) );
        request.addParameter( "Search", "1" );
        // id__form is read as idForm by populate, after id_form in the parameters of the mock request
        request.addParameter( "id__form", String.valueOf( nIdFormOther ) );
        AppointmentJspBean instance = bean( AppointmentJspBean.class, request );
        writeField( instance, AppointmentJspBean.class, "_filter", null );

        assertAllowed( ( ) -> instance.getManageAppointments( request ) );

        AppointmentFilterDTO filter = (AppointmentFilterDTO) readField( instance, AppointmentJspBean.class, "_filter" );
        assertEquals( nIdFormAllowed, filter.getIdForm( ) );
    }

    /**
     * The list needs the permission to view the appointments. Without it, a user who can view the form goes back to its calendar, on the day of
     * the slot, and nothing of the list is prepared.
     */
    @Test
    public void testListGoesBackToTheCalendar( ) throws Exception
    {
        int nIdForm = createForm( "Form without its list", null );
        grant( nIdForm, AppointmentResourceIdService.PERMISSION_VIEW_FORM );
        for ( String strStart : new String [ ] {
                "2026-11-10T09:00", "not a date", null
        } )
        {
            MockHttpServletRequest request = request( ROLE );
            request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
            if ( strStart != null )
            {
                request.addParameter( "starting_date_time", strStart );
            }
            AppointmentJspBean instance = bean( AppointmentJspBean.class, request );
            writeField( instance, AppointmentJspBean.class, "_filter", null );

            instance.getManageAppointments( request );

            String strLocation = redirectLocation( instance );
            assertTrue( strLocation.contains( "view=viewCalendarManageAppointment" ), strLocation );
            assertTrue( strLocation.contains( "id_form=" + nIdForm ), strLocation );
            assertEquals( "2026-11-10T09:00".equals( strStart ), strLocation.contains( "date_of_display=2026-11-10" ), strLocation );
            assertNull( readField( instance, AppointmentJspBean.class, "_filter" ), "nothing of the list is prepared" );
        }
    }

    /**
     * The list is refused without any permission on the form, and outside its workgroup
     */
    @Test
    public void testListIsRefused( ) throws Exception
    {
        int nIdFormWithoutPermission = createForm( "Form without permission", null );
        int nIdFormOtherWorkgroup = createForm( "Form of another workgroup", WORKGROUP_OTHER );
        grant( nIdFormOtherWorkgroup, AppointmentResourceIdService.PERMISSION_VIEW_FORM, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        for ( int nIdForm : new int [ ] {
                nIdFormWithoutPermission, nIdFormOtherWorkgroup
        } )
        {
            MockHttpServletRequest request = request( ROLE );
            request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
            AppointmentJspBean instance = bean( AppointmentJspBean.class, request );

            assertRefused( ( ) -> instance.getManageAppointments( request ) );
        }
    }

    /**
     * The calendar used to move an appointment refuses an appointment of another form
     */
    @Test
    public void testCalendarRefusesAnAppointmentOfAnotherForm( ) throws Exception
    {
        int nIdFormAllowed = createForm( "Allowed form", null );
        int nIdFormOther = createForm( "Other form", null );
        int nIdAppointment = createAppointment( nIdFormOther );
        grant( nIdFormAllowed, AppointmentResourceIdService.PERMISSION_VIEW_FORM, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdFormAllowed ) );
        request.addParameter( PARAMETER_ID_APPOINTMENT, String.valueOf( nIdAppointment ) );
        AppointmentJspBean instance = bean( AppointmentJspBean.class, request );

        assertRefused( ( ) -> instance.getViewCalendarManageAppointments( request ) );
    }

    /**
     * Moving an appointment of the form itself is still allowed
     */
    @Test
    public void testCalendarAllowsAnAppointmentOfTheForm( ) throws Exception
    {
        int nIdForm = createForm( "Allowed form", null );
        int nIdAppointment = createAppointment( nIdForm );
        grant( nIdForm, AppointmentResourceIdService.PERMISSION_VIEW_FORM, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        request.addParameter( PARAMETER_ID_APPOINTMENT, String.valueOf( nIdAppointment ) );
        AppointmentJspBean instance = bean( AppointmentJspBean.class, request );

        assertAllowed( ( ) -> instance.getViewCalendarManageAppointments( request ) );
    }

    /**
     * A workflow action (form or processing) needs the permission on the form of the appointment
     */
    @Test
    public void testWorkflowActionOnAnAppointmentOfAnotherForm( ) throws Exception
    {
        int nIdFormAllowed = createForm( "Allowed form", null );
        int nIdFormOther = createForm( "Other form", null );
        int nIdAppointment = createAppointment( nIdFormOther );
        grant( nIdFormAllowed, AppointmentResourceIdService.PERMISSION_VIEW_FORM, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT,
                AppointmentResourceIdService.PERMISSION_CHANGE_APPOINTMENT_STATUS );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdFormAllowed ) );
        request.addParameter( PARAMETER_ID_APPOINTMENT, String.valueOf( nIdAppointment ) );
        request.addParameter( "id_action", "1" );
        AppointmentJspBean instance = bean( AppointmentJspBean.class, request );

        assertRefused( ( ) -> instance.getWorkflowActionForm( request ) );
        assertRefused( ( ) -> instance.doProcessWorkflowAction( request ) );
    }

    /**
     * The status of an appointment of a form of another workgroup cannot be changed, even with every permission
     */
    @Test
    public void testChangeStatusInAnotherWorkgroup( ) throws Exception
    {
        int nIdForm = createForm( "Workgroup form", WORKGROUP_OTHER );
        int nIdAppointment = createAppointment( nIdForm );
        MockHttpServletRequest request = request( ROLE_SUPER_ADMIN );
        request.addParameter( PARAMETER_ID_APPOINTMENT, String.valueOf( nIdAppointment ) );
        request.addParameter( "status_cancelled", "true" );
        AppointmentJspBean instance = bean( AppointmentJspBean.class, request );

        assertRefused( ( ) -> instance.doChangeAppointmentStatus( request ) );
        assertFalse( AppointmentService.findAppointmentById( nIdAppointment ).getIsCancelled( ), "the appointment must not be cancelled" );
    }

    /**
     * The export of the appointments of a form of another workgroup is refused, even with every permission
     */
    @Test
    public void testExportInAnotherWorkgroup( ) throws Exception
    {
        int nIdForm = createForm( "Workgroup form", WORKGROUP_OTHER );
        MockHttpServletRequest request = request( ROLE_SUPER_ADMIN );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        AppointmentJspBean instance = bean( AppointmentJspBean.class, request );

        assertRefused( ( ) -> instance.doExportAppointments( request ) );
    }

    /**
     * The file of a response is downloaded only through an appointment of a form the user is allowed on
     */
    @Test
    public void testDownloadFileOfAResponse( ) throws Exception
    {
        int nIdFormAllowed = createForm( "Allowed form", null );
        int nIdFormOther = createForm( "Other form", null );
        int nIdAppointment = createAppointment( nIdFormOther );
        grant( nIdFormAllowed, AppointmentResourceIdService.PERMISSION_VIEW_FORM, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        AppointmentResponseHome.insertAppointmentResponse( nIdAppointment, ID_RESPONSE_LINKED );
        try
        {
            MockHttpServletRequest requestUnlinked = request( ROLE );
            requestUnlinked.addParameter( "idResponse", String.valueOf( ID_RESPONSE_UNLINKED ) );
            AppointmentJspBean instance = bean( AppointmentJspBean.class, requestUnlinked );
            assertRefused( ( ) -> instance.getDownloadFile( requestUnlinked ) );

            MockHttpServletRequest requestOther = request( ROLE );
            requestOther.addParameter( "idResponse", String.valueOf( ID_RESPONSE_LINKED ) );
            AppointmentJspBean instanceOther = bean( AppointmentJspBean.class, requestOther );
            assertRefused( ( ) -> instanceOther.getDownloadFile( requestOther ) );
        }
        finally
        {
            AppointmentResponseHome.removeResponsesById( ID_RESPONSE_LINKED );
        }
    }

    /**
     * A number of consecutive slots out of 1..max of the form is refused without error page and is not kept in the session
     */
    @Test
    public void testCreateAppointmentWithANegativeNumberOfSlots( ) throws Exception
    {
        int nIdForm = createForm( "Allowed form", null );
        grant( nIdForm, AppointmentResourceIdService.PERMISSION_VIEW_FORM, AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        request.addParameter( "starting_date_time", LocalDate.now( ).plusDays( 1 ).atTime( LocalTime.of( 10, 0 ) ).toString( ) );
        request.addParameter( "nbPlacesToTake", "-1" );
        AppointmentJspBean instance = bean( AppointmentJspBean.class, request );

        assertDoesNotThrow( ( ) -> instance.getViewCreateAppointment( request ) );
        assertEquals( 0, readField( instance, AppointmentJspBean.class, "_nNbPlacesToTake" ) );
    }

    /**
     * The bounds of the number of consecutive slots
     */
    @Test
    public void testParseNbPlacesToTake( )
    {
        assertEquals( -1, AppointmentJspBean.parseNbPlacesToTake( "-1", 3 ) );
        assertEquals( -1, AppointmentJspBean.parseNbPlacesToTake( "0", 3 ) );
        assertEquals( -1, AppointmentJspBean.parseNbPlacesToTake( "4", 3 ) );
        assertEquals( -1, AppointmentJspBean.parseNbPlacesToTake( "abc", 3 ) );
        assertEquals( -1, AppointmentJspBean.parseNbPlacesToTake( null, 3 ) );
        assertEquals( 3, AppointmentJspBean.parseNbPlacesToTake( "3", 3 ) );
        assertEquals( 1, AppointmentJspBean.parseNbPlacesToTake( "1", 0 ) );
    }
}
