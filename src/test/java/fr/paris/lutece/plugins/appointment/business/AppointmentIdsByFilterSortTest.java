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
package fr.paris.lutece.plugins.appointment.business;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentHome;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentSlot;
import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.business.form.FormHome;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHome;
import fr.paris.lutece.plugins.appointment.business.user.User;
import fr.paris.lutece.plugins.appointment.business.user.UserHome;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFilterDTO;
import fr.paris.lutece.test.LuteceTestCase;

/**
 * LUT-34537: the list of the ids of the appointments of a form runs on a strict database (HSQLDB, PostgreSQL, MySQL
 * ONLY_FULL_GROUP_BY), returns each appointment once and sorts an appointment that spans several slots on its first slot
 * ascending and on its last slot descending
 */
public final class AppointmentIdsByFilterSortTest extends LuteceTestCase
{
    @Test
    public void testIdsOfAFormSortedAscendingAndDescending( )
    {
        Form form = FormTest.buildForm1( );
        FormHome.create( form );
        User user1 = UserTest.buildUser( Constants.GUID_1, Constants.FIRST_NAME_1, Constants.LAST_NAME_1, Constants.EMAIL_1, Constants.PHONE_NUMBER_1 );
        UserHome.create( user1 );
        User user2 = UserTest.buildUser( Constants.GUID_2, Constants.FIRST_NAME_2, Constants.LAST_NAME_2, Constants.EMAIL_2, Constants.PHONE_NUMBER_2 );
        UserHome.create( user2 );
        Slot slot1 = SlotHome.create( SlotTest.buildSlot( form.getIdForm( ), Constants.STARTING_DATE_1, Constants.ENDING_DATE_1, 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );
        Slot slot2 = SlotHome.create( SlotTest.buildSlot( form.getIdForm( ), Constants.STARTING_DATE_2, Constants.ENDING_DATE_2, 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );
        Slot slot3 = SlotHome.create( SlotTest.buildSlot( form.getIdForm( ), Constants.STARTING_DATE_3, Constants.ENDING_DATE_3, 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );

        // A (user1) spans the 1st and the 3rd slots, B (user2) is on the 2nd slot
        int nIdA = create( user1, slot1, slot3 ).getIdAppointment( );
        int nIdB = create( user2, slot2 ).getIdAppointment( );

        try
        {
            // Date of the appointment: first slot ascending (A 27/01 < B 28/01), last slot descending (A 29/01 > B 28/01)
            assertEquals( List.of( nIdA, nIdB ), findIds( form.getIdForm( ), "date_appointment", true ) );
            assertEquals( List.of( nIdA, nIdB ), findIds( form.getIdForm( ), "date_appointment", false ) );
            assertEquals( List.of( nIdA, nIdB ), findIds( form.getIdForm( ), null, false ) ); // default sort
            // One value per appointment
            assertEquals( List.of( nIdA, nIdB ), findIds( form.getIdForm( ), "last_name", true ) );
            assertEquals( List.of( nIdB, nIdA ), findIds( form.getIdForm( ), "last_name", false ) );
            assertEquals( List.of( nIdA, nIdB ), findIds( form.getIdForm( ), "first_name", true ) );
            assertEquals( List.of( nIdB, nIdA ), findIds( form.getIdForm( ), "first_name", false ) );
            assertEquals( List.of( nIdA, nIdB ), findIds( form.getIdForm( ), "email", true ) );
            assertEquals( List.of( nIdB, nIdA ), findIds( form.getIdForm( ), "phone_number", false ) );
            // Same value: the id breaks the tie
            assertEquals( List.of( nIdA, nIdB ), findIds( form.getIdForm( ), "status", true ) );
            assertEquals( List.of( nIdA, nIdB ), findIds( form.getIdForm( ), "status", false ) );
        }
        finally
        {
            AppointmentHome.delete( nIdA );
            AppointmentHome.delete( nIdB );
            SlotHome.delete( slot1.getIdSlot( ) );
            SlotHome.delete( slot2.getIdSlot( ) );
            SlotHome.delete( slot3.getIdSlot( ) );
            UserHome.delete( user1.getIdUser( ) );
            UserHome.delete( user2.getIdUser( ) );
            FormHome.delete( form.getIdForm( ) );
        }
    }

    private static List<Integer> findIds( int nIdForm, String strOrderBy, boolean bAsc )
    {
        AppointmentFilterDTO filter = new AppointmentFilterDTO( );
        filter.setIdForm( nIdForm );
        filter.setOrderBy( strOrderBy );
        filter.setOrderAsc( bAsc );
        return AppointmentHome.findIdsByFilter( filter );
    }

    private static Appointment create( User user, Slot... slots )
    {
        Appointment appointment = new Appointment( );
        appointment.setIdUser( user.getIdUser( ) );
        appointment.setListAppointmentSlot( new ArrayList<>( ) );
        for ( Slot slot : slots )
        {
            AppointmentSlot appointmentSlot = new AppointmentSlot( );
            appointmentSlot.setIdSlot( slot.getIdSlot( ) );
            appointmentSlot.setNbPlaces( 1 );
            appointment.addSlot( slot );
            appointment.getListAppointmentSlot( ).add( appointmentSlot );
        }
        AppointmentHome.create( appointment );
        return appointment;
    }
}
