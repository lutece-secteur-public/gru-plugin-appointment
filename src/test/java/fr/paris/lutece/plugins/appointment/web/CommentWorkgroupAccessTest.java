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

import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.comment.Comment;
import fr.paris.lutece.plugins.appointment.business.comment.CommentHome;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;

/**
 * The comments of a form of another workgroup cannot be added, modified, removed or listed, even with every permission (LUT-35902 checks the
 * workgroup of the form on the other screens)
 */
public class CommentWorkgroupAccessTest extends AbstractBackOfficeAccessTest
{
    private static final String PARAMETER_ID_FORM = "id_form";
    private static final String PARAMETER_ID_COMMENT = "id_comment";
    private static final String COMMENT_OTHER = "CommentOfAnotherWorkgroup42";

    private Comment _comment;

    @AfterEach
    public void removeComment( )
    {
        if ( _comment != null && CommentHome.findByPrimaryKey( _comment.getId( ) ) != null )
        {
            CommentHome.remove( _comment.getId( ) );
        }
        _comment = null;
    }

    /**
     * Add, modify and remove a comment of a form of another workgroup: refused
     *
     * @throws Exception
     *             if the fixtures cannot be created
     */
    @Test
    public void testCommentOfAFormOfAnotherWorkgroup( ) throws Exception
    {
        int nIdForm = createForm( "Comment workgroup form", WORKGROUP_OTHER );
        _comment = createComment( nIdForm );
        MockHttpServletRequest request = request( ROLE_SUPER_ADMIN );
        request.addParameter( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        request.addParameter( PARAMETER_ID_COMMENT, String.valueOf( _comment.getId( ) ) );
        request.addParameter( "comment", "probe" );
        CommentJspBean instance = bean( CommentJspBean.class, request );

        assertRefused( ( ) -> instance.getViewAddComment( request ) );
        assertRefused( ( ) -> instance.doAddComment( request ) );
        assertRefused( ( ) -> instance.getViewModifyComment( request ) );
        assertRefused( ( ) -> instance.doModifyComment( request ) );
        assertRefused( ( ) -> instance.getConfirmRemoveComment( request ) );
        assertRefused( ( ) -> instance.doRemoveComment( request ) );

        Comment stored = CommentHome.findByPrimaryKey( _comment.getId( ) );
        assertNotNull( stored, "the comment must not be removed" );
        assertEquals( COMMENT_OTHER, stored.getComment( ) );
    }

    /**
     * The list of the comments does not show the comments of the forms of another workgroup
     *
     * @throws Exception
     *             if the fixtures cannot be created
     */
    @Test
    public void testListHidesTheCommentsOfAnotherWorkgroup( ) throws Exception
    {
        int nIdForm = createForm( "Comment workgroup form", WORKGROUP_OTHER );
        _comment = createComment( nIdForm );
        MockHttpServletRequest request = request( ROLE_SUPER_ADMIN );
        CommentJspBean instance = bean( CommentJspBean.class, request );

        String strHtml = instance.getManageComment( request );

        assertFalse( strHtml.contains( COMMENT_OTHER ), strHtml );
    }

    private static Comment createComment( int nIdForm )
    {
        Comment comment = new Comment( );
        comment.setIdForm( nIdForm );
        comment.setStartingValidityDate( LocalDate.now( ) );
        comment.setEndingValidityDate( LocalDate.now( ).plusDays( 5 ) );
        comment.setComment( COMMENT_OTHER );
        comment.setCreationDate( LocalDate.now( ) );
        comment.setCreatorUserName( "admin" );
        CommentHome.create( comment );
        return comment;
    }
}
