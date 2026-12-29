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
package fr.paris.lutece.plugins.appointment.service;

import fr.paris.lutece.portal.service.util.RepeatedErrorLog;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;

import fr.paris.lutece.plugins.appointment.business.comment.Comment;
import fr.paris.lutece.plugins.appointment.business.comment.CommentHome;
import fr.paris.lutece.plugins.appointment.business.comment.CommentNotificationConfig;
import fr.paris.lutece.plugins.appointment.business.comment.CommentNotificationConfig.NotificationType;
import fr.paris.lutece.plugins.appointment.business.comment.CommentNotificationHome;
import fr.paris.lutece.plugins.appointment.business.comment.CommentNotificationLog;
import fr.paris.lutece.plugins.appointment.business.comment.CommentNotificationLogHome;
import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.web.dto.CommentDTO;
import fr.paris.lutece.portal.business.mailinglist.Recipient;
import fr.paris.lutece.portal.business.user.AdminUser;
import fr.paris.lutece.portal.business.user.AdminUserHome;
import fr.paris.lutece.portal.service.editor.RichTextContentService;
import fr.paris.lutece.portal.service.editor.RichTextParsingException;
import fr.paris.lutece.portal.service.mail.MailService;
import fr.paris.lutece.portal.service.mailinglist.AdminMailingListService;
import fr.paris.lutece.portal.service.template.AppTemplateService;
import fr.paris.lutece.portal.service.template.HtmlMarkup;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import fr.paris.lutece.portal.service.util.AppPropertiesService;

public class CommentService
{
    private static final Logger LOGGER = LogManager.getLogger( );
    private static final RepeatedErrorLog CONTENT_ERRORS = new RepeatedErrorLog( LOGGER );
    // TEMPLATES
    private static final String TEMPLATE_TASK_NOTIFY_MAIL = "admin/plugins/appointment/notification/task_notify_comment_mail.html";

    // MARKS
    private static final String MARK_MESSAGE = "message";
    private static final String MARK_COMMENT = "comment";
    private static final String MARK_CREATION_DATE = "creation_date";
    private static final String MARK_FORM_ID = "form_id";
    private static final String MARK_FORM_TITLE = "form_title";
    private static final String MARK_CREATOR_USER_NAME = "creator_user_name";
    private static final String MARK_DATE_END_VALIDITY = "date_end_validity";
    private static final String MARK_TIME_END_VALIDITY = "time_end_validity";
    private static final String MARK_DATE_START_VALIDITY = "date_start_validity";
    private static final String MARK_TIME_START_VALIDITY = "time_start_validity";

    // PROPERTIES
    private static final String PROPERTY_NOTIFICATION_NB_DAYS = "appointment.commentNotification.nbDays";

    // CONSTANTS
    private static final int DEFAULT_NOTIFICATION_NB_DAYS = 7;

    private CommentService( )
    {

    }

    /**
     * fin List Comments between two dates
     * 
     * @param startingDate
     *            the date start
     * @param endingDate
     *            the date end
     * @returnThe list of the comments
     */
    public static List<Comment> finListComments( Date startingDate, Date endingDate, int nIdForm )
    {

        return CommentHome.selectCommentsList( startingDate, endingDate, nIdForm );
    }

    /**
     * fin List Comments between two dates
     * 
     * @param startingDate
     *            the date start
     * @param endingDate
     *            the date end
     * @returnThe list of the comments
     */
    public static List<Comment> findListCommentsInclusive( Date startingDate, Date endingDate, int nIdForm )
    {

        return CommentHome.selectCommentsListInclusive( startingDate, endingDate, nIdForm );
    }

    /**
     * Create an instance of the comment class and notify the mailing list
     * 
     * @param comment
     *            The instance of the Comment which contains the informations to store
     * @param idMailingList
     *            the mailing list id to notify
     * @return The instance of comment which has been created with its primary key.
     */
    public static Comment createAndNotifyMailingList( Comment comment, int idMailingList, Locale locale )
    {
        CommentHome.create( comment );
        sendNotification( comment, idMailingList, NotificationType.CREATE, locale );

        return comment;
    }

    /**
     * Update of the comment which is specified in parameter and notify the mailing list
     * 
     * @param comment
     *            The instance of the Comment which contains the data to store
     * @param idMailingList
     *            the mailing list id to notify
     * 
     * @return The instance of the comment which has been updated
     */
    public static Comment updateAndNotifyMailingList( Comment comment, int idMailingList, Locale locale )
    {
        CommentHome.update( comment );
        sendNotification( comment, idMailingList, NotificationType.UPDATE, locale );

        return comment;
    }

    /**
     * Remove the comment whose identifier is specified in parameter and notify the mailing list
     * 
     * @param nKey
     *            The comment Id
     * @param idMailingList
     *            the mailing list id to notify
     */
    public static void removeAndNotifyMailingList( int nKey, int idMailingList, Locale locale )
    {
        Comment comment = CommentHome.findByPrimaryKey( nKey );
        sendNotification( comment, idMailingList, NotificationType.DELETE, locale );

        CommentHome.remove( nKey );
    }

    /**
     * 
     * @param comment
     * @param idMailingList
     *            the mailing list id to notify
     * @param locale
     */
    public static void sendNotification( Comment comment, int idMailingList, NotificationType type, Locale locale )
    {

        CommentNotificationConfig config = CommentNotificationHome.loadCommentNotificationConfigByType( type.name( ) );

        if ( config != null )
        {
            logNotification( comment, type );
        }

        if ( config != null && idMailingList != -1 )
        {

            String strSenderEmail = MailService.getNoReplyEmail( );
            Collection<Recipient> listRecipients = AdminMailingListService.getRecipients( idMailingList );
            String strContent = buildNotificationContent( comment, config, locale );
            // Send Mail
            for ( Recipient recipient : listRecipients )
            {
                // Build the mail message
                MailService.sendMailHtml( recipient.getEmail( ), config.getSenderName( ), strSenderEmail, config.getSubject( ), strContent );
            }
        }

    }

    /**
     * Build the HTML body of the notification of a comment. The message of the configuration is the source of a template, typed in the rich text
     * editor: it is written as it is by the mail template, then rendered with the comment, whose rich text is given as sanitized markup
     *
     * @param comment
     *            the comment
     * @param config
     *            the notification configuration
     * @param locale
     *            the locale
     * @return the HTML body of the mail
     */
    static String buildNotificationContent( Comment comment, CommentNotificationConfig config, Locale locale )
    {
        Map<String, Object> model = fillModel( comment, config );
        String strTemplateSource = AppTemplateService.getTemplate( TEMPLATE_TASK_NOTIFY_MAIL, locale, model ).getHtml( );

        return AppTemplateService.getTemplateFromStringFtl( strTemplateSource, locale, model ).getHtml( );
    }

    /**
     * Keep a notification of a comment, shown in the notification zone of the admin header, and forget the ones older
     * than the period they are shown
     *
     * @param comment
     *            the comment
     * @param type
     *            the type of the notification
     */
    private static void logNotification( Comment comment, NotificationType type )
    {
        CommentNotificationLog notification = new CommentNotificationLog( );
        notification.setType( type );
        notification.setIdForm( comment.getIdForm( ) );
        notification.setIdComment( comment.getId( ) );
        notification.setComment( comment.getComment( ) );
        notification.setCreatorUserName( comment.getCreatorUserName( ) );
        notification.setStartingValidityDate( comment.getStartingValidityDate( ) );
        notification.setEndingValidityDate( comment.getEndingValidityDate( ) );
        notification.setDateNotification( Timestamp.valueOf( LocalDateTime.now( ) ) );

        CommentNotificationLogHome.removeBefore( getNotificationStartDate( ) );
        CommentNotificationLogHome.create( notification );
    }

    /**
     * The date of the oldest comment notification shown: the notifications are kept and shown for
     * the number of days of the property appointment.commentNotification.nbDays (7 by default)
     *
     * @return the date
     */
    public static Timestamp getNotificationStartDate( )
    {
        int nNbDays = AppPropertiesService.getPropertyInt( PROPERTY_NOTIFICATION_NB_DAYS, DEFAULT_NOTIFICATION_NB_DAYS );

        return Timestamp.valueOf( LocalDateTime.now( ).minusDays( nNbDays ) );
    }

    public static List<CommentDTO> buildCommentDTO( List<Comment> listComment )
    {

        List<CommentDTO> listComments = new ArrayList<>( );
        List<Form> listFom = FormService.findAllForms( );
        Collection<AdminUser> listAdminUser = AdminUserHome.findUserList( );
        AdminUser user = null;
        Form frm = null;
        for ( Comment comment : listComment )
        {
            CommentDTO commentDTO = new CommentDTO( );
            commentDTO.setId( comment.getId( ) );
            commentDTO.setComment( comment.getComment( ) );
            commentDTO.setCreationDate( comment.getCreationDate( ) );
            commentDTO.setCreatorUserName( comment.getCreatorUserName( ) );
            commentDTO.setEndingValidityDate( comment.getEndingValidityDate( ) );
            commentDTO.setEndingValidityTime( comment.getEndingValidityTime( ) );
            commentDTO.setIdForm( comment.getIdForm( ) );
            commentDTO.setStartingValidityDate( comment.getStartingValidityDate( ) );
            commentDTO.setStartingValidityTime( comment.getStartingValidityTime( ) );

            frm = listFom.stream( ).filter( form -> form.getIdForm( ) == comment.getIdForm( ) ).findAny( ).orElse( null );
            user = listAdminUser.stream( ).filter( usr -> usr.getAccessCode( ).equals( comment.getCreatorUserName( ) ) ).findAny( ).orElse( null );
            if ( frm != null )
            {
                commentDTO.setFormTitle( frm.getTitle( ) );
            }
            if ( user != null )
            {
                commentDTO.setUserFirstName( user.getFirstName( ) );
                commentDTO.setUserLastName( user.getLastName( ) );
            }
            listComments.add( commentDTO );
        }

        return listComments;
    }

    /**
     * Get a model to generate email content for a given comment and a given task.
     * 
     * @param comment
     *            The comment
     * @param locale
     *            The locale
     * @return The model with data
     */
    private static Map<String, Object> fillModel( Comment comment, CommentNotificationConfig config )
    {
        Map<String, Object> model = new HashMap<>( );
        Form form = FormService.findFormLightByPrimaryKey( comment.getIdForm( ) );

        AdminUser user = AdminUserHome.findUserByLogin( comment.getCreatorUserName( ) );
        StringBuilder builder = new StringBuilder( );
        if ( user != null )
        {
            builder.append( user.getFirstName( ) ).append( StringUtils.SPACE ).append( user.getLastName( ) );
        }
        else
        {
            // the account of the author was deleted: its login is kept by the comment
            builder.append( StringUtils.defaultString( comment.getCreatorUserName( ) ) );
        }
        model.put( MARK_COMMENT, RichTextContentService.getMarkup( comment.getComment( ) ) );
        model.put( MARK_CREATION_DATE, comment.getCreationDate( ).format( Utilities.getFormatter( ) ) );
        model.put( MARK_FORM_ID, form.getIdForm( ) );
        model.put( MARK_FORM_TITLE, form.getTitle( ) );
        model.put( MARK_CREATOR_USER_NAME, builder.toString( ) );
        model.put( MARK_DATE_END_VALIDITY, comment.getEndingValidityDate( ).format( Utilities.getFormatter( ) ) );
        model.put( MARK_TIME_END_VALIDITY, comment.getEndingValidityTime( ) );
        model.put( MARK_DATE_START_VALIDITY, comment.getStartingValidityDate( ).format( Utilities.getFormatter( ) ) );
        model.put( MARK_TIME_START_VALIDITY, comment.getStartingValidityTime( ) );
        String strMessage;
        try
        {
            // the message is the source of a template: converted, not sanitized (the sanitizer would encode its markers)
            strMessage = RichTextContentService.getTemplateSource( config.getMessage( ) );
        }
        catch( RichTextParsingException e )
        {
            CONTENT_ERRORS.errorWithoutMessages( "form." + comment.getIdForm( ),
                    "The message of the comment notification of the form " + comment.getIdForm( ) + " could not be converted, it is sent as it is", e );
            strMessage = StringUtils.defaultString( config.getMessage( ) );
        }
        model.put( MARK_MESSAGE, HtmlMarkup.of( strMessage ) );

        return model;
    }

}
