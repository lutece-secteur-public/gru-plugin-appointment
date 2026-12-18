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
import java.util.Map;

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
 * Back office change of the date of an appointment: the agent picks a slot A, goes back to the calendar and picks a slot B. The hold
 * this change of date created on A is given back at once; the holds of the other sessions, and the hold of A another tab of the same
 * session needs, are kept
 */
public class AppointmentJspBeanChangeDatePreviousSlotTest extends LuteceTestCase
{
    private static final String ROLE_SUPER_ADMIN = "super_admin";
    private static final String PARAMETER_ID_FORM = "id_form";
    private static final String PARAMETER_STARTING_DATE_TIME = "starting_date_time";
    private static final String PARAMETER_ENDING_DATE_TIME = "ending_date_time";
    private static final String VIEW_DISPLAY_RECAP_APPOINTMENT = "view=displayRecapAppointment";
    private static final String OTHER_TOKEN = "other-session-token-36230";

    private int _nIdForm = -1;
    private MockHttpServletRequest _request;
    private AppointmentJspBean _instance;
    private AppointmentDTO _appointment;
    private Slot _slotA;
    private Slot _slotB;
    private Slot _slotC;

    @AfterEach
    public void cleanUp( )
    {
        if ( _request != null )
        {
            SlotHoldHome.deleteByToken( AppointmentUtilities.getHoldToken( _request ) );
        }
        SlotHoldHome.deleteByToken( OTHER_TOKEN );
        FormServiceTest.cleanForm( _nIdForm );
    }

    /**
     * Slot A then slot B: this token holds B only, the hold of another session on A is kept
     *
     * @throws Exception
     *             if the view fails
     */
    @Test
    public void testHoldOfThePreviousSlotIsReleased( ) throws Exception
    {
        prepare( );
        // Another session holds one of the two places of A
        SlotHold otherHold = new SlotHold( );
        otherHold.setIdSlot( _slotA.getIdSlot( ) );
        otherHold.setNbPlaces( 1 );
        otherHold.setToken( OTHER_TOKEN );
        otherHold.setExpiresAt( System.currentTimeMillis( ) + 600000L );
        SlotHoldHome.create( otherHold );

        choose( _slotA );
        assertTrue( isHeldByToken( _slotA ) );
        assertEquals( 0, SlotService.findSlotById( _slotA.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );

        choose( _slotB );
        assertTrue( isHeldByToken( _slotB ), "the new slot must be held" );
        assertFalse( isHeldByToken( _slotA ), "the hold of the previous slot created by this change of date must be given back" );
        assertTrue( SlotHoldHome.hasActiveHold( _slotA.getIdSlot( ), OTHER_TOKEN, System.currentTimeMillis( ) ),
                "the hold of another session on the previous slot must be kept" );
        assertEquals( 1, SlotService.findSlotById( _slotA.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );
    }

    /**
     * Another tab of the same session holds A again after the choice of A (booking form opened on A): its hold is kept when the
     * change of date goes on to B
     *
     * @throws Exception
     *             if the view fails
     */
    @Test
    public void testHoldOfAnotherTabTakenAfterTheChoiceIsKept( ) throws Exception
    {
        prepare( );
        choose( _slotA );
        holdFromAnotherTab( _slotA );

        choose( _slotB );
        assertTrue( isHeldByToken( _slotB ), "the new slot must be held" );
        assertTrue( isHeldByToken( _slotA ), "the hold of A taken by another tab must be kept" );
    }

    /**
     * Another tab of the same session held A before the change of date chose it: its hold is kept when the change of date goes on to B
     *
     * @throws Exception
     *             if the view fails
     */
    @Test
    public void testHoldOfAnotherTabTakenBeforeTheChoiceIsKept( ) throws Exception
    {
        prepare( );
        holdFromAnotherTab( _slotA );
        choose( _slotA );

        choose( _slotB );
        assertTrue( isHeldByToken( _slotB ), "the new slot must be held" );
        assertTrue( isHeldByToken( _slotA ), "the hold of A taken by another tab before the change of date must be kept" );
    }

    /**
     * Two changes of date in two tabs of one session, on two appointments: tab 1 moves X to C, tab 2 moves Y to A then to B. The
     * choices of tab 2 give back its own hold of A, never the hold of C created for X
     *
     * @throws Exception
     *             if the view fails
     */
    @Test
    public void testChangeDateOfAnotherAppointmentKeepsItsHold( ) throws Exception
    {
        prepare( );
        AppointmentDTO appointmentX = _appointment;
        appointmentX.setIdAppointment( 900001 );
        AppointmentDTO appointmentY = new AppointmentDTO( );
        appointmentY.setIdAppointment( 900002 );
        appointmentY.setIdForm( _nIdForm );
        appointmentY.setListResponse( new ArrayList<>( ) );

        // Tab 1: X moved to C
        choose( _slotC );
        // Tab 2: Y moved to A, then to B (the session bean holds the appointment of the last tab used)
        setField( AppointmentJspBean.class, "_validatedAppointment", appointmentY );
        choose( _slotA );
        assertTrue( isHeldByToken( _slotC ), "the choice of tab 2 must keep the hold of tab 1" );
        choose( _slotB );
        assertTrue( isHeldByToken( _slotB ), "the new slot of Y must be held" );
        assertFalse( isHeldByToken( _slotA ), "the previous slot of Y must be given back" );
        assertTrue( isHeldByToken( _slotC ), "the hold of C created for the appointment X must be kept" );
    }

    private void prepare( ) throws Exception
    {
        AppointmentFormDTO appointmentForm = FormServiceTest.buildAppointmentForm( );
        appointmentForm.setBoOverbooking( false );
        appointmentForm.setMaxPeoplePerAppointment( 1 );
        _nIdForm = FormService.createAppointmentForm( appointmentForm );
        // At least two days ahead: the form asks for 30 hours before an appointment
        LocalDateTime start = LocalDate.now( ).plusDays( 2 ).with( TemporalAdjusters.next( DayOfWeek.TUESDAY ) ).atTime( LocalTime.of( 10, 0 ) );
        _slotA = SlotService.saveSlot( SlotTest.buildSlot( _nIdForm, start, start.plusMinutes( 30 ), 2, 2, 0, 2, Boolean.TRUE, Boolean.TRUE ) );
        _slotB = SlotService.saveSlot(
                SlotTest.buildSlot( _nIdForm, start.plusMinutes( 30 ), start.plusMinutes( 60 ), 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );
        _slotC = SlotService.saveSlot(
                SlotTest.buildSlot( _nIdForm, start.plusMinutes( 60 ), start.plusMinutes( 90 ), 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );

        _request = new MockHttpServletRequest( );
        AdminUser user = new AdminUser( );
        user.setRoles( Map.of( ROLE_SUPER_ADMIN, new RBACRole( ROLE_SUPER_ADMIN, ROLE_SUPER_ADMIN ) ) );
        AdminUserUtils.registerAdminUserWithRight( _request, user, AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM );
        _request.addParameter( PARAMETER_ID_FORM, String.valueOf( _nIdForm ) );

        _instance = CDI.current( ).select( AppointmentJspBean.class ).get( );
        _instance.init( _request, AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM );
        // The appointment moved, as the calendar opened with id_appointment puts it in the session
        _appointment = new AppointmentDTO( );
        _appointment.setIdForm( _nIdForm );
        _appointment.setListResponse( new ArrayList<>( ) );
        setField( AppointmentJspBean.class, "_validatedAppointment", _appointment );
    }

    /**
     * Choose a slot on the calendar of the change of date: the view goes on to the recap
     */
    private void choose( Slot slot ) throws Exception
    {
        _request.setParameter( PARAMETER_STARTING_DATE_TIME, slot.getStartingDateTime( ).toString( ) );
        _request.setParameter( PARAMETER_ENDING_DATE_TIME, slot.getEndingDateTime( ).toString( ) );
        RedirectResponse response = new RedirectResponse( );
        setField( MVCAdminJspBean.class, "_response", response );
        _instance.getViewChangeDateAppointment( _request );
        assertTrue( String.valueOf( response._strLocation ).contains( VIEW_DISPLAY_RECAP_APPOINTMENT ),
                "the choice of the slot must go on to the recap: " + response._strLocation );
    }

    /**
     * Another tab of the same session (booking form opened on the slot) holds the slot with the token of the session
     */
    private void holdFromAnotherTab( Slot slot )
    {
        assertTrue( AppointmentUtilities.holdSlotInSession( _request, slot.getIdSlot( ), new AppointmentDTO( ), 1 ) );
    }

    private boolean isHeldByToken( Slot slot )
    {
        return SlotHoldHome.hasActiveHold( slot.getIdSlot( ), AppointmentUtilities.getHoldToken( _request ), System.currentTimeMillis( ) );
    }

    private void setField( Class<?> clazz, String strName, Object value ) throws ReflectiveOperationException
    {
        // The bean is a client proxy of the session scope: write the field of its contextual instance
        Field field = clazz.getDeclaredField( strName );
        field.setAccessible( true );
        field.set( ( (WeldClientProxy) _instance ).getMetadata( ).getContextualInstance( ), value );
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
