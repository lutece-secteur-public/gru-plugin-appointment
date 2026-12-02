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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import fr.paris.lutece.plugins.appointment.service.AppointmentResourceIdService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.plugins.genericattributes.business.Entry;
import fr.paris.lutece.plugins.genericattributes.business.EntryHome;
import fr.paris.lutece.plugins.genericattributes.business.EntryType;
import fr.paris.lutece.plugins.genericattributes.business.Field;
import fr.paris.lutece.plugins.genericattributes.business.FieldHome;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;
import fr.paris.lutece.test.mocks.MockHttpServletResponse;

/**
 * The questions and answer choices designated by id belong to a form on which the user has the permission to modify
 */
public class AppointmentEntryAccessTest extends AbstractBackOfficeAccessTest
{
    private static final int ID_ENTRY_TYPE = 124;
    private final List<Integer> _listIdEntry = new ArrayList<>( );

    @AfterEach
    public void removeEntries( )
    {
        _listIdEntry.forEach( EntryHome::remove );
        _listIdEntry.clear( );
    }

    private int createEntry( int nIdForm )
    {
        EntryType entryType = new EntryType( );
        entryType.setIdType( ID_ENTRY_TYPE );
        Entry entry = new Entry( );
        entry.setIdResource( nIdForm );
        entry.setResourceType( AppointmentFormDTO.RESOURCE_TYPE );
        entry.setTitle( "bo access question" );
        entry.setEntryType( entryType );
        int nIdEntry = EntryHome.create( entry );
        _listIdEntry.add( nIdEntry );
        return nIdEntry;
    }

    private static int createField( int nIdEntry )
    {
        Field field = new Field( );
        field.setParentEntry( EntryHome.findByPrimaryKey( nIdEntry ) );
        field.setTitle( "A" );
        field.setValue( "a" );
        field.setCode( "answer_choice" );
        return FieldHome.create( field );
    }

    /**
     * A question of another form is refused, with or without the id of the checked form
     */
    @Test
    public void testEntryOfAnotherForm( ) throws Exception
    {
        int nIdFormAllowed = createForm( "Allowed form", null );
        int nIdFormOther = createForm( "Other form", null );
        int nIdEntryOther = createEntry( nIdFormOther );
        grant( nIdFormAllowed, AppointmentResourceIdService.PERMISSION_MODIFY_FORM );

        for ( boolean bWithForm : new boolean [ ] {
                true, false
        } )
        {
            MockHttpServletRequest request = request( ROLE );
            request.addParameter( "view", "getModifyEntry" );
            request.addParameter( "id_entry", String.valueOf( nIdEntryOther ) );
            if ( bWithForm )
            {
                request.addParameter( "id_form", String.valueOf( nIdFormAllowed ) );
            }
            AppointmentFormEntryJspBean instance = bean( AppointmentFormEntryJspBean.class, request );
            assertRefused( ( ) -> instance.processController( request, new MockHttpServletResponse( ) ) );
        }
    }

    /**
     * A question of the form the user may modify is still shown
     */
    @Test
    public void testEntryOfTheForm( ) throws Exception
    {
        int nIdForm = createForm( "Allowed form", null );
        int nIdEntry = createEntry( nIdForm );
        grant( nIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_FORM );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( "view", "getModifyEntry" );
        request.addParameter( "id_entry", String.valueOf( nIdEntry ) );
        AppointmentFormEntryJspBean instance = bean( AppointmentFormEntryJspBean.class, request );

        assertAllowed( ( ) -> instance.processController( request, new MockHttpServletResponse( ) ) );
    }

    /**
     * An answer choice of a question of another form is refused
     */
    @Test
    public void testFieldOfAnotherForm( ) throws Exception
    {
        int nIdFormAllowed = createForm( "Allowed form", null );
        int nIdFormOther = createForm( "Other form", null );
        int nIdFieldOther = createField( createEntry( nIdFormOther ) );
        grant( nIdFormAllowed, AppointmentResourceIdService.PERMISSION_MODIFY_FORM );
        MockHttpServletRequest request = request( ROLE );
        request.addParameter( "view", "getModifyField" );
        request.addParameter( "id_field", String.valueOf( nIdFieldOther ) );
        request.addParameter( "id_form", String.valueOf( nIdFormAllowed ) );
        AppointmentFormFieldJspBean instance = bean( AppointmentFormFieldJspBean.class, request );

        assertRefused( ( ) -> instance.processController( request, new MockHttpServletResponse( ) ) );
    }
}
