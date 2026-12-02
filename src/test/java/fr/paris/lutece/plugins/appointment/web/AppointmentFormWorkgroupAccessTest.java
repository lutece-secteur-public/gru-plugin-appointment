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

import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.business.message.FormMessage;
import fr.paris.lutece.plugins.appointment.business.message.FormMessageHome;
import fr.paris.lutece.plugins.appointment.service.AppointmentResourceIdService;
import fr.paris.lutece.plugins.appointment.service.FormMessageService;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;

/**
 * The pages and actions of a form check the workgroup of the form, and write the rows of the checked form only
 */
public class AppointmentFormWorkgroupAccessTest extends AbstractBackOfficeAccessTest
{
    private static final String PARAMETER_ID_FORM = "id_form";

    /**
     * Every page and action of a form of another workgroup is refused, even with every permission
     */
    @Test
    public void testFormOfAnotherWorkgroup( ) throws Exception
    {
        int nIdForm = createForm( "Workgroup form", WORKGROUP_OTHER );
        MockHttpServletRequest request = request( ROLE_SUPER_ADMIN );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        AppointmentFormJspBean instance = bean( AppointmentFormJspBean.class, request );

        assertRefused( ( ) -> instance.getModifyAppointmentForm( request ) );
        assertRefused( ( ) -> instance.getModifyAppointmentFormMessages( request ) );
        assertRefused( ( ) -> instance.doModifyAppointmentFormMessages( request ) );
        assertRefused( ( ) -> instance.getConfirmRemoveAppointmentForm( request ) );
        assertRefused( ( ) -> instance.doRemoveAppointmentForm( request ) );
        assertRefused( ( ) -> instance.doChangeFormActivation( request ) );
        assertRefused( ( ) -> instance.doCopyAppointmentForm( request ) );
        Form form = FormService.findFormLightByPrimaryKey( nIdForm );
        assertNotNull( form, "the form must not be removed" );
    }

    /**
     * A form of no workgroup stays open to the permissions
     */
    @Test
    public void testFormWithoutWorkgroup( ) throws Exception
    {
        int nIdForm = createForm( "Open form", null );
        MockHttpServletRequest request = request( ROLE_SUPER_ADMIN );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        AppointmentFormJspBean instance = bean( AppointmentFormJspBean.class, request );

        assertAllowed( ( ) -> instance.getModifyAppointmentForm( request ) );
        assertAllowed( ( ) -> instance.getModifyAppointmentFormMessages( request ) );
    }

    /**
     * The messages saved are the row of the checked form, whatever the identifiers posted
     */
    @Test
    public void testMessagesWriteTheRowOfTheCheckedForm( ) throws Exception
    {
        int nIdFormAllowed = createForm( "Allowed form", null );
        int nIdFormOther = createForm( "Other form", null );
        grant( nIdFormAllowed, AppointmentResourceIdService.PERMISSION_MODIFY_FORM );
        FormMessage messageOther = FormMessageService.findFormMessageByIdForm( nIdFormOther );
        String strTitleOther = messageOther.getCalendarTitle( );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdFormAllowed ) );
        request.addParameter( "id_form_message", String.valueOf( messageOther.getIdFormMessage( ) ) );
        request.addParameter( "idForm", String.valueOf( nIdFormOther ) );
        request.addParameter( "calendarTitle", "probe title" );
        AppointmentFormJspBean instance = bean( AppointmentFormJspBean.class, request );

        assertAllowed( ( ) -> instance.doModifyAppointmentFormMessages( request ) );

        FormMessage messageOtherAfter = FormMessageHome.findByPrimaryKey( messageOther.getIdFormMessage( ) );
        assertEquals( nIdFormOther, messageOtherAfter.getIdForm( ) );
        assertEquals( strTitleOther, messageOtherAfter.getCalendarTitle( ) );
        assertEquals( "probe title", FormMessageService.findFormMessageByIdForm( nIdFormAllowed ).getCalendarTitle( ) );
    }
}
