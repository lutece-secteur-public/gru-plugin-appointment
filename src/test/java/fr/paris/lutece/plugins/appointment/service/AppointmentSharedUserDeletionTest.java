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

import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.AppointmentTest;
import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentHome;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.user.UserHome;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.test.LuteceTestCase;

/**
 * LUT-32930: an appointment_user row referenced by several appointments (data of older versions) must not prevent the
 * deletion of one of them, and must be deleted with the last appointment that references it (personal data)
 */
public class AppointmentSharedUserDeletionTest extends LuteceTestCase
{
    private static final String EMAIL = "shared@mdp.fr";

    /**
     * Shared row: the first deletion keeps it, the deletion of the last appointment removes it
     */
    @Test
    public void testDeleteSharedUserFirstThenSecond( ) throws Exception
    {
        deleteBothAppointmentsOfASharedUser( false );
    }

    /**
     * Same, the appointments being deleted in the other order
     */
    @Test
    public void testDeleteSharedUserSecondThenFirst( ) throws Exception
    {
        deleteBothAppointmentsOfASharedUser( true );
    }

    /**
     * The only appointment of a user: its deletion removes the user row
     */
    @Test
    public void testDeleteOnlyAppointmentOfAUser( ) throws Exception
    {
        int nIdForm = FormService.createAppointmentForm( FormServiceTest.buildAppointmentForm( ) );
        Slot slot = createSlot( nIdForm );
        int nIdAppointment = saveAppointment( nIdForm, slot );
        int nIdUser = AppointmentHome.findByPrimaryKey( nIdAppointment ).getIdUser( );
        try
        {
            AppointmentService.deleteAppointment( nIdAppointment );

            assertNull( AppointmentHome.findByPrimaryKey( nIdAppointment ) );
            assertNull( UserHome.findByPrimaryKey( nIdUser ), "the user row of the only appointment is deleted with it" );
        }
        finally
        {
            cleanUp( nIdForm, nIdUser, nIdAppointment );
        }
    }

    private void deleteBothAppointmentsOfASharedUser( boolean bSecondFirst ) throws Exception
    {
        AppointmentFormDTO form = FormServiceTest.buildAppointmentForm( );
        int nIdForm = FormService.createAppointmentForm( form );
        Slot slot = createSlot( nIdForm );
        int nIdAppointment1 = saveAppointment( nIdForm, slot );
        int nIdAppointment2 = saveAppointment( nIdForm, SlotService.findSlotById( slot.getIdSlot( ) ) );

        // The second appointment shares the user row of the first one, as in the data of older versions
        int nIdSharedUser = AppointmentHome.findByPrimaryKey( nIdAppointment1 ).getIdUser( );
        Appointment appointment2 = AppointmentHome.findByPrimaryKey( nIdAppointment2 );
        int nIdOwnUser2 = appointment2.getIdUser( );
        appointment2.setIdUser( nIdSharedUser );
        AppointmentHome.update( appointment2 );
        UserHome.delete( nIdOwnUser2 );

        int nIdDeletedFirst = bSecondFirst ? nIdAppointment2 : nIdAppointment1;
        int nIdDeletedLast = bSecondFirst ? nIdAppointment1 : nIdAppointment2;
        try
        {
            AppointmentService.deleteAppointment( nIdDeletedFirst );

            assertNull( AppointmentHome.findByPrimaryKey( nIdDeletedFirst ) );
            assertNotNull( UserHome.findByPrimaryKey( nIdSharedUser ), "the user row is still referenced by the other appointment" );
            AppointmentDTO dto = AppointmentService.buildAppointmentDTOFromIdAppointment( nIdDeletedLast );
            assertEquals( EMAIL, dto.getEmail( ) );

            // The last appointment that references it deletes the user row
            AppointmentService.deleteAppointment( nIdDeletedLast );
            assertNull( AppointmentHome.findByPrimaryKey( nIdDeletedLast ) );
            assertNull( UserHome.findByPrimaryKey( nIdSharedUser ), "the user row is deleted with the last appointment that references it" );
        }
        finally
        {
            cleanUp( nIdForm, nIdSharedUser, nIdAppointment1, nIdAppointment2 );
        }
    }

    private static Slot createSlot( int nIdForm )
    {
        LocalDate day = LocalDate.now( ).plusDays( 1 );
        return SlotService.saveSlot( SlotTest.buildSlot( nIdForm, day.atTime( 10, 0 ), day.atTime( 10, 30 ), 3, 3, 0, 3, Boolean.TRUE, Boolean.TRUE ) );
    }

    private static int saveAppointment( int nIdForm, Slot slot )
    {
        return AppointmentService.saveAppointment( AppointmentTest.buildAppointmentDTO( nIdForm, slot, EMAIL, "Jean", "Dupont", LocalTime.of( 10, 0 ),
                LocalTime.of( 10, 30 ), 1 ) );
    }

    private static void cleanUp( int nIdForm, int nIdUser, int... listIdAppointment )
    {
        for ( int nIdAppointment : listIdAppointment )
        {
            if ( AppointmentHome.findByPrimaryKey( nIdAppointment ) != null )
            {
                AppointmentHome.delete( nIdAppointment );
            }
        }
        if ( UserHome.findByPrimaryKey( nIdUser ) != null )
        {
            UserHome.delete( nIdUser );
        }
        FormServiceTest.cleanForm( nIdForm );
    }
}
