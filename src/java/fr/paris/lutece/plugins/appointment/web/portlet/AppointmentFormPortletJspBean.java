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
package fr.paris.lutece.plugins.appointment.web.portlet;

import java.util.HashMap;
import java.util.Map;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletRequest;

import org.apache.commons.lang3.StringUtils;

import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.business.portlet.AppointmentFormPortlet;
import fr.paris.lutece.plugins.appointment.business.portlet.AppointmentFormPortletHome;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.portal.business.portlet.Portlet;
import fr.paris.lutece.portal.business.portlet.PortletHome;
import fr.paris.lutece.portal.service.message.AdminMessage;
import fr.paris.lutece.portal.service.message.AdminMessageService;
import fr.paris.lutece.util.ReferenceList;

/**
 * This class provides the user interface to manage AppointmentPortlet features
 * 
 * @author Laurent Payen
 *
 */
@RequestScoped
@Named
public class AppointmentFormPortletJspBean extends AbstractPortletJspBean
{
    /**
     * Serial version UID
     */
    private static final long serialVersionUID = 5342937491389478335L;

    // Marks
    private static final String MARK_LIST_APPOINTMENT_FORM = "refListAppointmentForm";

    // Parameters
    private static final String PARAMETER_FORM = "id_form";

    // Messages
    private static final String MESSAGE_ERROR_NO_APPOINTMENT_FORM_SELECTED = "appointment.message.error.noAppointmentFormSelected";

    /**
     * {@inheritDoc}
     */
    @Override
    protected Map<String, Object> getPortletModel( )
    {
        ReferenceList refListAppointmentForm = new ReferenceList( );

        for ( Form form : FormService.findAllActiveAndDisplayedOnPortletForms( ) )
        {
            refListAppointmentForm.addItem( form.getIdForm( ), form.getTitle( ) );
        }

        Map<String, Object> model = new HashMap<>( );
        model.put( MARK_LIST_APPOINTMENT_FORM, refListAppointmentForm );

        return model;
    }

    /**
     * {@inheritDoc} The form of the portlet stays in the list, even when it is no longer active or displayed on portlet: otherwise the browser
     * would post the first form of the list, and the portlet would silently show another form
     */
    @Override
    protected Map<String, Object> getPortletModel( Portlet portlet )
    {
        Map<String, Object> model = getPortletModel( );
        ReferenceList refListAppointmentForm = (ReferenceList) model.get( MARK_LIST_APPOINTMENT_FORM );
        int nIdForm = ( (AppointmentFormPortlet) portlet ).getIdAppointmentForm( );
        String strIdForm = String.valueOf( nIdForm );
        if ( refListAppointmentForm.stream( ).noneMatch( item -> strIdForm.equals( item.getCode( ) ) ) )
        {
            Form form = FormService.findFormLightByPrimaryKey( nIdForm );
            if ( form != null )
            {
                refListAppointmentForm.addItem( nIdForm, form.getTitle( ) );
            }
        }
        return model;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String doCreate( HttpServletRequest request )
    {
        if ( !getSecurityTokenService( ).validate( request, ACTION_CREATE_PORTLET ) )
        {
            return AdminMessageService.getMessageUrl( request, MESSAGE_INVALID_TOKEN, AdminMessage.TYPE_STOP );
        }

        AppointmentFormPortlet portlet = new AppointmentFormPortlet( );

        // recovers portlet specific attributes
        String strPageId = request.getParameter( PARAMETER_PAGE_ID );
        int nPageId = Integer.parseInt( strPageId );

        // the permission to create a portlet of this type, on a page in the perimeter of the user
        String strAccessErrorUrl = checkCreatePermission( request, nPageId );
        if ( strAccessErrorUrl != null )
        {
            return strAccessErrorUrl;
        }

        String strFormId = request.getParameter( PARAMETER_FORM );

        if ( StringUtils.isNotEmpty( strFormId ) && StringUtils.isNumeric( strFormId ) )
        {
            int nIdForm = Integer.parseInt( strFormId );
            portlet.setIdAppointmentForm( nIdForm );
        }
        else
        {
            return AdminMessageService.getMessageUrl( request, MESSAGE_ERROR_NO_APPOINTMENT_FORM_SELECTED, AdminMessage.TYPE_STOP );
        }

        // get portlet common attributes
        String strErrorUrl = setPortletCommonData( request, portlet );

        if ( strErrorUrl != null )
        {
            return strErrorUrl;
        }

        portlet.setPageId( nPageId );

        // Creates the portlet
        AppointmentFormPortletHome.getInstance( ).create( portlet );

        // Displays the page with the new Portlet
        return getPageUrl( nPageId );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String doModify( HttpServletRequest request )
    {
        if ( !getSecurityTokenService( ).validate( request, ACTION_MODIFY_PORTLET ) )
        {
            return AdminMessageService.getMessageUrl( request, MESSAGE_INVALID_TOKEN, AdminMessage.TYPE_STOP );
        }

        // fetches portlet attributes
        String strPortletId = request.getParameter( PARAMETER_PORTLET_ID );
        int nPortletId = Integer.parseInt( strPortletId );
        Portlet portletFound = PortletHome.findByPrimaryKey( nPortletId );

        // the permission to manage a portlet of this type, on its page and on the posted page, in the perimeter of the user
        String strAccessErrorUrl = checkModifyPermission( request, portletFound );
        if ( strAccessErrorUrl != null )
        {
            return strAccessErrorUrl;
        }
        AppointmentFormPortlet portlet = (AppointmentFormPortlet) portletFound;

        String strFormId = request.getParameter( PARAMETER_FORM );

        if ( StringUtils.isNotEmpty( strFormId ) && StringUtils.isNumeric( strFormId ) )
        {
            int nIdForm = Integer.parseInt( strFormId );
            portlet.setIdAppointmentForm( nIdForm );
        }
        else
        {
            return AdminMessageService.getMessageUrl( request, MESSAGE_ERROR_NO_APPOINTMENT_FORM_SELECTED, AdminMessage.TYPE_STOP );
        }

        // retrieve portlet common attributes
        String strErrorUrl = setPortletCommonData( request, portlet );

        if ( strErrorUrl != null )
        {
            return strErrorUrl;
        }

        // updates the portlet
        portlet.update( );

        // displays the page with the updated portlet
        return getPageUrl( portlet.getPageId( ) );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected String getPortletTypeId( )
    {
        return AppointmentFormPortletHome.getInstance( ).getPortletTypeId( );
    }
}
