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

import java.lang.reflect.Field;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jboss.weld.proxy.WeldClientProxy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.AppointmentTest;
import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentHome;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHoldHome;
import fr.paris.lutece.plugins.appointment.business.user.User;
import fr.paris.lutece.plugins.appointment.business.user.UserHome;
import fr.paris.lutece.plugins.appointment.service.AppointmentResponseService;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.appointment.service.AppointmentUtilities;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.service.FormServiceTest;
import fr.paris.lutece.plugins.appointment.service.SlotService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.portal.business.rbac.RBACRole;
import fr.paris.lutece.portal.business.user.AdminUser;
import fr.paris.lutece.portal.util.mvc.admin.MVCAdminJspBean;
import fr.paris.lutece.portal.web.cdi.mvc.Models;
import fr.paris.lutece.test.AdminUserUtils;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;
import fr.paris.lutece.test.mocks.MockHttpServletResponse;
import jakarta.enterprise.inject.spi.CDI;

/**
 * Calendar of a back office change of date, opened again (Back from the recap) while the session holds the only place of the slot it
 * chose: the slot stays in the calendar of this session, and is full for the other sessions
 */
public class AppointmentJspBeanChangeDateCalendarHeldSlotTest extends LuteceTestCase
{
    private static final String ROLE_SUPER_ADMIN = "super_admin";
    private static final String PARAMETER_ID_FORM = "id_form";
    private static final String PARAMETER_ID_APPOINTMENT = "id_appointment";
    private static final String MARK_EVENTS = "events";
    private static final String EMAIL = "bh36253@mdp.fr";

    private int _nIdForm = -1;
    private int _nIdAppointment = -1;
    private MockHttpServletRequest _request;
    private MockHttpServletRequest _requestOther;

    @AfterEach
    public void cleanUp( )
    {
        if ( _request != null )
        {
            SlotHoldHome.deleteByToken( AppointmentUtilities.getHoldToken( _request ) );
        }
        if ( _requestOther != null )
        {
            SlotHoldHome.deleteByToken( AppointmentUtilities.getHoldToken( _requestOther ) );
        }
        if ( _nIdAppointment > 0 )
        {
            AppointmentResponseService.removeResponsesByIdAppointment( _nIdAppointment );
            AppointmentHome.delete( _nIdAppointment );
        }
        User user = UserHome.findByFirstNameLastNameAndEmail( "Jean", "Dupont", EMAIL );
        if ( user != null )
        {
            UserHome.delete( user.getIdUser( ) );
        }
        FormServiceTest.cleanForm( _nIdForm );
    }

    @Test
    public void testSlotHeldBySessionStaysInItsChangeDateCalendar( ) throws Exception
    {
        AppointmentFormDTO appointmentForm = FormServiceTest.buildAppointmentForm( );
        appointmentForm.setBoOverbooking( false );
        appointmentForm.setMaxPeoplePerAppointment( 1 );
        _nIdForm = FormService.createAppointmentForm( appointmentForm );
        // At least two days ahead: the form asks for 30 hours before an appointment
        LocalDate day = LocalDate.now( ).plusDays( 2 ).with( TemporalAdjusters.next( DayOfWeek.TUESDAY ) );
        LocalDateTime start = day.atTime( LocalTime.of( 10, 0 ) );
        // The slot chosen for the new date, with one place
        Slot slot = SlotService
                .saveSlot( SlotTest.buildSlot( _nIdForm, start, start.plusMinutes( 30 ), 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );
        // The appointment moved, on another slot
        LocalDateTime startCurrent = day.atTime( LocalTime.of( 14, 0 ) );
        Slot slotCurrent = SlotService
                .saveSlot( SlotTest.buildSlot( _nIdForm, startCurrent, startCurrent.plusMinutes( 30 ), 3, 3, 0, 3, Boolean.TRUE, Boolean.TRUE ) );
        AppointmentDTO appointment = AppointmentTest.buildAppointmentDTO( _nIdForm, slotCurrent, EMAIL, "Jean", "Dupont", LocalTime.of( 14, 0 ),
                LocalTime.of( 14, 30 ), 1 );
        _nIdAppointment = AppointmentService.saveAppointment( appointment );

        // The session chose the slot: its only place is held by the session
        _request = request( );
        AppointmentDTO appointmentMoved = new AppointmentDTO( );
        assertTrue( AppointmentUtilities.holdSlotInSession( _request, slot.getIdSlot( ), appointmentMoved, 1 ) );
        assertEquals( 0, SlotService.findSlotById( slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );

        // Back from the recap: the calendar of the change of date is opened again by the same session
        Optional<Slot> slotShown = findEvent( calendar( _request ), slot );
        assertTrue( slotShown.isPresent( ), "the slot held by the session must stay in its calendar of the change of date" );
        assertEquals( 1, slotShown.get( ).getNbPotentialRemainingPlaces( ), "the place held by the session must be offered to it" );

        // Another session: the slot is full, it is not in the calendar
        _requestOther = request( );
        assertTrue( findEvent( calendar( _requestOther ), slot ).isEmpty( ), "the slot held by another session must not be offered" );

        // Nothing changed in the database: the slot is still held once by the first session
        assertTrue( AppointmentUtilities.isSlotHeldInSession( _request, slot.getIdSlot( ) ) );
        assertEquals( 0, SlotService.findSlotById( slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );
    }

    private MockHttpServletRequest request( )
    {
        MockHttpServletRequest request = new MockHttpServletRequest( );
        AdminUser user = new AdminUser( );
        user.setRoles( Map.of( ROLE_SUPER_ADMIN, new RBACRole( ROLE_SUPER_ADMIN, ROLE_SUPER_ADMIN ) ) );
        AdminUserUtils.registerAdminUserWithRight( request, user, AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( _nIdForm ) );
        request.addParameter( PARAMETER_ID_APPOINTMENT, String.valueOf( _nIdAppointment ) );
        return request;
    }

    /**
     * Open the calendar of the change of date and return its slots. The page itself needs the admin macros, which the tests do not load:
     * its rendering may fail afterwards, only the slots of the model matter here.
     */
    private List<?> calendar( MockHttpServletRequest request ) throws Exception
    {
        AppointmentJspBean instance = CDI.current( ).select( AppointmentJspBean.class ).get( );
        instance.init( request, AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM );
        Field field = MVCAdminJspBean.class.getDeclaredField( "_response" );
        field.setAccessible( true );
        field.set( ( (WeldClientProxy) instance ).getMetadata( ).getContextualInstance( ), new MockHttpServletResponse( ) );
        Models models = CDI.current( ).select( Models.class ).get( );
        models.put( MARK_EVENTS, null );
        try
        {
            instance.getViewCalendarManageAppointments( request );
        }
        catch( RuntimeException e )
        {
            // The admin macros are not loaded by the tests
        }
        List<?> listSlot = models.get( MARK_EVENTS, List.class );
        assertNotNull( listSlot, "the calendar must be built" );
        return listSlot;
    }

    private static Optional<Slot> findEvent( List<?> listSlot, Slot slot )
    {
        return listSlot.stream( ).map( Slot.class::cast ).filter( s -> s.getIdSlot( ) == slot.getIdSlot( ) ).findFirst( );
    }
}
