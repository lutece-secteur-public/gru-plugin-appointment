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

import java.io.IOException;
import java.lang.reflect.Field;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.jboss.weld.proxy.WeldClientProxy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHold;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHoldHome;
import fr.paris.lutece.plugins.appointment.service.AppointmentUtilities;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.service.FormServiceTest;
import fr.paris.lutece.plugins.appointment.service.SlotService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.portal.business.rbac.RBACRole;
import fr.paris.lutece.portal.business.user.AdminUser;
import fr.paris.lutece.portal.util.mvc.admin.MVCAdminJspBean;
import fr.paris.lutece.test.AdminUserUtils;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;
import fr.paris.lutece.test.mocks.MockHttpServletResponse;
import jakarta.enterprise.inject.spi.CDI;

/**
 * Back office change of the date of an appointment on a slot whose last place is already held by the same session (the slot chosen a
 * second time: double click on the calendar, or back from the recap to the calendar and the same slot clicked again)
 */
public class AppointmentJspBeanChangeDateHeldSlotTest extends LuteceTestCase
{
    private static final String ROLE_SUPER_ADMIN = "super_admin";
    private static final String PARAMETER_ID_FORM = "id_form";
    private static final String PARAMETER_STARTING_DATE_TIME = "starting_date_time";
    private static final String PARAMETER_ENDING_DATE_TIME = "ending_date_time";
    private static final String VIEW_DISPLAY_RECAP_APPOINTMENT = "view=displayRecapAppointment";
    private static final String OTHER_TOKEN = "other-session-token-33196";

    private int _nIdForm = -1;
    private MockHttpServletRequest _request;
    private Slot _slot;

    @AfterEach
    public void cleanUp( )
    {
        if ( _request != null && _slot != null )
        {
            Set<Integer> setHeldSlots = new HashSet<>( );
            setHeldSlots.add( _slot.getIdSlot( ) );
            AppointmentUtilities.releaseSlotsHeldInSession( _request, setHeldSlots );
        }
        SlotHoldHome.deleteByToken( OTHER_TOKEN );
        FormServiceTest.cleanForm( _nIdForm );
    }

    /**
     * The slot held by the session for the appointment is chosen again: the change of date goes on to the recap, it is not refused as
     * full because of the place the session holds itself, and the slot stays held once
     *
     * @throws Exception
     *             if the view fails
     */
    /**
     * The slot is chosen again while another session holds a place on it too: only the hold of the token of this session is given back
     * and taken again, the hold of the other token stays in the holds table
     *
     * @throws Exception
     *             if the view fails
     */
    @Test
    public void testOnlyTheHoldOfTheSessionTokenIsReleased( ) throws Exception
    {
        AppointmentJspBean instance = prepare( 2 );
        AppointmentDTO appointment = new AppointmentDTO( );
        appointment.setIdForm( _nIdForm );
        appointment.setListResponse( new ArrayList<>( ) );
        setField( instance, AppointmentJspBean.class, "_validatedAppointment", appointment );
        // Another session holds one of the two places
        SlotHold otherHold = new SlotHold( );
        otherHold.setIdSlot( _slot.getIdSlot( ) );
        otherHold.setNbPlaces( 1 );
        otherHold.setToken( OTHER_TOKEN );
        otherHold.setExpiresAt( System.currentTimeMillis( ) + 600000L );
        SlotHoldHome.create( otherHold );
        String strToken = AppointmentUtilities.getHoldToken( _request );

        // First choice: the session holds the last place
        RedirectResponse firstResponse = new RedirectResponse( );
        setField( instance, MVCAdminJspBean.class, "_response", firstResponse );
        instance.getViewChangeDateAppointment( _request );
        assertTrue( String.valueOf( firstResponse._strLocation ).contains( VIEW_DISPLAY_RECAP_APPOINTMENT ),
                "the first choice must go on to the recap: " + firstResponse._strLocation );
        assertTrue( SlotHoldHome.hasActiveHold( _slot.getIdSlot( ), strToken, System.currentTimeMillis( ) ) );
        assertEquals( 0, SlotService.findSlotById( _slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );

        // The release gives back the row of the token of the session, and that row only
        AppointmentUtilities.releaseSlotHeldInSession( _request, _slot.getIdSlot( ) );
        assertFalse( SlotHoldHome.hasActiveHold( _slot.getIdSlot( ), strToken, System.currentTimeMillis( ) ),
                "the hold of the token of the session must be removed from the holds table" );
        assertTrue( SlotHoldHome.hasActiveHold( _slot.getIdSlot( ), OTHER_TOKEN, System.currentTimeMillis( ) ),
                "the hold of another token on the same slot must be kept" );
        assertEquals( 1, SlotService.findSlotById( _slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );

        // Hold it again, then the same slot chosen again through the view: recap, held once, the other hold kept
        RedirectResponse holdAgain = new RedirectResponse( );
        setField( instance, MVCAdminJspBean.class, "_response", holdAgain );
        instance.getViewChangeDateAppointment( _request );
        RedirectResponse secondResponse = new RedirectResponse( );
        setField( instance, MVCAdminJspBean.class, "_response", secondResponse );
        instance.getViewChangeDateAppointment( _request );
        assertTrue( String.valueOf( secondResponse._strLocation ).contains( VIEW_DISPLAY_RECAP_APPOINTMENT ),
                "the slot held by the session itself must not be refused as full: " + secondResponse._strLocation );
        assertTrue( SlotHoldHome.hasActiveHold( _slot.getIdSlot( ), strToken, System.currentTimeMillis( ) ) );
        assertTrue( SlotHoldHome.hasActiveHold( _slot.getIdSlot( ), OTHER_TOKEN, System.currentTimeMillis( ) ),
                "the hold of another token on the same slot must be kept" );
        assertEquals( 0, SlotService.findSlotById( _slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ), "the slot must be held once by the session" );
    }

    private AppointmentJspBean prepare( int nCapacity ) throws Exception
    {
        AppointmentFormDTO appointmentForm = FormServiceTest.buildAppointmentForm( );
        appointmentForm.setBoOverbooking( false );
        appointmentForm.setMaxPeoplePerAppointment( 1 );
        _nIdForm = FormService.createAppointmentForm( appointmentForm );
        // At least two days ahead: the form asks for 30 hours before an appointment
        LocalDateTime start = LocalDate.now( ).plusDays( 2 ).with( TemporalAdjusters.next( DayOfWeek.TUESDAY ) ).atTime( LocalTime.of( 10, 0 ) );
        _slot = SlotService.saveSlot( SlotTest.buildSlot( _nIdForm, start, start.plusMinutes( 30 ), nCapacity, nCapacity, 0, nCapacity, Boolean.TRUE, Boolean.TRUE ) );

        _request = new MockHttpServletRequest( );
        AdminUser user = new AdminUser( );
        user.setRoles( Map.of( ROLE_SUPER_ADMIN, new RBACRole( ROLE_SUPER_ADMIN, ROLE_SUPER_ADMIN ) ) );
        AdminUserUtils.registerAdminUserWithRight( _request, user, AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM );
        _request.addParameter( PARAMETER_ID_FORM, String.valueOf( _nIdForm ) );
        _request.addParameter( PARAMETER_STARTING_DATE_TIME, start.toString( ) );
        _request.addParameter( PARAMETER_ENDING_DATE_TIME, start.plusMinutes( 30 ).toString( ) );

        AppointmentJspBean instance = CDI.current( ).select( AppointmentJspBean.class ).get( );
        instance.init( _request, AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM );
        return instance;
    }

    @Test
    public void testSlotHeldBySessionIsChosenAgain( ) throws Exception
    {
        AppointmentFormDTO appointmentForm = FormServiceTest.buildAppointmentForm( );
        appointmentForm.setBoOverbooking( false );
        _nIdForm = FormService.createAppointmentForm( appointmentForm );
        // At least two days ahead: the form asks for 30 hours before an appointment
        LocalDateTime start = LocalDate.now( ).plusDays( 2 ).with( TemporalAdjusters.next( DayOfWeek.TUESDAY ) ).atTime( LocalTime.of( 10, 0 ) );
        _slot = SlotService.saveSlot( SlotTest.buildSlot( _nIdForm, start, start.plusMinutes( 30 ), 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );

        _request = new MockHttpServletRequest( );
        AdminUser user = new AdminUser( );
        user.setRoles( Map.of( ROLE_SUPER_ADMIN, new RBACRole( ROLE_SUPER_ADMIN, ROLE_SUPER_ADMIN ) ) );
        AdminUserUtils.registerAdminUserWithRight( _request, user, AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM );
        _request.addParameter( PARAMETER_ID_FORM, String.valueOf( _nIdForm ) );
        _request.addParameter( PARAMETER_STARTING_DATE_TIME, start.toString( ) );
        _request.addParameter( PARAMETER_ENDING_DATE_TIME, start.plusMinutes( 30 ).toString( ) );

        AppointmentJspBean instance = CDI.current( ).select( AppointmentJspBean.class ).get( );
        instance.init( _request, AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM );
        // The appointment moved, as the calendar opened with id_appointment puts it in the session
        AppointmentDTO appointment = new AppointmentDTO( );
        appointment.setIdForm( _nIdForm );
        appointment.setListResponse( new ArrayList<>( ) );
        setField( instance, AppointmentJspBean.class, "_validatedAppointment", appointment );

        // First choice of the slot: its only place is held by the session
        RedirectResponse firstResponse = new RedirectResponse( );
        setField( instance, MVCAdminJspBean.class, "_response", firstResponse );
        instance.getViewChangeDateAppointment( _request );
        assertTrue( String.valueOf( firstResponse._strLocation ).contains( VIEW_DISPLAY_RECAP_APPOINTMENT ),
                "the first choice must go on to the recap: " + firstResponse._strLocation );
        assertEquals( 0, SlotService.findSlotById( _slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );

        // Same slot chosen again by the same session
        RedirectResponse secondResponse = new RedirectResponse( );
        setField( instance, MVCAdminJspBean.class, "_response", secondResponse );
        instance.getViewChangeDateAppointment( _request );

        assertTrue( String.valueOf( secondResponse._strLocation ).contains( VIEW_DISPLAY_RECAP_APPOINTMENT ),
                "the slot held by the session itself must not be refused as full: " + secondResponse._strLocation );
        assertEquals( 1, appointment.getSlot( ).size( ) );
        assertEquals( _slot.getIdSlot( ), appointment.getSlot( ).get( 0 ).getIdSlot( ) );
        assertTrue( appointment.getNbMaxPotentialBookedSeats( ) > 0, "the appointment must keep the place held on the slot" );
        assertEquals( 0, SlotService.findSlotById( _slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ), "the slot must be held once" );
    }

    private static void setField( AppointmentJspBean instance, Class<?> clazz, String strName, Object value ) throws ReflectiveOperationException
    {
        // The bean is a client proxy of the session scope: write the field of its contextual instance
        Field field = clazz.getDeclaredField( strName );
        field.setAccessible( true );
        field.set( ( (WeldClientProxy) instance ).getMetadata( ).getContextualInstance( ), value );
    }

    /**
     * Response keeping the target of its redirect
     */
    private static final class RedirectResponse extends MockHttpServletResponse
    {
        private String _strLocation;

        @Override
        public void sendRedirect( String strLocation ) throws IOException
        {
            _strLocation = strLocation;
        }
    }
}
