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

import java.util.LinkedHashSet;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;

import fr.paris.lutece.plugins.appointment.service.AppointmentResourceIdService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.plugins.genericattributes.business.Entry;
import fr.paris.lutece.plugins.genericattributes.business.EntryHome;
import fr.paris.lutece.plugins.genericattributes.business.Field;
import fr.paris.lutece.plugins.genericattributes.business.FieldHome;
import fr.paris.lutece.portal.service.admin.AccessDeniedException;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Authorization of the requests of the controllers of the questions and of their choices: every question (id_entry, id_entry_group) and every
 * choice (id_field) designated by the request is walked up to its appointment form, and the user must hold the permission to modify this form and
 * belong to its workgroup. A question of another plugin (another resource type) is refused, and so is a question of another form than the one of
 * the request (id_form).
 */
final class EntryRequestAuthorization
{
    static final String PARAMETER_ID_FORM = "id_form";
    static final String [ ] PARAMETERS_ID_ENTRY = {
            "id_entry", "id_entry_group"
    };
    static final String PARAMETER_ID_FIELD = "id_field";

    private EntryRequestAuthorization( )
    {
    }

    /**
     * Checks the request
     *
     * @param request
     *            the request of a view or an action of the questions or of their choices
     * @throws AccessDeniedException
     *             if a question or a choice designated by the request is not one of an appointment form the user may modify
     */
    static void check( HttpServletRequest request ) throws AccessDeniedException
    {
        Set<Integer> setIdForms = getReferencedFormIds( request );
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );

        if ( StringUtils.isNotBlank( strIdForm ) && !setIdForms.isEmpty( ) )
        {
            int nIdForm = NumberUtils.toInt( strIdForm, -1 );

            if ( setIdForms.stream( ).anyMatch( nId -> nId != nIdForm ) )
            {
                throw new AccessDeniedException( "A question or a choice of the request is not one of the form " + strIdForm );
            }
        }

        if ( StringUtils.isNotBlank( strIdForm ) )
        {
            AbstractAppointmentJspBean.checkFormPermission( request, strIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_FORM );
        }

        for ( int nIdForm : setIdForms )
        {
            AbstractAppointmentJspBean.checkFormPermission( request, Integer.toString( nIdForm ), AppointmentResourceIdService.PERMISSION_MODIFY_FORM );
        }
    }

    /**
     * Gives the appointment forms of the questions and of the choices designated by the request
     *
     * @param request
     *            the request
     * @return the ids of the forms
     * @throws AccessDeniedException
     *             if a question designated is not a question of an appointment form
     */
    static Set<Integer> getReferencedFormIds( HttpServletRequest request ) throws AccessDeniedException
    {
        Set<Integer> setIdForms = new LinkedHashSet<>( );

        for ( String strParameter : PARAMETERS_ID_ENTRY )
        {
            for ( int nIdEntry : ids( request, strParameter ) )
            {
                addFormOfEntry( EntryHome.findByPrimaryKey( nIdEntry ), setIdForms );
            }
        }

        for ( int nIdField : ids( request, PARAMETER_ID_FIELD ) )
        {
            Field field = FieldHome.findByPrimaryKey( nIdField );

            if ( field != null && field.getParentEntry( ) != null )
            {
                addFormOfEntry( EntryHome.findByPrimaryKey( field.getParentEntry( ).getIdEntry( ) ), setIdForms );
            }
        }

        return setIdForms;
    }

    private static void addFormOfEntry( Entry entry, Set<Integer> setIdForms ) throws AccessDeniedException
    {
        if ( entry == null )
        {
            return;
        }

        if ( !AppointmentFormDTO.RESOURCE_TYPE.equals( entry.getResourceType( ) ) )
        {
            throw new AccessDeniedException( "Question " + entry.getIdEntry( ) + " is not a question of an appointment form" );
        }

        setIdForms.add( entry.getIdResource( ) );
    }

    private static int [ ] ids( HttpServletRequest request, String strParameter )
    {
        String [ ] values = request.getParameterValues( strParameter );

        if ( values == null )
        {
            return new int [ 0 ];
        }

        return java.util.Arrays.stream( values ).mapToInt( v -> NumberUtils.toInt( v, -1 ) ).filter( n -> n > 0 ).toArray( );
    }
}
