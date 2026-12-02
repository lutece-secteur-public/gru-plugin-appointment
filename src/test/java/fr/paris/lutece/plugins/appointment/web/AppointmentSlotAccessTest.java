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

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.planning.TimeSlot;
import fr.paris.lutece.plugins.appointment.business.planning.WorkingDay;
import fr.paris.lutece.plugins.appointment.business.rule.ReservationRuleHome;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.service.AppointmentResourceIdService;
import fr.paris.lutece.plugins.appointment.service.ReservationRuleService;
import fr.paris.lutece.plugins.appointment.service.SlotService;
import fr.paris.lutece.plugins.appointment.service.WorkingDayService;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;

/**
 * The typical weeks, time slots, specific slots and annual calendar of a form: the object designated by id must belong to the checked form
 */
public class AppointmentSlotAccessTest extends AbstractBackOfficeAccessTest
{
    private static final String PARAMETER_ID_FORM = "id_form";
    private static final String PARAMETER_ID_RULE = "id_reservation_rule";

    private static int ruleOf( int nIdForm )
    {
        return ReservationRuleService.findListReservationRule( nIdForm ).get( 0 ).getIdReservationRule( );
    }

    private static TimeSlot timeSlotOf( int nIdRule )
    {
        return WorkingDayService.findListWorkingDayByWeekDefinitionRule( nIdRule ).stream( ).map( WorkingDay::getListTimeSlot )
                .filter( list -> !list.isEmpty( ) ).findFirst( ).orElseThrow( ).get( 0 );
    }

    /**
     * A rule of another form cannot be removed through the checked form
     */
    @Test
    public void testRemoveRuleOfAnotherForm( ) throws Exception
    {
        int nIdFormAllowed = createForm( "Allowed form", null );
        int nIdFormOther = createForm( "Other form", null );
        int nIdRuleOther = ruleOf( nIdFormOther );
        grant( nIdFormAllowed, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdFormAllowed ) );
        request.addParameter( PARAMETER_ID_RULE, String.valueOf( nIdRuleOther ) );
        TypicalWeekJspBean instance = bean( TypicalWeekJspBean.class, request );

        assertRefused( ( ) -> instance.doRemoveParameter( request ) );
        assertNotNull( ReservationRuleHome.findByPrimaryKey( nIdRuleOther ), "the rule of the other form must not be removed" );
    }

    /**
     * A time slot of another form is refused, with the rule of the checked form or with its own rule
     */
    @Test
    public void testTimeSlotOfAnotherForm( ) throws Exception
    {
        int nIdFormAllowed = createForm( "Allowed form", null );
        int nIdFormOther = createForm( "Other form", null );
        int nIdRuleAllowed = ruleOf( nIdFormAllowed );
        int nIdRuleOther = ruleOf( nIdFormOther );
        TimeSlot timeSlotOther = timeSlotOf( nIdRuleOther );
        grant( nIdFormAllowed, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );

        for ( int nIdRule : new int [ ] {
                nIdRuleAllowed, nIdRuleOther
        } )
        {
            MockHttpServletRequest request = request( ROLE );
            request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdFormAllowed ) );
            request.addParameter( PARAMETER_ID_RULE, String.valueOf( nIdRule ) );
            request.addParameter( "id_time_slot", String.valueOf( timeSlotOther.getIdTimeSlot( ) ) );
            TypicalWeekJspBean instance = bean( TypicalWeekJspBean.class, request );
            assertRefused( ( ) -> instance.getViewModifyTimeSlot( request ) );
        }
    }

    /**
     * A time slot of the checked form is still shown
     */
    @Test
    public void testTimeSlotOfTheForm( ) throws Exception
    {
        int nIdForm = createForm( "Allowed form", null );
        int nIdRule = ruleOf( nIdForm );
        grant( nIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        request.addParameter( PARAMETER_ID_RULE, String.valueOf( nIdRule ) );
        request.addParameter( "id_time_slot", String.valueOf( timeSlotOf( nIdRule ).getIdTimeSlot( ) ) );
        TypicalWeekJspBean instance = bean( TypicalWeekJspBean.class, request );

        assertAllowed( ( ) -> instance.getViewModifyTimeSlot( request ) );
    }

    /**
     * A specific slot of another form can be neither shown nor modified
     */
    @Test
    public void testSpecificSlotOfAnotherForm( ) throws Exception
    {
        int nIdFormAllowed = createForm( "Allowed form", null );
        int nIdFormOther = createForm( "Other form", null );
        Slot slotOther = createSlot( nIdFormOther );
        grant( nIdFormAllowed, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdFormAllowed ) );
        request.addParameter( "id_slot", String.valueOf( slotOther.getIdSlot( ) ) );
        request.addParameter( "is_open", "false" );
        request.addParameter( "max_capacity", "1" );
        request.addParameter( "ending_time", slotOther.getEndingDateTime( ).toLocalTime( ).toString( ) );
        request.addParameter( "shift_slot", "false" );
        SpecificWeekJspBean instance = bean( SpecificWeekJspBean.class, request );
        writeField( instance, SpecificWeekJspBean.class, "_slot", null );

        assertRefused( ( ) -> instance.getViewModifySlot( request ) );
        assertRefused( ( ) -> instance.doModifySlot( request ) );
        assertTrue( SlotService.findSlotById( slotOther.getIdSlot( ) ).getIsOpen( ), "the slot of the other form must stay open" );
    }

    /**
     * The annual calendar applies only a typical week of the checked form
     */
    @Test
    public void testAssignWeekOfAnotherForm( ) throws Exception
    {
        int nIdFormAllowed = createForm( "Allowed form", null );
        int nIdFormOther = createForm( "Other form", null );
        grant( nIdFormAllowed, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdFormAllowed ) );
        request.addParameter( PARAMETER_ID_RULE, String.valueOf( ruleOf( nIdFormOther ) ) );
        request.addParameter( "date_of_apply", LocalDate.now( ).plusYears( 1 ).toString( ) );
        request.addParameter( "ending_date_of_apply", LocalDate.now( ).plusYears( 1 ).plusDays( 6 ).toString( ) );
        AppointmentAnnualCalendarJspBean instance = bean( AppointmentAnnualCalendarJspBean.class, request );

        assertRefused( ( ) -> instance.doAssignWeek( request ) );
    }

    /**
     * The screen of a new typical week (rule 0), where a refused creation goes back, is still shown for the checked form
     */
    @Test
    public void testNewTypicalWeekScreenOfTheForm( ) throws Exception
    {
        int nIdForm = createForm( "Allowed form", null );
        grant( nIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        request.addParameter( PARAMETER_ID_RULE, "0" );
        TypicalWeekJspBean instance = bean( TypicalWeekJspBean.class, request );

        assertAllowed( ( ) -> instance.getViewManageTypicalWeek( request ) );
    }

    /**
     * The typical week of a form of another workgroup is refused, even with every permission
     */
    @Test
    public void testTypicalWeekOfAnotherWorkgroup( ) throws Exception
    {
        int nIdForm = createForm( "Workgroup form", WORKGROUP_OTHER );
        MockHttpServletRequest request = request( ROLE_SUPER_ADMIN );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        request.addParameter( PARAMETER_ID_RULE, String.valueOf( ruleOf( nIdForm ) ) );
        TypicalWeekJspBean instance = bean( TypicalWeekJspBean.class, request );
        SpecificWeekJspBean specificWeek = bean( SpecificWeekJspBean.class, request );

        assertRefused( ( ) -> instance.getViewManageTypicalWeek( request ) );
        assertRefused( ( ) -> specificWeek.getViewManageSpecificWeek( request ) );
    }
}
