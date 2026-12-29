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
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.AppointmentTest;
import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentHome;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentEvent;
import fr.paris.lutece.plugins.appointment.service.event.SlotEvent;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.util.sql.TransactionManager;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.ObservesAsync;

/**
 * The events of the appointments and of the slots leave after the commit: a task of a workflow action runs inside the transaction of the action, opened on
 * the pool of the core, which is also the pool of the plugin
 */
public class AppointmentEventAfterCommitTest extends LuteceTestCase
{
    private static final long NOT_SENT_MILLIS = 700;

    /**
     * Notes the events received
     */
    @ApplicationScoped
    public static class Recorder
    {
        private static final List<String> EVENTS = new CopyOnWriteArrayList<>( );

        public void onAppointment( @ObservesAsync AppointmentEvent event )
        {
            EVENTS.add( "appointment " + event.getIdAppointment( ) );
        }

        public void onSlot( @ObservesAsync SlotEvent event )
        {
            EVENTS.add( "slot " + event.getIdSlot( ) );
        }
    }

    @Test
    public void testEventsFollowTheTransactionOfTheCaller( ) throws Exception
    {
        int nIdForm = FormService.createAppointmentForm( FormServiceTest.buildAppointmentForm( ) );
        LocalDate day = LocalDate.now( ).plusDays( 1 );
        Slot slot = SlotService.saveSlot( SlotTest.buildSlot( nIdForm, day.atTime( 10, 0 ), day.atTime( 10, 30 ), 3, 3, 0, 3, Boolean.TRUE, Boolean.TRUE ) );
        int nIdAppointment = AppointmentService.saveAppointment(
                AppointmentTest.buildAppointmentDTO( nIdForm, slot, "commit@mdp.fr", "Jean", "Dupont", LocalTime.of( 10, 0 ), LocalTime.of( 10, 30 ), 1 ) );
        String strAppointment = "appointment " + nIdAppointment;
        String strSlot = "slot " + slot.getIdSlot( );

        try
        {
            await( ( ) -> Recorder.EVENTS.contains( strAppointment ) );

            // no transaction of the caller: sent at once
            clear( );
            cancel( nIdAppointment, true );
            await( ( ) -> Recorder.EVENTS.contains( strAppointment ) && Recorder.EVENTS.contains( strSlot ) );

            // rolled back: never sent
            clear( );
            TransactionManager.beginTransaction( null );
            cancel( nIdAppointment, false );
            TransactionManager.rollBack( null );
            assertNothingReceived( strAppointment, strSlot );
            assertTrue( AppointmentHome.findByPrimaryKey( nIdAppointment ).getIsCancelled( ), "the change is rolled back" );

            // committed: sent after the commit only
            TransactionManager.beginTransaction( null );
            cancel( nIdAppointment, false );
            assertNothingReceived( strAppointment, strSlot );
            TransactionManager.commitTransaction( null );
            await( ( ) -> Recorder.EVENTS.contains( strAppointment ) && Recorder.EVENTS.contains( strSlot ) );
        }
        finally
        {
            // an assertion failed inside a transaction: the clean up is not to join it
            if ( TransactionManager.isTransactionInProgress( null ) )
            {
                TransactionManager.rollBack( null );
            }
            AppointmentService.deleteAppointment( nIdAppointment );
            FormServiceTest.cleanForm( nIdForm );
        }
    }

    private static void cancel( int nIdAppointment, boolean bCancelled )
    {
        Appointment appointment = AppointmentService.findAppointmentById( nIdAppointment );
        appointment.setIsCancelled( bCancelled );
        AppointmentService.updateAppointment( appointment );
    }

    private static void clear( ) throws InterruptedException
    {
        // the events of the previous step
        Thread.sleep( NOT_SENT_MILLIS );
        Recorder.EVENTS.clear( );
    }

    private static void assertNothingReceived( String... events ) throws InterruptedException
    {
        Thread.sleep( NOT_SENT_MILLIS );
        for ( String strEvent : events )
        {
            assertFalse( Recorder.EVENTS.contains( strEvent ), strEvent + " sent before the commit" );
        }
    }

    private static void await( BooleanSupplier condition ) throws InterruptedException
    {
        for ( int i = 0; i < 100 && !condition.getAsBoolean( ); i++ )
        {
            Thread.sleep( 50 );
        }
        assertTrue( condition.getAsBoolean( ), Recorder.EVENTS.toString( ) );
    }
}
