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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentHome;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentSlot;
import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.business.form.FormHome;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHome;
import fr.paris.lutece.plugins.appointment.business.user.User;
import fr.paris.lutece.plugins.appointment.business.user.UserHome;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentEvent;
import fr.paris.lutece.test.LuteceTestCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.ObservesAsync;

/**
 * The notification of an appointment is changed alone, when it still has the expected value and when the appointment is not cancelled. Its actions and
 * its administrator are changed alone too, even when it is cancelled.
 */
public class AppointmentNotificationTest extends LuteceTestCase
{
    private static final int UNKNOWN_ID = -1;
    private static final long NOT_SENT_MILLIS = 700;

    private Form _form;
    private User _user;
    private Slot _slot;
    private Appointment _appointment;

    /**
     * Notes the events received
     */
    @ApplicationScoped
    public static class Recorder
    {
        private static final List<Integer> EVENTS = new CopyOnWriteArrayList<>( );

        public void onAppointment( @ObservesAsync AppointmentEvent event )
        {
            EVENTS.add( event.getIdAppointment( ) );
        }
    }

    @BeforeEach
    public void createAppointment( )
    {
        _form = new Form( );
        _form.setTitle( "notification" );
        _form.setDescription( "notification" );
        _form.setIsActive( true );
        FormHome.create( _form );
        _user = new User( );
        _user.setFirstName( "Jean" );
        _user.setLastName( "Dupont" );
        _user.setEmail( "notification@mdp.fr" );
        UserHome.create( _user );
        LocalDate day = LocalDate.now( ).plusDays( 1 );
        _slot = SlotHome.create( SlotTest.buildSlot( _form.getIdForm( ), day.atTime( 10, 0 ), day.atTime( 10, 30 ), 2, 2, 1, 3, true, true ) );

        AppointmentSlot appointmentSlot = new AppointmentSlot( );
        appointmentSlot.setIdSlot( _slot.getIdSlot( ) );
        appointmentSlot.setNbPlaces( 1 );
        _appointment = new Appointment( );
        _appointment.setReference( "notification-test" );
        _appointment.setNbPlaces( 1 );
        _appointment.setIdActionCancelled( 11 );
        _appointment.setIdActionReported( 12 );
        _appointment.setIdUser( _user.getIdUser( ) );
        _appointment.setListAppointmentSlot( new ArrayList<>( List.of( appointmentSlot ) ) );
        AppointmentHome.create( _appointment );
    }

    @AfterEach
    public void removeAppointment( )
    {
        AppointmentHome.delete( _appointment.getIdAppointment( ) );
        UserHome.delete( _user.getIdUser( ) );
        SlotHome.delete( _slot.getIdSlot( ) );
        FormHome.delete( _form.getIdForm( ) );
    }

    @Test
    public void testOneCallOnlyChangesTheNotification( )
    {
        assertTrue( update( 0, 1 ) );
        assertFalse( update( 0, 1 ), "the notification is no longer 0" );
        assertFalse( update( 2, 3 ), "another value is expected" );
        assertEquals( 1, stored( ).getNotification( ) );
        assertTrue( update( 1, 0 ), "the previous value is given back" );
        assertEquals( 0, stored( ).getNotification( ) );
        assertFalse( AppointmentService.updateNotification( UNKNOWN_ID, 0, 1 ), "unknown appointment" );
    }

    @Test
    public void testCancelledAppointmentIsNotChanged( )
    {
        Appointment cancelled = stored( );
        cancelled.setIsCancelled( true );
        AppointmentService.updateAppointment( cancelled );
        int nRemainingPlaces = SlotHome.findByPrimaryKey( _slot.getIdSlot( ) ).getNbRemainingPlaces( );

        assertFalse( update( 0, 1 ) );
        assertEquals( 0, stored( ).getNotification( ) );
        assertTrue( stored( ).getIsCancelled( ) );
        assertEquals( nRemainingPlaces, SlotHome.findByPrimaryKey( _slot.getIdSlot( ) ).getNbRemainingPlaces( ) );
    }

    @Test
    public void testOtherColumnsAndEvents( ) throws InterruptedException
    {
        assertTrue( update( 0, 2 ) );

        Appointment appointment = stored( );
        assertEquals( 2, appointment.getNotification( ) );
        assertEquals( "notification-test", appointment.getReference( ) );
        assertEquals( 1, appointment.getNbPlaces( ) );
        assertEquals( 11, appointment.getIdActionCancelled( ) );
        assertEquals( 12, appointment.getIdActionReported( ) );
        assertEquals( _user.getIdUser( ), appointment.getIdUser( ) );
        assertFalse( appointment.getIsCancelled( ) );
        assertEquals( 1, appointment.getListAppointmentSlot( ).size( ) );

        Thread.sleep( NOT_SENT_MILLIS );
        assertFalse( Recorder.EVENTS.contains( _appointment.getIdAppointment( ) ), "no event" );
    }

    @Test
    public void testActionsAndAdministratorOfACancelledAppointment( ) throws InterruptedException
    {
        assertTrue( update( 0, 2 ) );
        Appointment cancelled = stored( );
        cancelled.setIsCancelled( true );
        AppointmentHome.update( cancelled );
        int nIdAppointment = _appointment.getIdAppointment( );

        AppointmentService.updateCancelAndReportActions( nIdAppointment, 21, 22 );
        assertColumns( 21, 22, 0 );
        Thread.sleep( NOT_SENT_MILLIS );
        assertEquals( 0, Collections.frequency( Recorder.EVENTS, nIdAppointment ), "no event" );

        AppointmentService.updateCancelAction( nIdAppointment, 31 );
        assertColumns( 31, 22, 0 );
        AppointmentService.updateAdminUser( nIdAppointment, 7 );
        assertColumns( 31, 22, 7 );
        // the same values again: nothing is changed, so no event
        AppointmentService.updateCancelAction( nIdAppointment, 31 );
        AppointmentService.updateAdminUser( nIdAppointment, 7 );
        assertColumns( 31, 22, 7 );
        Thread.sleep( NOT_SENT_MILLIS );
        assertEquals( 2, Collections.frequency( Recorder.EVENTS, nIdAppointment ), "one event for each change" );
    }

    /** The other columns stay those of an appointment cancelled after its second reminder */
    private void assertColumns( int nIdActionCancelled, int nIdActionReported, int nIdAdminUser )
    {
        Appointment appointment = stored( );
        assertEquals( nIdActionCancelled, appointment.getIdActionCancelled( ) );
        assertEquals( nIdActionReported, appointment.getIdActionReported( ) );
        assertEquals( nIdAdminUser, appointment.getIdAdminUser( ) );
        assertTrue( appointment.getIsCancelled( ) );
        assertEquals( 2, appointment.getNotification( ) );
        assertEquals( "notification-test", appointment.getReference( ) );
        assertEquals( 1, appointment.getNbPlaces( ) );
        assertEquals( _user.getIdUser( ), appointment.getIdUser( ) );
        assertEquals( 2, SlotHome.findByPrimaryKey( _slot.getIdSlot( ) ).getNbRemainingPlaces( ), "the places are not taken back" );
    }

    private boolean update( int nOldNotification, int nNewNotification )
    {
        return AppointmentService.updateNotification( _appointment.getIdAppointment( ), nOldNotification, nNewNotification );
    }

    private Appointment stored( )
    {
        return AppointmentService.findAppointmentById( _appointment.getIdAppointment( ) );
    }
}
