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
package fr.paris.lutece.plugins.appointment.web;

import java.lang.reflect.Field;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.jboss.weld.proxy.WeldClientProxy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.AppointmentTest;
import fr.paris.lutece.plugins.appointment.business.SlotTest;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.appointment.service.AppointmentUtilities;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.service.FormServiceTest;
import fr.paris.lutece.plugins.appointment.service.SlotService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.plugins.genericattributes.business.Entry;
import fr.paris.lutece.plugins.genericattributes.business.EntryHome;
import fr.paris.lutece.plugins.genericattributes.business.EntryTypeHome;
import fr.paris.lutece.plugins.genericattributes.business.Response;
import fr.paris.lutece.portal.service.i18n.I18nService;
import fr.paris.lutece.portal.web.LocalVariables;
import fr.paris.lutece.portal.web.xpages.XPage;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;
import fr.paris.lutece.test.mocks.MockHttpServletResponse;
import jakarta.enterprise.inject.spi.CDI;

/**
 * Front office booking: the places of a slot are held from the display of the form, once per session, the error of the limit of a category does
 * not list the appointments of the e-mail typed, the cancellation page does not show the answers of the back office
 */
public class AppointmentAppBookingDisclosureTest extends LuteceTestCase
{
    private static final String PARAMETER_ID_FORM = "id_form";
    private static final String PARAMETER_STARTING_DATE_TIME = "starting_date_time";
    private static final int ID_TYPE_TEXT = 128;
    private static final String VICTIM_LAST_NAME = "Victimlastname";

    private final List<Integer> _listIdForm = new ArrayList<>( );
    private final List<Integer> _listIdEntry = new ArrayList<>( );
    private final List<Integer> _listIdAppointment = new ArrayList<>( );

    @AfterEach
    public void cleanUp( )
    {
        _listIdAppointment.forEach( AppointmentService::deleteAppointment );
        _listIdAppointment.clear( );
        _listIdForm.forEach( FormServiceTest::cleanForm );
        _listIdForm.clear( );
        _listIdEntry.forEach( EntryHome::remove );
        _listIdEntry.clear( );
        LocalVariables.setLocal( null, null, null );
    }

    // ------------------------------------------------------------------ A01-2

    /**
     * Displaying the booking form holds the place for the session while the form is filled in; displaying it again does not hold it twice
     *
     * @throws Exception
     *             if the form cannot be displayed
     */
    @Test
    public void testDisplayOfTheFormHoldsThePlaceOnce( ) throws Exception
    {
        int nIdForm = createForm( );
        LocalDateTime start = nextTuesdayAt( 10 );
        Slot slot = SlotService.saveSlot( SlotTest.buildSlot( nIdForm, start, start.plusMinutes( 30 ), 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );

        MockHttpServletRequest request = formRequest( nIdForm, start );
        app( ).getViewAppointmentForm( request );
        assertEquals( "places offered by the display", 1, getNotValidatedAppointment( ).getNbMaxPotentialBookedSeats( ) );
        assertEquals( "the display holds the place", 0, SlotService.findSlotById( slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );

        // the form displayed again in the same session: the place is still offered, held once only
        app( ).getViewAppointmentForm( request );
        assertEquals( 1, getNotValidatedAppointment( ).getNbMaxPotentialBookedSeats( ) );
        assertEquals( 0, SlotService.findSlotById( slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );
        AppointmentUtilities.releaseSlotsHeldInSession( request, getHeldSlots( ) );
        assertEquals( "given back", 1, SlotService.findSlotById( slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );
    }

    /**
     * The form of the slot chosen by the change of date of an appointment (whose places the change of date holds in the session) is
     * displayed with these places, not refused as full, and they become the held slots of the session
     *
     * @throws Exception
     *             if the form cannot be displayed
     */
    @Test
    public void testFormOfTheSlotHeldByTheChangeOfDateIsDisplayed( ) throws Exception
    {
        int nIdForm = createForm( );
        LocalDateTime start = nextTuesdayAt( 14 );
        Slot slot = SlotService.saveSlot( SlotTest.buildSlot( nIdForm, start, start.plusMinutes( 30 ), 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );
        MockHttpServletRequest request = formRequest( nIdForm, start );
        // what the change of date does: its appointment of the session holds the place of the new slot
        AppointmentDTO appointment = new AppointmentDTO( );
        appointment.setIdForm( nIdForm );
        assertTrue( AppointmentUtilities.putTimerInSession( request, slot.getIdSlot( ), appointment, 1 ) != null );
        setAppField( "_notValidatedAppointment", appointment );
        assertEquals( 0, SlotService.findSlotById( slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );

        app( ).getViewAppointmentForm( request );
        AppointmentDTO displayed = getNotValidatedAppointment( );
        assertTrue( "the form must not go back to the calendar (slot full)", displayed != null );
        assertEquals( 1, displayed.getNbMaxPotentialBookedSeats( ) );
        assertEquals( "not held a second time", 0, SlotService.findSlotById( slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );
        assertTrue( getHeldSlots( ).contains( slot.getIdSlot( ) ) );
        AppointmentUtilities.releaseSlotsHeldInSession( request, getHeldSlots( ) );
        assertEquals( "given back", 1, SlotService.findSlotById( slot.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );
    }

    /**
     * A session holds the places of one appointment at a time: holding another slot gives back the places of the first one; holding the same
     * slot again changes nothing
     */
    @Test
    public void testASessionHoldsOneAppointmentAtATime( )
    {
        int nIdForm = createForm( );
        LocalDateTime start = nextTuesdayAt( 10 );
        Slot slotA = SlotService.saveSlot( SlotTest.buildSlot( nIdForm, start, start.plusMinutes( 30 ), 2, 2, 0, 2, Boolean.TRUE, Boolean.TRUE ) );
        Slot slotB = SlotService.saveSlot(
                SlotTest.buildSlot( nIdForm, start.plusHours( 1 ), start.plusHours( 1 ).plusMinutes( 30 ), 2, 2, 0, 2, Boolean.TRUE, Boolean.TRUE ) );
        MockHttpServletRequest request = new MockHttpServletRequest( );
        Set<Integer> setHeldSlots = new HashSet<>( );

        AppointmentDTO appointmentA = new AppointmentDTO( );
        appointmentA.addSlot( SlotService.findSlotById( slotA.getIdSlot( ) ) );
        assertTrue( AppointmentUtilities.holdSlotsInSession( request, appointmentA, 1, setHeldSlots, false ) == AppointmentUtilities.HoldResult.HELD );
        assertEquals( 1, SlotService.findSlotById( slotA.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );

        assertTrue( AppointmentUtilities.holdSlotsInSession( request, appointmentA, 1, setHeldSlots, false ) == AppointmentUtilities.HoldResult.HELD );
        assertEquals( "posted again: not held twice", 1, SlotService.findSlotById( slotA.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );

        AppointmentDTO appointmentB = new AppointmentDTO( );
        appointmentB.addSlot( SlotService.findSlotById( slotB.getIdSlot( ) ) );
        assertTrue( AppointmentUtilities.holdSlotsInSession( request, appointmentB, 1, setHeldSlots, false ) == AppointmentUtilities.HoldResult.HELD );
        assertEquals( "the first slot is given back", 2, SlotService.findSlotById( slotA.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );
        assertEquals( 1, SlotService.findSlotById( slotB.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );

        AppointmentUtilities.releaseSlotsHeldInSession( request, setHeldSlots );
        assertEquals( 2, SlotService.findSlotById( slotB.getIdSlot( ) ).getNbPotentialRemainingPlaces( ) );
    }

    // ------------------------------------------------------------------ A01-4

    /**
     * The error of the limit of appointments of a category, shown to a visitor who typed an e-mail, does not list the appointments booked
     * with this e-mail: its message has no parameter. (doValidateForm needs a Bean Validation provider, absent from the unit tests: the
     * whole post is tested by the e2e spec fix-sec-disclosure)
     *
     * @throws Exception
     *             if the message key cannot be read
     */
    @Test
    public void testLimitOfACategoryDoesNotListTheAppointmentsOfTheEmail( ) throws Exception
    {
        Field field = AppointmentApp.class.getDeclaredField( "ERROR_MESSAGE_NB_MAX_APPOINTMENTS_ON_A_CATEGORY" );
        field.setAccessible( true );
        String strKey = (String) field.get( null );
        for ( Locale locale : new Locale [ ] {
                Locale.ENGLISH, Locale.FRENCH
        } )
        {
            String strMessage = I18nService.getLocalizedString( strKey, new Object [ ] {
                    VICTIM_LAST_NAME
            }, locale );
            assertFalse( strMessage.isEmpty( ), strKey );
            assertFalse( strMessage, strMessage.contains( VICTIM_LAST_NAME ) );
        }
    }

    // ------------------------------------------------------------------ A03-4

    /**
     * The cancellation page of the front office does not show the answers to the questions of the back office only
     *
     * @throws Exception
     *             if the page cannot be built
     */
    @Test
    public void testCancellationPageHidesTheAnswersOfTheBackOffice( ) throws Exception
    {
        int nIdForm = createForm( );
        Entry entryFront = createEntry( nIdForm, "Front question", false );
        Entry entryBack = createEntry( nIdForm, "Agent note", true );
        LocalDateTime start = nextTuesdayAt( 10 );
        Slot slot = SlotService.saveSlot( SlotTest.buildSlot( nIdForm, start, start.plusMinutes( 30 ), 1, 1, 0, 1, Boolean.TRUE, Boolean.TRUE ) );
        AppointmentDTO appointmentDTO = AppointmentTest.buildAppointmentDTO( nIdForm, slot, "cancel.backonly@test.fr", "Jean", "Dupont",
                start.toLocalTime( ), start.toLocalTime( ).plusMinutes( 30 ), 1 );
        List<Response> listResponse = new ArrayList<>( );
        listResponse.add( response( entryFront, "FRONTVALUE42" ) );
        listResponse.add( response( entryBack, "BACKSECRET42" ) );
        appointmentDTO.setListResponse( listResponse );
        int nIdAppointment = AppointmentService.saveAppointment( appointmentDTO );
        _listIdAppointment.add( nIdAppointment );

        MockHttpServletRequest request = new MockHttpServletRequest( );
        LocalVariables.setLocal( null, request, new MockHttpServletResponse( ) );
        request.addParameter( "refAppointment", AppointmentService.findAppointmentById( nIdAppointment ).getReference( ) );
        XPage page = app( ).getViewCancelAppointment( request );

        assertTrue( page.getContent( ), page.getContent( ).contains( "FRONTVALUE42" ) );
        assertFalse( page.getContent( ), page.getContent( ).contains( "BACKSECRET42" ) );
    }

    // ------------------------------------------------------------------ helpers

    private int createForm( )
    {
        AppointmentFormDTO appointmentForm = FormServiceTest.buildAppointmentForm( );
        appointmentForm.setActiveAuthentication( false );
        int nIdForm = FormService.createAppointmentForm( appointmentForm );
        _listIdForm.add( nIdForm );
        return nIdForm;
    }

    private Entry createEntry( int nIdForm, String strTitle, boolean bOnlyDisplayInBack )
    {
        Entry entry = new Entry( );
        entry.setIdResource( nIdForm );
        entry.setResourceType( AppointmentFormDTO.RESOURCE_TYPE );
        entry.setTitle( strTitle );
        entry.setEntryType( EntryTypeHome.findByPrimaryKey( ID_TYPE_TEXT ) );
        entry.setOnlyDisplayInBack( bOnlyDisplayInBack );
        int nIdEntry = EntryHome.create( entry );
        _listIdEntry.add( nIdEntry );
        return EntryHome.findByPrimaryKey( nIdEntry );
    }

    private static Response response( Entry entry, String strValue )
    {
        Response response = new Response( );
        response.setEntry( entry );
        response.setResponseValue( strValue );
        response.setToStringValueResponse( strValue );
        return response;
    }

    private static LocalDateTime nextTuesdayAt( int nHour )
    {
        // At least two days ahead: the form asks for 30 hours before an appointment, a Tuesday seen from a Monday is too close
        return LocalDate.now( ).plusDays( 2 ).with( TemporalAdjusters.next( DayOfWeek.TUESDAY ) ).atTime( LocalTime.of( nHour, 0 ) );
    }

    private static MockHttpServletRequest formRequest( int nIdForm, LocalDateTime start )
    {
        MockHttpServletRequest request = new MockHttpServletRequest( );
        LocalVariables.setLocal( null, request, new MockHttpServletResponse( ) );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        request.addParameter( PARAMETER_STARTING_DATE_TIME, start.toString( ) );
        return request;
    }

    private static AppointmentApp app( )
    {
        return CDI.current( ).select( AppointmentApp.class ).get( );
    }

    private static Object getAppField( String strField ) throws ReflectiveOperationException
    {
        Field field = AppointmentApp.class.getDeclaredField( strField );
        field.setAccessible( true );
        return field.get( ( (WeldClientProxy) app( ) ).getMetadata( ).getContextualInstance( ) );
    }

    private static void setAppField( String strField, Object value ) throws ReflectiveOperationException
    {
        Field field = AppointmentApp.class.getDeclaredField( strField );
        field.setAccessible( true );
        field.set( ( (WeldClientProxy) app( ) ).getMetadata( ).getContextualInstance( ), value );
    }

    private static AppointmentDTO getNotValidatedAppointment( ) throws ReflectiveOperationException
    {
        return (AppointmentDTO) getAppField( "_notValidatedAppointment" );
    }

    @SuppressWarnings( "unchecked" )
    private static Set<Integer> getHeldSlots( ) throws ReflectiveOperationException
    {
        return (Set<Integer>) getAppField( "_setHeldSlots" );
    }
}
