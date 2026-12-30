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

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;

/**
 * The page of a workflow action is in the back office, also when it is asked from the front office, which may have another url
 */
public class WorkflowActionUrlTest extends LuteceTestCase
{
    private static final String ADMIN_URL = "https://admin.example.test/site";
    private static final String PAGE = "/jsp/admin/plugins/appointment/ManageAppointments.jsp";

    @AfterEach
    public void clearUrl( )
    {
        System.clearProperty( "lutece.admin.prod.url" );
    }

    @Test
    public void testUrlOfTheBackOffice( )
    {
        System.setProperty( "lutece.admin.prod.url", ADMIN_URL );

        String strUrl = AppointmentJspBean.getUrlExecuteWorkflowAction( frontRequest( ), "9001", "12" );

        assertTrue( strUrl.startsWith( ADMIN_URL + PAGE ), strUrl );
    }

    @Test
    public void testUrlOfTheRequestWithoutProperty( )
    {
        String strUrl = AppointmentJspBean.getUrlExecuteWorkflowAction( frontRequest( ), "9001", "12" );

        assertTrue( strUrl.startsWith( "http://front.example.test" ) && strUrl.contains( PAGE ), strUrl );
    }

    private static MockHttpServletRequest frontRequest( )
    {
        MockHttpServletRequest request = new MockHttpServletRequest( );
        request.addHeader( "Host", "front.example.test" );
        request.setServletPath( "/jsp/site/plugins/workflow/modules/appointment/DoExecuteWorkflowAction.jsp" );

        return request;
    }
}
