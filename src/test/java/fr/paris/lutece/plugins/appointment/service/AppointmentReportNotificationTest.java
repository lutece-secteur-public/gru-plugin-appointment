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
package fr.paris.lutece.plugins.appointment.service;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.AppointmentTest;
import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentHome;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHoldDAO;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHome;
import fr.paris.lutece.plugins.appointment.business.user.UserHome;
import fr.paris.lutece.plugins.appointment.exception.SlotFullException;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.portal.service.plugin.Plugin;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;

/**
 * The rank of the last reminder belongs to a date: it goes back to 0 with the change of the date or of the time, in the same transaction
 */
public class AppointmentReportNotificationTest extends LuteceTestCase
{
    private static final int RANK = 1;

    private int _nIdForm;
    private int _nIdAppointment;
    private int _nIdUser;
    private Slot _slot;

    /**
     * The holds of the slots: a failure of the last writing of a report
     */
    @Alternative
    @Priority( 100 )
    @ApplicationScoped
    public static class HoldStore extends SlotHoldDAO
    {
        private static volatile boolean _bFail;

        @Override
        public void deleteByTokenAndIdSlot( String strToken, int nIdSlot, Plugin plugin )
        {
            if ( _bFail )
            {
                throw new IllegalStateException( "database refused" );
            }
            super.deleteByTokenAndIdSlot( strToken, nIdSlot, plugin );
        }
    }

    @BeforeEach
    public void createRemindedAppointment( )
    {
        HoldStore._bFail = false;
        AppointmentFormDTO appointmentForm = FormServiceTest.buildAppointmentForm( );
        appointmentForm.setActiveAuthentication( false );
        _nIdForm = FormService.createAppointmentForm( appointmentForm );
        _slot = createSlot( 10, 3 );
        AppointmentDTO appointment = AppointmentTest.buildAppointmentDTO( _nIdForm, _slot, "report@notification.test", "Report", "Notification",
                _slot.getStartingTime( ), _slot.getEndingTime( ), 1 );
        _nIdAppointment = SlotSafeService.saveAppointment( appointment, null );
        _nIdUser = stored( ).getIdUser( );
        assertTrue( AppointmentService.updateNotification( _nIdAppointment, 0, RANK ) );
    }

    @AfterEach
    public void removeAppointment( )
    {
        HoldStore._bFail = false;
        AppointmentHome.delete( _nIdAppointment );
        UserHome.delete( _nIdUser );
        FormServiceTest.cleanForm( _nIdForm );
    }

    @Test
    public void testReportToAnotherTimeForgetsTheReminder( )
    {
        Slot newSlot = createSlot( 11, 3 );

        report( newSlot, null );

        assertEquals( newSlot.getIdSlot( ), storedIdSlot( ) );
        assertEquals( 0, stored( ).getNotification( ), "no reminder was sent for the new date" );
    }

    @Test
    public void testSameSlotKeepsTheReminder( )
    {
        report( SlotHome.findByPrimaryKey( _slot.getIdSlot( ) ), null );

        assertEquals( _slot.getIdSlot( ), storedIdSlot( ) );
        assertEquals( RANK, stored( ).getNotification( ), "the reminder of this date is already sent" );
    }

    @Test
    public void testRefusedReportKeepsTheReminder( )
    {
        Slot full = createSlot( 11, 0 );

        assertThrows( SlotFullException.class, ( ) -> report( full, null ) );

        assertEquals( _slot.getIdSlot( ), storedIdSlot( ) );
        assertEquals( RANK, stored( ).getNotification( ) );
    }

    @Test
    public void testReportThatFailsAtTheEndKeepsTheDateAndTheReminder( )
    {
        Slot newSlot = createSlot( 11, 3 );
        HoldStore._bFail = true;

        assertThrows( RuntimeException.class, ( ) -> report( newSlot, new MockHttpServletRequest( ) ) );

        assertEquals( _slot.getIdSlot( ), storedIdSlot( ), "same transaction" );
        assertEquals( RANK, stored( ).getNotification( ), "same transaction" );
        assertEquals( 0, SlotHome.findByPrimaryKey( newSlot.getIdSlot( ) ).getNbPlacesTaken( ) );
    }

    private void report( Slot slot, MockHttpServletRequest request )
    {
        AppointmentDTO appointment = AppointmentService.buildAppointmentDTOFromIdAppointment( _nIdAppointment );
        appointment.setSlot( new ArrayList<>( List.of( slot ) ) );
        SlotSafeService.saveAppointment( appointment, request );
    }

    private Appointment stored( )
    {
        return AppointmentService.findAppointmentById( _nIdAppointment );
    }

    private int storedIdSlot( )
    {
        return stored( ).getListAppointmentSlot( ).get( 0 ).getIdSlot( );
    }

    private Slot createSlot( int nHour, int nPlaces )
    {
        LocalDateTime start = LocalDate.now( ).plusDays( 2 ).with( TemporalAdjusters.next( DayOfWeek.TUESDAY ) ).atTime( nHour, 0 );
        return SlotService.saveSlot( SlotTest.buildSlot( _nIdForm, start, start.plusMinutes( 30 ), nPlaces, nPlaces, 0, nPlaces, true, true ) );
    }
}
