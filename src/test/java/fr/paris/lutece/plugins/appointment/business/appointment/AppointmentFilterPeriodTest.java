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
package fr.paris.lutece.plugins.appointment.business.appointment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.AppointmentTest;
import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.service.FormServiceTest;
import fr.paris.lutece.plugins.appointment.service.SlotService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFilterDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.test.LuteceTestCase;

/**
 * Period of the appointment filter: an hour that is not HH:mm, kept in the session filter of the back office, is ignored instead of throwing
 */
public class AppointmentFilterPeriodTest extends LuteceTestCase
{
    private static final LocalDate DAY = LocalDate.now( ).plusDays( 1 );

    private int _nIdForm;
    private int _nIdAppointment;

    @BeforeEach
    public void createAppointment( ) throws Exception
    {
        AppointmentFormDTO appointmentForm = FormServiceTest.buildAppointmentForm( );
        appointmentForm.setTitle( "LUT-36228" );
        _nIdForm = FormService.createAppointmentForm( appointmentForm );

        // One appointment at 10:00
        LocalDateTime start = DAY.atTime( LocalTime.of( 10, 0 ) );
        Slot slot = SlotService.saveSlot( SlotTest.buildSlot( _nIdForm, start, start.plusMinutes( 30 ), 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );
        AppointmentDTO appointmentDTO = AppointmentTest.buildAppointmentDTO( _nIdForm, slot, "lut36228@test.fr", "Jean", "Dupont", start.toLocalTime( ),
                start.toLocalTime( ).plusMinutes( 30 ), 1 );
        _nIdAppointment = AppointmentService.saveAppointment( appointmentDTO );
    }

    @AfterEach
    public void cleanUp( )
    {
        if ( AppointmentService.findAppointmentById( _nIdAppointment ) != null )
        {
            AppointmentService.deleteAppointment( _nIdAppointment );
        }
        FormServiceTest.cleanForm( _nIdForm );
    }

    private AppointmentFilterDTO filter( String strStartingTime, String strEndingTime )
    {
        AppointmentFilterDTO filter = new AppointmentFilterDTO( );
        filter.setIdForm( _nIdForm );
        filter.setStartingDateOfSearch( Date.valueOf( DAY ) );
        filter.setStartingTimeOfSearch( strStartingTime );
        filter.setEndingDateOfSearch( Date.valueOf( DAY ) );
        filter.setEndingTimeOfSearch( strEndingTime );
        return filter;
    }

    private int count( String strStartingTime, String strEndingTime )
    {
        List<Appointment> listAppointment = AppointmentHome.findByFilter( filter( strStartingTime, strEndingTime ) );
        return listAppointment.size( );
    }

    /**
     * A valid hour still filters the period
     */
    @Test
    public void testValidHoursFilter( )
    {
        assertEquals( 1, count( "09:30", "10:30" ) );
        assertEquals( 0, count( "11:00", null ) );
        assertEquals( 0, count( null, "09:00" ) );
    }

    /**
     * A malformed starting hour is ignored: the period starts at the beginning of the day
     */
    @Test
    public void testMalformedStartingHourIsIgnored( )
    {
        assertEquals( 1, count( "11h00", null ) );
    }

    /**
     * A malformed ending hour is ignored: the period ends at the end of the day
     */
    @Test
    public void testMalformedEndingHourIsIgnored( )
    {
        assertEquals( 1, count( null, "9h00" ) );
        assertEquals( 1, count( "<b>", "25:99" ) );
    }
}
