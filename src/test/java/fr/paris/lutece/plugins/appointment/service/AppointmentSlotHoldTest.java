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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.service.AppointmentUtilities.HoldResult;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;

/**
 * Places held by the front office booking forms: one appointment at a time per session and per signed-in user, optional cap per client
 * address for the anonymous visitors
 */
public class AppointmentSlotHoldTest extends LuteceTestCase
{
    private static final String IP = "192.0.2.10";

    private final List<Runnable> _listRelease = new ArrayList<>( );
    private int _nIdForm = -1;

    @AfterEach
    public void cleanUp( )
    {
        _listRelease.forEach( Runnable::run );
        _listRelease.clear( );
        FormServiceTest.cleanForm( _nIdForm );
        _nIdForm = -1;
    }

    /**
     * The same signed-in user in two sessions holds one appointment: the hold of the second session gives back the places of the first one
     */
    @Test
    public void testSameUserInTwoSessionsHoldsOneAppointment( )
    {
        Slot slotA = createSlot( 10, 3 );
        Slot slotB = createSlot( 11, 3 );

        MockHttpServletRequest session1 = new MockHttpServletRequest( );
        Set<Integer> setHeld1 = held( session1 );
        assertEquals( HoldResult.HELD, AppointmentUtilities.holdSlotsInSession( session1, appointment( slotA ), 1, setHeld1, "user1", IP, 0 ) );
        assertEquals( 2, remaining( slotA ) );

        MockHttpServletRequest session2 = new MockHttpServletRequest( );
        Set<Integer> setHeld2 = held( session2 );
        assertEquals( HoldResult.HELD, AppointmentUtilities.holdSlotsInSession( session2, appointment( slotB ), 1, setHeld2, "user1", IP, 0 ) );
        assertEquals( "the hold of the first session is given back", 3, remaining( slotA ) );
        assertEquals( 2, remaining( slotB ) );
        assertFalse( "the first session no longer holds its slot", AppointmentUtilities.isSlotHeldInSession( session1, slotA.getIdSlot( ) ) );

        // the first session releasing its (already given back) hold gives nothing back twice
        AppointmentUtilities.releaseSlotsHeldInSession( session1, setHeld1 );
        assertEquals( 3, remaining( slotA ) );

        // another user is not concerned
        MockHttpServletRequest session3 = new MockHttpServletRequest( );
        assertEquals( HoldResult.HELD, AppointmentUtilities.holdSlotsInSession( session3, appointment( slotB ), 1, held( session3 ), "user2", IP, 0 ) );
        assertEquals( 1, remaining( slotB ) );
    }

    /**
     * Without a cap (the default), each anonymous session holds its places, whatever its address
     */
    @Test
    public void testNoCapByDefault( )
    {
        Slot slot = createSlot( 10, 5 );
        for ( int i = 0; i < 4; i++ )
        {
            MockHttpServletRequest session = new MockHttpServletRequest( );
            assertEquals( HoldResult.HELD, AppointmentUtilities.holdSlotsInSession( session, appointment( slot ), 1, held( session ), null, IP, 0 ) );
        }
        assertEquals( 1, remaining( slot ) );
    }

    /**
     * With a cap of 2 places per address, the third anonymous session of the address holds nothing but is still offered the place; another
     * address, a signed-in user and the validated post (no cap) still hold
     */
    @Test
    public void testCapPerAddress( )
    {
        Slot slot = createSlot( 10, 6 );
        for ( int i = 0; i < 2; i++ )
        {
            MockHttpServletRequest session = new MockHttpServletRequest( );
            assertEquals( HoldResult.HELD, AppointmentUtilities.holdSlotsInSession( session, appointment( slot ), 1, held( session ), null, IP, 2 ) );
        }
        assertEquals( 4, remaining( slot ) );

        MockHttpServletRequest third = new MockHttpServletRequest( );
        Set<Integer> setHeldThird = held( third );
        AppointmentDTO appointmentThird = appointment( slot );
        assertEquals( HoldResult.NOT_HELD, AppointmentUtilities.holdSlotsInSession( third, appointmentThird, 1, setHeldThird, null, IP, 2 ) );
        assertEquals( "nothing held over the cap", 4, remaining( slot ) );
        assertEquals( "the place is still offered", 1, appointmentThird.getNbMaxPotentialBookedSeats( ) );
        assertTrue( setHeldThird.isEmpty( ) );

        // the validated post of the third session holds the place (no cap there), if the slot still has it
        assertEquals( HoldResult.HELD, AppointmentUtilities.holdSlotsInSession( third, appointmentThird, 1, setHeldThird, null, IP, 0 ) );
        assertEquals( 3, remaining( slot ) );

        MockHttpServletRequest otherAddress = new MockHttpServletRequest( );
        assertEquals( HoldResult.HELD,
                AppointmentUtilities.holdSlotsInSession( otherAddress, appointment( slot ), 1, held( otherAddress ), null, "198.51.100.7", 2 ) );
        MockHttpServletRequest signedIn = new MockHttpServletRequest( );
        assertEquals( HoldResult.HELD, AppointmentUtilities.holdSlotsInSession( signedIn, appointment( slot ), 1, held( signedIn ), "user1", IP, 2 ) );
        assertEquals( 1, remaining( slot ) );
    }

    /**
     * Over the cap, C is offered the last free place without holding it; B, from another address, then holds it. C validating first is
     * refused (the place held by B counts as taken), B validating keeps it
     */
    @Test
    public void testOverTheCapValidationCountsThePlacesHeldByOthers( )
    {
        Slot slot = createSlot( 10, 2 );
        // A, of the address of C, holds one place: the cap of 1 place of the address is reached
        MockHttpServletRequest a = new MockHttpServletRequest( );
        assertEquals( HoldResult.HELD, AppointmentUtilities.holdSlotsInSession( a, appointment( slot ), 1, held( a ), null, IP, 1 ) );
        assertEquals( "one free place left", 1, remaining( slot ) );

        // C displays the form: over the cap, the free place is offered, not held
        MockHttpServletRequest c = new MockHttpServletRequest( );
        Set<Integer> setHeldC = held( c );
        AppointmentDTO appointmentC = appointment( slot );
        assertEquals( HoldResult.NOT_HELD, AppointmentUtilities.holdSlotsInSession( c, appointmentC, 1, setHeldC, null, IP, 1 ) );
        assertEquals( 1, appointmentC.getNbMaxPotentialBookedSeats( ) );
        assertEquals( 1, remaining( slot ) );

        // B, of another address, displays the form of the same slot and holds the place
        MockHttpServletRequest b = new MockHttpServletRequest( );
        Set<Integer> setHeldB = held( b );
        AppointmentDTO appointmentB = appointment( slot );
        assertEquals( HoldResult.HELD, AppointmentUtilities.holdSlotsInSession( b, appointmentB, 1, setHeldB, null, "198.51.100.7", 1 ) );
        assertEquals( 0, remaining( slot ) );

        // C validates first (no cap on the validated post): the place held by B is taken, C is refused and holds nothing
        assertEquals( HoldResult.FULL, AppointmentUtilities.holdSlotsInSession( c, appointmentC, 1, setHeldC, null, IP, 0 ) );
        assertTrue( setHeldC.isEmpty( ) );
        assertEquals( 0, remaining( slot ) );

        // B validates: the place held since the display is kept
        assertEquals( HoldResult.HELD, AppointmentUtilities.holdSlotsInSession( b, appointmentB, 1, setHeldB, null, "198.51.100.7", 0 ) );
        assertTrue( AppointmentUtilities.isSlotHeldInSession( b, slot.getIdSlot( ) ) );
        assertEquals( 0, remaining( slot ) );
    }

    /**
     * A full slot is reported, nothing is held
     */
    @Test
    public void testFullSlot( )
    {
        Slot slot = createSlot( 10, 1 );
        MockHttpServletRequest first = new MockHttpServletRequest( );
        assertEquals( HoldResult.HELD, AppointmentUtilities.holdSlotsInSession( first, appointment( slot ), 1, held( first ), null, IP, 0 ) );
        MockHttpServletRequest second = new MockHttpServletRequest( );
        Set<Integer> setHeldSecond = held( second );
        assertEquals( HoldResult.FULL, AppointmentUtilities.holdSlotsInSession( second, appointment( slot ), 1, setHeldSecond, null, IP, 0 ) );
        assertTrue( setHeldSecond.isEmpty( ) );
        assertEquals( 0, remaining( slot ) );
    }

    private Set<Integer> held( MockHttpServletRequest request )
    {
        Set<Integer> setHeld = new HashSet<>( );
        _listRelease.add( ( ) -> AppointmentUtilities.releaseSlotsHeldInSession( request, setHeld ) );
        return setHeld;
    }

    private Slot createSlot( int nHour, int nPlaces )
    {
        if ( _nIdForm == -1 )
        {
            AppointmentFormDTO appointmentForm = FormServiceTest.buildAppointmentForm( );
            appointmentForm.setActiveAuthentication( false );
            _nIdForm = FormService.createAppointmentForm( appointmentForm );
        }
        // At least two days ahead: the form asks for 30 hours before an appointment, a Tuesday seen from a Monday is too close
        LocalDateTime start = LocalDate.now( ).plusDays( 2 ).with( TemporalAdjusters.next( DayOfWeek.TUESDAY ) ).atTime( LocalTime.of( nHour, 0 ) );
        return SlotService.saveSlot(
                SlotTest.buildSlot( _nIdForm, start, start.plusMinutes( 30 ), nPlaces, nPlaces, 0, nPlaces, Boolean.TRUE, Boolean.TRUE ) );
    }

    private static AppointmentDTO appointment( Slot slot )
    {
        AppointmentDTO appointment = new AppointmentDTO( );
        appointment.addSlot( SlotService.findSlotById( slot.getIdSlot( ) ) );
        return appointment;
    }

    private static int remaining( Slot slot )
    {
        return SlotService.findSlotById( slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( );
    }
}
