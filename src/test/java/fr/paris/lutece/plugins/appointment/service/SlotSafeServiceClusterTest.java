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
package fr.paris.lutece.plugins.appointment.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.AppointmentTest;
import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentHome;
import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.business.form.FormHome;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHold;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHoldHome;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHome;
import fr.paris.lutece.plugins.appointment.business.user.User;
import fr.paris.lutece.plugins.appointment.business.user.UserHome;
import fr.paris.lutece.plugins.appointment.exception.SlotFullException;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.portal.service.util.AppException;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;

/**
 * Places of the slots shared by several instances (LUT-32854): guarded updates of the counters, holds in the database, potential remaining
 * places computed when the slots are read, booking resumed on the validated post. HSQLDB does not lock rows on SELECT ... FOR UPDATE: these
 * tests prove the guards of the updates, not the serialisation of the holds (proved on MariaDB and PostgreSQL by the e2e bench).
 */
public class SlotSafeServiceClusterTest extends LuteceTestCase
{
    private static final long ONE_HOUR = 3_600_000L;

    private int _nIdForm = -1;
    private final List<AppointmentDTO> _listAppointment = new ArrayList<>( );
    private final List<String> _listToken = new ArrayList<>( );

    @AfterEach
    public void cleanUp( )
    {
        for ( AppointmentDTO appointment : _listAppointment )
        {
            if ( appointment.getIdAppointment( ) != 0 )
            {
                AppointmentHome.delete( appointment.getIdAppointment( ) );
            }
            User user = UserHome.findByFirstNameLastNameAndEmail( appointment.getFirstName( ), appointment.getLastName( ), appointment.getEmail( ) );
            if ( user != null )
            {
                UserHome.delete( user.getIdUser( ) );
            }
        }
        _listAppointment.clear( );
        _listToken.forEach( SlotHoldHome::deleteByToken );
        _listToken.clear( );
        FormServiceTest.cleanForm( _nIdForm );
        _nIdForm = -1;
    }

    /**
     * The guarded booking of the DAO: the second booking of the last place changes no row
     */
    @Test
    public void testBookPlacesGuard( )
    {
        Slot slot = createSlot( 10, 1 );
        long lNow = System.currentTimeMillis( );
        assertTrue( "the first booking takes the place", SlotHome.bookPlaces( slot.getIdSlot( ), 1, false, null, lNow ) );
        assertFalse( "the second booking changes no row", SlotHome.bookPlaces( slot.getIdSlot( ), 1, false, null, lNow ) );
        Slot slotRead = SlotHome.findByPrimaryKey( slot.getIdSlot( ) );
        assertEquals( 0, slotRead.getNbRemainingPlaces( ) );
        assertEquals( 1, slotRead.getNbPlacesTaken( ) );

        // the overbooking books without guard, the release gives the places back from the capacity
        assertTrue( SlotHome.bookPlaces( slot.getIdSlot( ), 1, true, null, lNow ) );
        slotRead = SlotHome.findByPrimaryKey( slot.getIdSlot( ) );
        assertEquals( -1, slotRead.getNbRemainingPlaces( ) );
        assertEquals( 2, slotRead.getNbPlacesTaken( ) );
        SlotSafeService.releasePlaces( slot.getIdSlot( ), 2 );
        slotRead = SlotHome.findByPrimaryKey( slot.getIdSlot( ) );
        assertEquals( 1, slotRead.getNbRemainingPlaces( ) );
        assertEquals( 0, slotRead.getNbPlacesTaken( ) );
    }

    /**
     * The update of a slot read before a booking does not write its stale counters back: the remaining places follow the capacity, the
     * places taken are kept
     */
    @Test
    public void testUpdateDoesNotOverwriteTheCounters( )
    {
        Slot slot = createSlot( 10, 2 );
        Slot slotStale = SlotHome.findByPrimaryKey( slot.getIdSlot( ) );
        assertTrue( SlotHome.bookPlaces( slot.getIdSlot( ), 1, false, null, System.currentTimeMillis( ) ) );

        slotStale.setMaxCapacity( 3 );
        SlotSafeService.updateSlot( slotStale );
        Slot slotRead = SlotHome.findByPrimaryKey( slot.getIdSlot( ) );
        assertEquals( 3, slotRead.getMaxCapacity( ) );
        assertEquals( "1 remaining + 1 opened", 2, slotRead.getNbRemainingPlaces( ) );
        assertEquals( "the booking is kept", 1, slotRead.getNbPlacesTaken( ) );
    }

    /**
     * The potential remaining places count the holds still running only: an expired hold gives its places back at once, the daemon only
     * deletes its row
     */
    @Test
    public void testPotentialRemainingPlacesIgnoreExpiredHolds( )
    {
        Slot slot = createSlot( 10, 3 );
        long lNow = System.currentTimeMillis( );
        hold( slot, "token-active", 1, lNow + ONE_HOUR );
        hold( slot, "token-expired", 1, lNow - 1 );
        assertEquals( "only the running hold counts", 2, SlotHome.findByPrimaryKey( slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );
        assertEquals( 3, SlotHome.findByPrimaryKey( slot.getIdSlot( ) ).getNbRemainingPlaces( ) );

        assertTrue( SlotSafeService.purgeExpiredHolds( ) >= 1 );
        assertEquals( 2, SlotHome.findByPrimaryKey( slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );
        assertFalse( SlotHoldHome.hasActiveHold( slot.getIdSlot( ), "token-expired", lNow - 2 ) );
        assertTrue( SlotHoldHome.hasActiveHold( slot.getIdSlot( ), "token-active", lNow ) );
    }

    /**
     * A place held by another session is not taken by a booking; the session holding it books it
     */
    @Test
    public void testPlaceHeldByAnotherSessionIsNotBooked( )
    {
        Slot slot = createSlot( 10, 1 );
        MockHttpServletRequest holder = new MockHttpServletRequest( );
        hold( slot, token( holder ), 1, System.currentTimeMillis( ) + ONE_HOUR );

        MockHttpServletRequest other = new MockHttpServletRequest( );
        AppointmentDTO appointmentOther = appointment( slot, "other" );
        assertThrows( SlotFullException.class, ( ) -> SlotSafeService.saveAppointment( appointmentOther, other ) );
        assertEquals( 0, SlotHome.findByPrimaryKey( slot.getIdSlot( ) ).getNbPlacesTaken( ) );

        AppointmentDTO appointmentHolder = appointment( slot, "holder" );
        assertTrue( SlotSafeService.saveAppointment( appointmentHolder, holder ) > 0 );
        Slot slotRead = SlotHome.findByPrimaryKey( slot.getIdSlot( ) );
        assertEquals( 1, slotRead.getNbPlacesTaken( ) );
        assertEquals( 0, slotRead.getNbRemainingPlaces( ) );
        assertFalse( "the hold is turned into the appointment", SlotHoldHome.hasActiveHold( slot.getIdSlot( ), token( holder ), System.currentTimeMillis( ) ) );
        assertEquals( 0, slotRead.getNbPotentialRemainingPlaces( ) );
    }

    /**
     * The validated post of a session whose hold has expired books the place when it is still free (LUT-35906), and is refused when
     * another session holds it now
     */
    @Test
    public void testBookingResumedAfterTheHoldExpired( )
    {
        Slot slot = createSlot( 10, 1 );
        MockHttpServletRequest late = new MockHttpServletRequest( );
        hold( slot, token( late ), 1, System.currentTimeMillis( ) - 1 );

        // another session holds the free place now: the late post is refused
        MockHttpServletRequest other = new MockHttpServletRequest( );
        hold( slot, token( other ), 1, System.currentTimeMillis( ) + ONE_HOUR );
        assertThrows( SlotFullException.class, ( ) -> SlotSafeService.saveAppointment( appointment( slot, "late1" ), late ) );

        // the other session gives the place back: the late post books it
        SlotSafeService.releaseHold( token( other ), null );
        assertTrue( SlotSafeService.saveAppointment( appointment( slot, "late2" ), late ) > 0 );
        assertEquals( 1, SlotHome.findByPrimaryKey( slot.getIdSlot( ) ).getNbPlacesTaken( ) );
    }

    /**
     * Ten bookings at the same time of the last place of a slot: one is saved, the others are refused, the counters stay coherent
     */
    @Test
    public void testConcurrentBookingsOfTheLastPlace( ) throws Exception
    {
        Slot slot = createSlot( 10, 1 );
        int nThreads = 10;
        CountDownLatch start = new CountDownLatch( 1 );
        AtomicInteger nSaved = new AtomicInteger( );
        AtomicInteger nRefused = new AtomicInteger( );
        List<Throwable> listOther = new ArrayList<>( );
        List<Callable<Void>> listTasks = new ArrayList<>( );
        for ( int i = 0; i < nThreads; i++ )
        {
            AppointmentDTO appointment = appointment( slot, "concurrent" + i );
            listTasks.add( ( ) -> {
                start.await( );
                try
                {
                    SlotSafeService.saveAppointment( appointment, null );
                    nSaved.incrementAndGet( );
                }
                catch( SlotFullException e )
                {
                    nRefused.incrementAndGet( );
                }
                catch( RuntimeException e )
                {
                    synchronized( listOther )
                    {
                        listOther.add( e );
                    }
                }
                return null;
            } );
        }
        ExecutorService executor = Executors.newFixedThreadPool( nThreads );
        try
        {
            List<Future<Void>> listFutures = new ArrayList<>( );
            listTasks.forEach( task -> listFutures.add( executor.submit( task ) ) );
            start.countDown( );
            for ( Future<Void> future : listFutures )
            {
                future.get( 60, TimeUnit.SECONDS );
            }
        }
        finally
        {
            executor.shutdownNow( );
        }
        Slot slotRead = SlotHome.findByPrimaryKey( slot.getIdSlot( ) );
        assertEquals( "one booking saved", 1, nSaved.get( ) );
        assertEquals( "the others refused: " + listOther, nThreads - 1, nRefused.get( ) + listOther.size( ) );
        listOther.forEach( e -> assertTrue( "only refusals of the database (SQLState 40) besides the full slot: " + e,
                SlotSafeService.isTransactionRollback( e ) ) );
        assertEquals( 1, slotRead.getNbPlacesTaken( ) );
        assertEquals( 0, slotRead.getNbRemainingPlaces( ) );
        assertEquals( 1, slotRead.getMaxCapacity( ) );
    }

    /**
     * A booking is done again after a deadlock, never when the database does not know whether the transaction is done
     */
    @Test
    public void testStatesOfARollback( )
    {
        assertTrue( SlotSafeService.isTransactionRollback( new IllegalStateException( new java.sql.SQLException( "test", "40001" ) ) ) );
        assertFalse( SlotSafeService.isTransactionRollback( new IllegalStateException( new java.sql.SQLException( "test", "40003" ) ) ) );
        assertFalse( SlotSafeService.isTransactionRollback( new IllegalStateException( new java.sql.SQLException( "test", "08003" ) ) ) );
    }

    /**
     * The capacity changed by a delta: lowered only over free places (not booked, not held), raised up to a ceiling, all the slots or none
     */
    @Test
    public void testAdjustCapacity( )
    {
        Slot slotA = createSlot( 10, 1 );
        Slot slotB = createSlot( 11, 1 );
        MockHttpServletRequest holder = new MockHttpServletRequest( );
        hold( slotA, token( holder ), 1, System.currentTimeMillis( ) + ONE_HOUR );

        assertFalse( "the held place is not closed", SlotSafeService.adjustCapacity( slotA.getIdSlot( ), -1, -1 ) );
        assertFalse( "all or none", SlotSafeService.adjustCapacity( Arrays.asList( slotA.getIdSlot( ), slotB.getIdSlot( ) ), -1, -1 ) );
        assertEquals( "slot B unchanged", 1, SlotHome.findByPrimaryKey( slotB.getIdSlot( ) ).getMaxCapacity( ) );

        SlotSafeService.releaseHold( token( holder ), null );
        assertTrue( SlotSafeService.adjustCapacity( Arrays.asList( slotA.getIdSlot( ), slotB.getIdSlot( ) ), -1, -1 ) );
        Slot slotRead = SlotHome.findByPrimaryKey( slotA.getIdSlot( ) );
        assertEquals( 0, slotRead.getMaxCapacity( ) );
        assertEquals( 0, slotRead.getNbRemainingPlaces( ) );

        assertTrue( "raised up to the ceiling", SlotSafeService.adjustCapacity( slotA.getIdSlot( ), 1, 1 ) );
        assertFalse( "not over the ceiling", SlotSafeService.adjustCapacity( slotA.getIdSlot( ), 1, 1 ) );
        slotRead = SlotHome.findByPrimaryKey( slotA.getIdSlot( ) );
        assertEquals( 1, slotRead.getMaxCapacity( ) );
        assertEquals( 1, slotRead.getNbRemainingPlaces( ) );

        // a booked place is not closed either
        assertTrue( SlotHome.bookPlaces( slotA.getIdSlot( ), 1, false, null, System.currentTimeMillis( ) ) );
        assertFalse( SlotSafeService.adjustCapacity( slotA.getIdSlot( ), -1, -1 ) );
        assertEquals( 1, SlotHome.findByPrimaryKey( slotA.getIdSlot( ) ).getMaxCapacity( ) );
    }

    /**
     * The workflow failing after the commit keeps the appointment; the fallback that sets the initial state never makes the booking fail,
     * even when the workflow of the form does not exist (or the workflow services are missing)
     */
    @Test
    public void testWorkflowFailureKeepsTheAppointment( )
    {
        Slot slot = createSlot( 10, 1 );
        AppointmentDTO appointment = appointment( slot, "workflow" );
        int nIdAppointment = SlotSafeService.saveAppointment( appointment, null );
        Appointment saved = AppointmentService.findAppointmentById( nIdAppointment );
        Form form = FormService.findFormLightByPrimaryKey( _nIdForm );
        form.setIdWorkflow( 999_999 );
        FormHome.update( form );

        List<LogEvent> listEvents = new CopyOnWriteArrayList<>( );
        Logger logger = (Logger) LogManager.getLogger( SlotSafeService.class );
        AbstractAppender appender = new AbstractAppender( "SlotSafeServiceClusterTest", null, null, true, Property.EMPTY_ARRAY )
        {
            @Override
            public void append( LogEvent event )
            {
                listEvents.add( event.toImmutable( ) );
            }
        };
        appender.start( );
        logger.addAppender( appender );
        try
        {
            SlotSafeService.handleWorkflowFailure( saved, _nIdForm, false, new AppException( "canary", new IllegalStateException( "canary" ) ) );
            SlotSafeService.handleWorkflowFailure( saved, _nIdForm, true, new AppException( "canary", new IllegalStateException( "canary" ) ) );
        }
        finally
        {
            logger.removeAppender( appender );
            appender.stop( );
        }

        assertTrue( "each failure is written", listEvents.size( ) >= 2 );
        assertNotNull( saved.getReference( ) );
        for ( LogEvent event : listEvents )
        {
            String strLine = event.getMessage( ).getFormattedMessage( ) + ( event.getThrown( ) == null ? "" : ExceptionUtils.getStackTrace( event.getThrown( ) ) );
            assertFalse( "no reference: it is enough to cancel the appointment", strLine.contains( saved.getReference( ) ) );
            assertFalse( "no message of the cause", strLine.contains( "canary" ) );
            assertTrue( "the place of the failure is kept", strLine.contains( "testWorkflowFailureKeepsTheAppointment" ) || strLine.contains( "not created" ) );
        }

        assertNotNull( "the appointment is kept", AppointmentService.findAppointmentById( nIdAppointment ) );
        assertEquals( "its place stays booked", 1, SlotHome.findByPrimaryKey( slot.getIdSlot( ) ).getNbPlacesTaken( ) );
    }

    private String token( MockHttpServletRequest request )
    {
        String strToken = AppointmentUtilities.getHoldToken( request );
        _listToken.add( strToken );
        return strToken;
    }

    private static void hold( Slot slot, String strToken, int nbPlaces, long lExpiresAt )
    {
        SlotHold slotHold = new SlotHold( );
        slotHold.setIdSlot( slot.getIdSlot( ) );
        slotHold.setNbPlaces( nbPlaces );
        slotHold.setToken( strToken );
        slotHold.setClientIp( "192.0.2.10" );
        slotHold.setExpiresAt( lExpiresAt );
        SlotHoldHome.create( slotHold );
    }

    private AppointmentDTO appointment( Slot slot, String strName )
    {
        AppointmentDTO appointment = AppointmentTest.buildAppointmentDTO( _nIdForm, SlotHome.findByPrimaryKey( slot.getIdSlot( ) ), strName + "@cluster.test",
                strName, "Cluster", slot.getStartingTime( ), slot.getEndingTime( ), 1 );
        _listAppointment.add( appointment );
        return appointment;
    }

    private Slot createSlot( int nHour, int nPlaces )
    {
        if ( _nIdForm == -1 )
        {
            AppointmentFormDTO appointmentForm = FormServiceTest.buildAppointmentForm( );
            appointmentForm.setActiveAuthentication( false );
            _nIdForm = FormService.createAppointmentForm( appointmentForm );
        }
        LocalDateTime start = LocalDate.now( ).plusDays( 2 ).with( TemporalAdjusters.next( DayOfWeek.TUESDAY ) ).atTime( LocalTime.of( nHour, 0 ) );
        return SlotService.saveSlot(
                SlotTest.buildSlot( _nIdForm, start, start.plusMinutes( 30 ), nPlaces, nPlaces, 0, nPlaces, Boolean.TRUE, Boolean.TRUE ) );
    }
}
