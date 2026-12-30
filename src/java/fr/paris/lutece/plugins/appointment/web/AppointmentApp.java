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

import fr.paris.lutece.portal.service.security.SecurityRefusalLog;
import fr.paris.lutece.portal.service.util.RepeatedErrorLog;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import jakarta.enterprise.context.SessionScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletRequest;

import fr.paris.lutece.portal.business.file.File;
import fr.paris.lutece.portal.service.security.ISecurityTokenService;
import fr.paris.lutece.portal.service.security.SecurityTokenService;
import org.apache.commons.codec.binary.Base64;
import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.display.CalendarButtonConfig;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentSlot;
import fr.paris.lutece.plugins.appointment.business.calendar.CalendarTemplate;
import fr.paris.lutece.plugins.appointment.business.calendar.CalendarTemplateHome;
import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.business.message.FormMessage;
import fr.paris.lutece.plugins.appointment.business.planning.WeekDefinition;
import fr.paris.lutece.plugins.appointment.business.rule.ReservationRule;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.exception.AppointmentSavedException;
import fr.paris.lutece.plugins.appointment.exception.SlotFullException;
import fr.paris.lutece.plugins.appointment.service.AppointmentResponseService;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.appointment.service.AppointmentUtilities;
import fr.paris.lutece.plugins.appointment.service.CalendarButtonService;
import fr.paris.lutece.plugins.appointment.service.EntryService;
import fr.paris.lutece.plugins.appointment.service.FormMessageService;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.service.ReservationRuleService;
import fr.paris.lutece.plugins.appointment.service.SlotSafeService;
import fr.paris.lutece.plugins.appointment.service.SlotService;
import fr.paris.lutece.plugins.appointment.service.UserService;
import fr.paris.lutece.plugins.appointment.service.Utilities;
import fr.paris.lutece.plugins.appointment.service.WeekDefinitionService;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentEvents;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentWorkflowActionEvent;
import fr.paris.lutece.plugins.appointment.service.upload.AppointmentAsynchronousUploadHandler;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFilterDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.plugins.genericattributes.business.Entry;
import fr.paris.lutece.plugins.genericattributes.business.GenericAttributeError;
import fr.paris.lutece.plugins.genericattributes.business.Response;
import fr.paris.lutece.plugins.genericattributes.service.file.GenericAttributeFileService;
import fr.paris.lutece.plugins.workflowcore.service.task.ITask;
import fr.paris.lutece.plugins.workflowcore.service.task.ITaskService;
import fr.paris.lutece.plugins.workflowcore.exception.ResourceWorkflowLockedException;
import fr.paris.lutece.portal.service.accesscontrol.AccessControlService;
import fr.paris.lutece.portal.service.admin.AccessDeniedException;
import fr.paris.lutece.portal.service.captcha.ICaptchaService;
import fr.paris.lutece.portal.service.util.BeanUtils;
import fr.paris.lutece.portal.service.i18n.I18nService;
import fr.paris.lutece.portal.service.image.ImageResource;
import fr.paris.lutece.portal.service.message.AdminMessage;
import fr.paris.lutece.portal.service.message.AdminMessageService;
import fr.paris.lutece.portal.service.message.SiteMessage;
import fr.paris.lutece.portal.service.message.SiteMessageException;
import fr.paris.lutece.portal.service.message.SiteMessageService;
import fr.paris.lutece.portal.service.security.LuteceUser;
import fr.paris.lutece.portal.service.security.SecurityService;
import fr.paris.lutece.portal.service.security.UserNotSignedException;
import fr.paris.lutece.portal.service.template.AppTemplateService;
import fr.paris.lutece.portal.service.template.HtmlMarkup;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import fr.paris.lutece.portal.service.util.AppPathService;
import fr.paris.lutece.portal.service.util.AppPropertiesService;
import fr.paris.lutece.portal.service.workflow.WorkflowService;
import fr.paris.lutece.portal.util.mvc.commons.annotations.Action;
import fr.paris.lutece.portal.util.mvc.commons.annotations.View;
import fr.paris.lutece.portal.util.mvc.utils.MVCMessage;
import fr.paris.lutece.portal.util.mvc.utils.MVCUtils;
import fr.paris.lutece.portal.util.mvc.xpage.MVCApplication;
import fr.paris.lutece.portal.util.mvc.xpage.annotations.Controller;
import fr.paris.lutece.portal.web.cdi.mvc.Models;
import fr.paris.lutece.portal.web.xpages.XPage;
import fr.paris.lutece.util.ErrorMessage;
import fr.paris.lutece.util.html.HtmlTemplate;
import fr.paris.lutece.util.http.SecurityUtil;
import fr.paris.lutece.util.url.UrlItem;

/**
 * This class provides a simple implementation of an Appointment XPage (On Front Office)
 *
 * @author Laurent Payen
 *
 */
@SessionScoped
@Named( "appointment.xpage.appointment" )
@Controller( xpageName = AppointmentApp.XPAGE_NAME, pageTitleI18nKey = AppointmentApp.MESSAGE_DEFAULT_PAGE_TITLE, pagePathI18nKey = AppointmentApp.MESSAGE_DEFAULT_PATH )
public class AppointmentApp extends MVCApplication
{
    private static final Logger LOGGER = LogManager.getLogger( );

    /**
     * Default page of XPages of this app
     */
    public static final String MESSAGE_DEFAULT_PATH = "appointment.name";

    /**
     * Default page title of XPages of this app
     */
    public static final String MESSAGE_DEFAULT_PAGE_TITLE = "appointment.appointmentApp.defaultTitle";

    /**
     * The name of the XPage
     */
    protected static final String XPAGE_NAME = "appointment";

    /**
     * Generated serial version UID
     */
    private static final long serialVersionUID = 5741361182728887387L;

    // Templates
    private static final String TEMPLATE_APPOINTMENT_FORM_LIST = "/skin/plugins/appointment/appointment_form_list.html";
    private static final String TEMPLATE_APPOINTMENT_FORM = "/skin/plugins/appointment/appointment_form.html";
    private static final String TEMPLATE_APPOINTMENT_FORM_RECAP = "/skin/plugins/appointment/appointment_form_recap.html";
    private static final String TEMPLATE_APPOINTMENT_CREATED = "skin/plugins/appointment/appointment_created.html";
    private static final String TEMPLATE_CANCEL_APPOINTMENT = "skin/plugins/appointment/cancel_appointment.html";
    private static final String TEMPLATE_APPOINTMENT_CANCELED = "skin/plugins/appointment/appointment_canceled.html";
    private static final String TEMPLATE_MY_APPOINTMENTS = "skin/plugins/appointment/my_appointments.html";
    private static final String TEMPLATE_HTML_CODE_FORM = "skin/plugins/appointment/html_code_form.html";
    private static final String TEMPLATE_HTML_CODE_NB_PLACES_TO_TAKE_FORM = "skin/plugins/appointment/appointment_nb_places_to_take_form.html";
    private static final String TEMPLATE_TASKS_FORM_WORKFLOW = "skin/plugins/appointment/tasks_form_workflow.html";
    private static final String TEMPLATE_ERROR_APPOINTMENT_REFERENCE = "skin/plugins/appointment/error_appointment_reference.html";

    // Views
    public static final String VIEW_APPOINTMENT_FORM = "getViewAppointmentForm";
    public static final String VIEW_APPOINTMENT_CALENDAR = "getViewAppointmentCalendar";
    private static final String VIEW_APPOINTMENT_FORM_LIST = "getViewFormList";
    private static final String VIEW_DISPLAY_RECAP_APPOINTMENT = "displayRecapAppointment";
    private static final String VIEW_GET_APPOINTMENT_CREATED = "getAppointmentCreated";
    private static final String VIEW_GET_APPOINTMENT_ICS = "getAppointmentIcs";
    private static final String VIEW_APPOINTMENT_CANCELED = "getAppointmentCanceled";
    private static final String VIEW_GET_MY_APPOINTMENTS = "getMyAppointments";
    private static final String VIEW_GET_VIEW_CANCEL_APPOINTMENT = "getViewCancelAppointment";
    private static final String VIEW_WORKFLOW_ACTION_FORM = "viewWorkflowActionForm";
    private static final String VIEW_CHANGE_DATE_APPOINTMENT = "viewChangeDateAppointment";

    // Actions
    private static final String ACTION_DO_VALIDATE_FORM = "doValidateForm";
    private static final String ACTION_DO_MAKE_APPOINTMENT = "doMakeAppointment";
    private static final String ACTION_DO_CANCEL_APPOINTMENT = "doCancelAppointment";
    private static final String ACTION_DO_PROCESS_WORKFLOW_ACTION = "doProcessWorkflowAction";

    // Parameters
    private static final String PARAMETER_STARTING_DATE_TIME = "starting_date_time";
    private static final String PARAMETER_ENDING_DATE_OF_DISPLAY = "ending_date_of_display";
    private static final String PARAMETER_STR_ENDING_DATE_OF_DISPLAY = "str_ending_date_of_display";
    private static final String PARAMETER_DATE_OF_DISPLAY = "date_of_display";
    private static final String PARAMETER_DAY_OF_WEEK = "dow";
    private static final String PARAMETER_HIDDEN_DAYS = "hidden_days";
    private static final String PARAMETER_ID_FORM = "id_form";
    private static final String PARAMETER_EVENTS = "events";
    private static final String PARAMETER_MIN_DURATION = "min_duration";
    private static final String PARAMETER_MIN_TIME = "min_time";
    private static final String PARAMETER_MAX_TIME = "max_time";
    private static final String PARAMETER_EMAIL = "email";
    private static final String PARAMETER_EMAIL_CONFIRMATION = "emailConfirm";
    private static final String PARAMETER_FIRST_NAME = "firstname";
    private static final String PARAMETER_LAST_NAME = "lastname";
    private static final String PARAMETER_NUMBER_OF_BOOKED_SEATS = "nbBookedSeats";
    private static final String PARAMETER_BACK = "back";
    private static final String PARAMETER_REF_APPOINTMENT = "refAppointment";
    private static final String PARAMETER_FROM_MY_APPOINTMENTS = "fromMyappointments";
    private static final String PARAMETER_REFERER = "referer";
    private static final String PARAMETER_WEEK_VIEW = "week_view";
    private static final String PARAMETER_DAY_VIEW = "day_view";
    private static final String PARAMETER_MODIFICATION_FORM = "mod";
    private static final String PARAMETER_MIN_DATE_OF_OPEN_DAY = "min_date_of_open_day";
    private static final String PARAMETER_MAX_DATE_OF_OPEN_DAY = "max_date_of_open_day";
    private static final String PARAMETER_IS_MODIFICATION = "is_modification";
    private static final String PARAMETER_NB_PLACE_TO_TAKE = "nbPlacesToTake";
    private static final String PARAMETER_ID_ACTION = "id_action";
    private static final String PARAMETER_MODIF_DATE = "modif_date";

    // Mark
    private static final String MARK_MODIFICATION_DATE_APPOINTMENT = "modifDateAppointment";
    private static final String MARK_NBPLACESTOTAKE = "nbPlacesToTake";
    private static final String MARK_MAX_NBPLACESTOTAKE = "maxNbPlacesToTake";
    private static final String MARK_INFOS = "infos";
    private static final String MARK_LOCALE = "locale";
    private static final String MARK_FORM = "form";
    private static final String MARK_USER = "user";
    private static final String MARK_FORM_MESSAGES = "formMessages";
    private static final String MARK_STR_ENTRY = "str_entry";
    private static final String MARK_APPOINTMENT = "appointment";
    private static final String MARK_LIST_ERRORS = "listAllErrors";
    private static final String MARK_PLACES = "nbplaces";
    private static final String MARK_DATE_APPOINTMENT = "dateAppointment";
    private static final String MARK_STARTING_TIME_APPOINTMENT = "startingTimeAppointment";
    private static final String MARK_ENDING_TIME_APPOINTMENT = "endingTimeAppointment";
    private static final String MARK_CALENDAR_BUTTON = "calendarButton";
    private static final String MARK_CALENDAR_LINKS = "calendarLinks";
    private static final String MARK_CALENDAR_EVENT = "calendarEvent";
    private static final String MARK_FORM_LIST = "form_list";
    private static final String MARK_FORM_HTML = "form_html";
    private static final String MARK_FORM_NB_PLACES_TO_TAKE_HTML = "mark_nb_places_to_take_form";
    private static final String MARK_FORM_ERRORS = "form_errors";
    private static final String MARK_FORM_CALENDAR_ERRORS = "formCalendarErrors";
    private static final String MARK_CAPTCHA = "captcha";
    private static final String MARK_REF = "%%REF%%";
    private static final String MARK_DATE_APP = "%%DATE%%";
    private static final String MARK_TIME_BEGIN = "%%HEURE_DEBUT%%";
    private static final String MARK_TIME_END = "%%HEURE_FIN%%";
    private static final String MARK_LIST_APPOINTMENTS = "list_appointments";
    private static final String MARK_BACK_URL = "backUrl";
    private static final String MARK_FROM_URL = "fromUrl";
    private static final String MARK_LIST_RESPONSE_RECAP_DTO = "listResponseRecapDTO";
    private static final String MARK_DATA = "data";
    private static final String MARK_BASE_64 = "base64";
    private static final String MARK_SEMI_COLON = ";";
    private static final String MARK_COMMA = ",";
    private static final String MARK_COLON = ":";
    private static final String MARK_ICONS = "icons";
    private static final String MARK_ICON_NULL = "NULL";
    private static final String MARK_APPOINTMENT_ALREADY_CANCELLED = "alreadyCancelled";
    private static final String MARK_NO_APPOINTMENT_WITH_THIS_REFERENCE = "noAppointmentWithThisReference";
    private static final String MARK_APPOINTMENT_PASSED = "appointmentPassed";
    private static final String MARK_TASKS_FORM = "tasks_form";
    private static final String MARK_LOCALE_DATE_TIME = "localeDateTime";
    private static final String MARK_USER_PREFERRED_NAME = "preferred_user_name";

    // Errors
    private static final String ERROR_MESSAGE_SLOT_FULL = "appointment.message.error.slotFull";
    private static final String ERROR_MESSAGE_CAPTCHA = "portal.admin.message.wrongCaptcha";
    private static final String ERROR_MESSAGE_NB_MIN_DAYS_BETWEEN_TWO_APPOINTMENTS = "appointment.validation.appointment.NbMinDaysBetweenTwoAppointments.error";
    private static final String ERROR_MESSAGE_NB_MAX_APPOINTMENTS_ON_A_PERIOD = "appointment.validation.appointment.NbMaxAppointmentsOnAPeriod.error";
    private static final String ERROR_MESSAGE_NB_MAX_APPOINTMENTS_ON_A_CATEGORY = "appointment.validation.appointment.NbMaxAppointmentsOnCategory.front.error";
    private static final String ERROR_MESSAGE_FORM_NOT_ACTIVE = "appointment.validation.appointment.formNotActive";
    private static final String ERROR_MESSAGE_NO_STARTING_VALIDITY_DATE = "appointment.validation.appointment.noStartingValidityDate";
    private static final String ERROR_MESSAGE_FORM_NO_MORE_VALID = "appointment.validation.appointment.formNoMoreValid";
    private static final String ERROR_MESSAGE_REPORT_APPOINTMENT = "appointment.message.error.report.appointment";
    private static final String ERROR_MESSAGE_NO_AVAILABLE_SLOT = "appointment.validation.appointment.noAvailableSlot";

    private static final String ERROR_MESSAGE_NB_PLACE_TO_TAKE_TO_BIG = "appointment.message.error.nbplacestotake.toobig";

    private static final String MESSAGE_ERROR_TOKEN = "Invalid security token";

    // Messages
    private static final String MESSAGE_CANCEL_APPOINTMENT_PAGE_TITLE = "appointment.cancelAppointment.pageTitle";
    private static final String MESSAGE_CONFIRM_WORKFLOW_ACTION = "appointment.message.confirmWorkflowAction";
    private static final String MESSAGE_PAGE_ACCESS_DENIED = "portal.site.message.pageAccessDenied";
    private static final String MESSAGE_MY_APPOINTMENTS_PAGE_TITLE = "appointment.myAppointments.name";
    private static final String MESSAGE_WF_ACTION_SUCESS = "appointment.wf.action.success";
    private static final String MESSAGE_ACTION_LOCKED = "appointment.message.error.actionLocked";
    private static final String MESSAGE_CANCEL_NOT_POSSIBLE = "appointment.message.error.cancelNotPossible";
    private static final String MESSAGE_WORKFLOW_ACTION_ERROR = "appointment.message.error.workflowAction";

    // Properties
    private static final String PROPERTY_USER_ATTRIBUTE_FIRST_NAME = "appointment.userAttribute.firstName";
    private static final String PROPERTY_USER_ATTRIBUTE_LAST_NAME = "appointment.userAttribute.lastName";
    private static final String PROPERTY_USER_ATTRIBUTE_PREFERED_NAME = "appointment.userAttribute.preferred_username";
    private static final String PROPERTY_USER_ATTRIBUTE_EMAIL = "appointment.userAttribute.email";
    private static final String AGENDA_WEEK = "agendaWeek";
    private static final String BASIC_WEEK = "basicWeek";
    private static final String AGENDA_DAY = "agendaDay";
    private static final String BASIC_DAY = "basicDay";

    // Injected services
    @Inject
    private WorkflowService _workflowService;
    @Inject
    private AccessControlService _accessControlService;
    @Inject
    private Instance<ITaskService> _taskService;
    @Inject
    private ISecurityTokenService _securityTokenService;
    @Inject
    private GenericAttributeFileService _fileService;
    @Inject
    private Models _models;
    @Inject
    private AppointmentAsynchronousUploadHandler _uploadHandler;

    @Inject
    @Named( BeanUtils.BEAN_CAPTCHA_SERVICE )
    private Instance<ICaptchaService> _captchaService;

    // Local variables
    private int _nNbPlacesToTake;
    private String _strNbPlacesToTakeLength;
    private AppointmentFormDTO _appointmentForm;
    private AppointmentDTO _notValidatedAppointment;
    private AppointmentDTO _validatedAppointment;
    // The slots on which this session holds places: one appointment at a time, from the display of its booking form
    private final Set<Integer> _setHeldSlots = new HashSet<>( );

    /**
     * Get the calendar view
     *
     * @param request
     * @return the Xpage
     * @throws AccessDeniedException
     * @throws UserNotSignedException
     *             if the form requires an authentication and the user is not signed in
     * @throws SiteMessageException
     *             if the user has not the role of the form
     */
    @SuppressWarnings( "unchecked" )
    @View( VIEW_APPOINTMENT_CALENDAR )
    public synchronized XPage getViewAppointmentCalendar( HttpServletRequest request ) throws AccessDeniedException, UserNotSignedException, SiteMessageException
    {
        Locale locale = getLocale( request );
        _nNbPlacesToTake = 0;

        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        if ( !StringUtils.isNumeric( strIdForm ) )
        {
            addError( ERROR_MESSAGE_FORM_NO_MORE_VALID, locale );
            // The list of the forms in this request: its message would not survive a redirect
            return getFormList( request );
        }
        int nIdForm = Integer.parseInt( strIdForm );
        String nbPlacesToTake = request.getParameter( PARAMETER_NB_PLACE_TO_TAKE );
        String refAppointment = request.getParameter( PARAMETER_REF_APPOINTMENT );

        _appointmentForm = FormService.buildAppointmentFormWithoutReservationRule( nIdForm );
        if ( _appointmentForm == null )
        {
            addError( ERROR_MESSAGE_FORM_NO_MORE_VALID, locale );
            // The list of the forms in this request: its message would not survive a redirect
            return getFormList( request );
        }
        // The slots of a form are shown under the same authentication and role as the form itself
        checkMyLuteceAuthentication( _appointmentForm, request );
        _strNbPlacesToTakeLength = String.valueOf(_appointmentForm.getNbConsecutiveSlots());
        boolean bError = false;
        if ( !_appointmentForm.getIsActive( ) )
        {
            addError( ERROR_MESSAGE_FORM_NOT_ACTIVE, locale );
            bError = true;
        }

        FormMessage formMessages = FormMessageService.findFormMessageByIdForm( nIdForm );

        if ( StringUtils.isEmpty( refAppointment ) && _validatedAppointment != null && _validatedAppointment.getIdAppointment( ) != 0 )
        {
            // A calendar opened without a reference is a new booking: forget the appointment of a previous reschedule
            _validatedAppointment = null;
        }
        if ( StringUtils.isNotEmpty( refAppointment ) )
        {
            // If we want to change the date of an appointment
            AppointmentDTO appointmentDTO = AppointmentService.buildAppointmentDTOFromRefAppointment( refAppointment );
            // Check if an appointment Object was found and built with the given reference, for the form displayed
            if( !isAppointmentOfForm( appointmentDTO, nIdForm ) )
            {
            	// When the appointment Object doesn't exist, we display an error message to the user
            	return getXPage( TEMPLATE_ERROR_APPOINTMENT_REFERENCE, locale, _models );
            }
            if ( appointmentDTO.getIsCancelled( ) || appointmentDTO.getStartingDateTime( ).isBefore( LocalDateTime.now( ) ) )
            {
                addError( ERROR_MESSAGE_REPORT_APPOINTMENT, locale );
                bError = true;
            }
            else
            {
                _validatedAppointment = appointmentDTO;
                AppointmentService.addAppointmentResponses( _validatedAppointment );
                nbPlacesToTake = Integer.toString( _validatedAppointment.getNbBookedSeats( ) );
            }
        }
        LocalDate startingDateOfDisplay = LocalDate.now( );
        // Check if the date of display and the endDateOfDisplay are in the
        // validity date range of the form
        LocalDate startingValidityDate = null;
        if ( _appointmentForm.getDateStartValidity( ) == null )
        {
            addError( ERROR_MESSAGE_NO_STARTING_VALIDITY_DATE, locale );
            bError = true;
        }
        else
        {
            startingValidityDate = _appointmentForm.getDateStartValidity( ).toLocalDate( );
        }
        if ( startingValidityDate != null && startingValidityDate.isAfter( startingDateOfDisplay ) )
        {
            startingDateOfDisplay = startingValidityDate;
        }
        // Get the nb weeks to display
        int nNbWeeksToDisplay = _appointmentForm.getNbWeeksToDisplay( );
        // Calculate the ending date of display with the nb weeks to display
        // since today
        // We calculate the number of weeks including the current week, so it
        // will end to the (n) next sunday
        LocalDate endingDateOfDisplay = AppointmentUtilities.getEndingDateOfDisplay( startingDateOfDisplay, nNbWeeksToDisplay );
        // if the ending date of display is after the ending validity date of
        // the form
        // assign the ending date of display with the ending validity date of
        // the form
        LocalDate endingValidityDate = null;
        if ( _appointmentForm.getDateEndValidity( ) != null )
        {
            endingValidityDate = _appointmentForm.getDateEndValidity( ).toLocalDate( );
            if ( endingDateOfDisplay.isAfter( endingValidityDate ) )
            {
                endingDateOfDisplay = endingValidityDate;
            }
            if ( startingDateOfDisplay.isAfter( endingDateOfDisplay ) )
            {
                addError( ERROR_MESSAGE_FORM_NO_MORE_VALID, locale );
                bError = true;
            }
        }
        // Get the current date of display of the calendar, if it exists
        String strDateOfDisplay = request.getParameter( PARAMETER_DATE_OF_DISPLAY );
        LocalDate dateOfDisplay = startingDateOfDisplay;
        if ( StringUtils.isNotEmpty( strDateOfDisplay ) )
        {
            dateOfDisplay = LocalDate.parse( strDateOfDisplay );
        }
        // Get all the week definitions
        List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findWeekDefinitionByDateOfApply( nIdForm, startingDateOfDisplay, endingDateOfDisplay );

        Map<WeekDefinition, ReservationRule> mapReservationRule = ReservationRuleService.findAllReservationRule( nIdForm, listWeekDefinition );
        List<ReservationRule> listReservationRules = new ArrayList<>( mapReservationRule.values( ) );
        // Get the min time of all the week definitions
        LocalTime minStartingTime = WeekDefinitionService.getMinStartingTimeOfAListOfWeekDefinition( listReservationRules );
        // Get the max time of all the week definitions
        LocalTime maxEndingTime = WeekDefinitionService.getMaxEndingTimeOfAListOfWeekDefinition( listReservationRules );
        if ( listReservationRules.isEmpty( ) )
        {
            addError( ERROR_MESSAGE_NO_AVAILABLE_SLOT, locale );
            // Reset range to prevent calendar crash on empty rules
            minStartingTime = LocalTime.MIN;
            maxEndingTime = LocalTime.NOON;
            bError = true;
        }

        // Get all the working days of all the week definitions

        List<String> listStrBase0OpenDaysOfWeek = new ArrayList<>(
                WeekDefinitionService.getSetDaysOfWeekOfAListOfWeekDefinitionForFullCalendar( listReservationRules ) );
        // Build the slots if no errors
        List<Slot> listSlots = new ArrayList<>( );
        if ( !bError )
        {
            boolean isNewNbPlacesToTake = ( nbPlacesToTake != null && StringUtils.isNumeric( nbPlacesToTake ) );
            if ( _appointmentForm.getIsMultislotAppointment( ) && ( _nNbPlacesToTake != 0 || isNewNbPlacesToTake ) )
            {
                _nNbPlacesToTake = isNewNbPlacesToTake ? Integer.parseInt( nbPlacesToTake ) : _nNbPlacesToTake;
                listSlots = SlotService.buildListSlot( nIdForm, mapReservationRule, startingDateOfDisplay, endingDateOfDisplay, _nNbPlacesToTake );

            }
            else
            {
                _nNbPlacesToTake = 0;
                listSlots = SlotService.buildListSlot( nIdForm, mapReservationRule, startingDateOfDisplay, endingDateOfDisplay );
            }

            if ( _nNbPlacesToTake > Integer.parseInt( _strNbPlacesToTakeLength ) )
            {
            	addError( ERROR_MESSAGE_NB_PLACE_TO_TAKE_TO_BIG, locale );
            }

            // Check the Access Controls of the form, when displaying the calendar
            XPage accessControlPage = _accessControlService.doExecuteAccessControl(
            		request,
            		nIdForm,
            		Form.RESOURCE_TYPE,
            		null
            		);
            if ( accessControlPage != null )
            {
            	return accessControlPage;
            }

            // Get the min time from now before a user can take an appointment (in hours)
            int minTimeBeforeAppointment = _appointmentForm.getMinTimeBeforeAppointment( );
            LocalDateTime dateTimeBeforeAppointment = LocalDateTime.now( ).plusHours( minTimeBeforeAppointment );
            // Filter the list of slots
            if ( CollectionUtils.isNotEmpty( listSlots ) )
            {
                listSlots = listSlots.stream( ).filter( s -> s.getStartingDateTime( ).isAfter( dateTimeBeforeAppointment ) ).collect( Collectors.toList( ) );
            }

            // If we change the date of an appointment
            // filter the list of slot with only the ones that have enough places at
            // the moment of the edition
            if ( _validatedAppointment != null )
            {
                int nbBookedSeats = _validatedAppointment.getNbBookedSeats( );
                listSlots = listSlots.stream( ).filter( s -> s.getNbPotentialRemainingPlaces( ) >= nbBookedSeats && s.getIsOpen( ) )
                        .collect( Collectors.toList( ) );
                _models.put( MARK_MODIFICATION_DATE_APPOINTMENT, true );
                _models.put( PARAMETER_REF_APPOINTMENT, refAppointment );
            }
            else
            {
                _models.put( MARK_MODIFICATION_DATE_APPOINTMENT, false );
            }

            LocalDate firstDateOfFreeOpenSlot = null;
            if ( CollectionUtils.isNotEmpty( listSlots ) )
            {
                // Need to find the first available slot from now (with time)
                List<Slot> listAvailableSlots = listSlots.stream( ).filter( s -> ( s.getNbPotentialRemainingPlaces( ) > 0 && s.getIsOpen( ) == Boolean.TRUE ) )
                        .collect( Collectors.toList( ) );
                if ( CollectionUtils.isNotEmpty( listAvailableSlots ) )
                {
                    firstDateOfFreeOpenSlot = listAvailableSlots.stream( ).min( ( s1, s2 ) -> s1.getStartingDateTime( ).compareTo( s2.getStartingDateTime( ) ) )
                            .get( ).getDate( );
                }
            }
            if (firstDateOfFreeOpenSlot == null) {
                if (formMessages != null && StringUtils.isNotEmpty(formMessages.getNoAvailableSlot())) {
                    addError(formMessages.getNoAvailableSlot());
                } else {
                    addError(ERROR_MESSAGE_NO_AVAILABLE_SLOT, locale);
                }
                bError = true;
            }
            // Display the week with the first available slot
            if ( firstDateOfFreeOpenSlot != null && firstDateOfFreeOpenSlot.isAfter( dateOfDisplay ) )
            {
                dateOfDisplay = firstDateOfFreeOpenSlot;
            }
        }
        if ( bError )
        {
            _models.put( MARK_FORM_CALENDAR_ERRORS, bError );
        }
        if ( formMessages != null && StringUtils.isNotEmpty( formMessages.getCalendarDescription( ) ) )
        {
            // The infos may already hold the plain strings of the core (Set of String since lutece-core LUT-30580,
            // also restored there after a redirect): keep them and add the description, whatever the collection type
            // The core adds its own messages to this model as a Set (MVCApplication.addMessage): keep a Set
            Set<Object> setInfos = new LinkedHashSet<>( );
            Object infos = _models.get( MARK_INFOS );
            if ( infos instanceof Collection<?> collection )
            {
                setInfos.addAll( collection );
            }
            setInfos.add( new MVCMessage( formMessages.getCalendarDescription( ) ) );
            _models.put( MARK_INFOS, setInfos );
        }

        CalendarTemplate calendarTemplate = CalendarTemplateHome.findByPrimaryKey( _appointmentForm.getCalendarTemplateId( ) );
        List<String> listHiddenDays = Stream.of( "0", "1", "2", "3", "4", "5", "6" ).collect( Collectors.toList( ) );

        /**
         * Calculate the hidden days and set the view (Day and week) with the type of calendar
         */
        String dayView = null;
        String weekView = null;
        // the behaviour comes from the file of the template, not from its title, which can be changed
        switch( calendarTemplate.getBehaviour( ) )
        {
            case CalendarTemplate.FREE_SLOTS:
                // Keep only the available slots
                listSlots = listSlots.stream( ).filter( s -> ( ( s.getNbRemainingPlaces( ) > 0 ) && ( s.getIsOpen( ) ) ) ).collect( Collectors.toList( ) );
                listHiddenDays.clear( );
                dayView = BASIC_DAY;
                weekView = BASIC_WEEK;
                break;
            case CalendarTemplate.FREE_SLOTS_GROUPED:
                // Keep only the available slots
                listHiddenDays.clear( );
                dayView = BASIC_DAY;
                weekView = BASIC_WEEK;
                break;
            case CalendarTemplate.CALENDAR_OPEN_DAYS:
                // update the list of the days to hide
                listHiddenDays.removeAll( listStrBase0OpenDaysOfWeek );
                dayView = AGENDA_DAY;
                weekView = AGENDA_WEEK;
                break;
            case CalendarTemplate.FREE_SLOTS_ON_OPEN_DAYS:
                // Keep only the available slots
                listSlots = listSlots.stream( ).filter( s -> ( ( s.getNbRemainingPlaces( ) > 0 ) && ( s.getIsOpen( ) ) ) ).collect( Collectors.toList( ) );
                // update the list of the days to hide
                listHiddenDays.removeAll( listStrBase0OpenDaysOfWeek );
                dayView = BASIC_DAY;
                weekView = BASIC_WEEK;
                break;
            case CalendarTemplate.CALENDAR:
            default:
                listHiddenDays.clear( );
                dayView = AGENDA_DAY;
                weekView = AGENDA_WEEK;
                break;
        }
        // Get the min and max date of the open days (for the week navigation on
        // open days calendar templates)
        Set<Integer> setOpenDays = WeekDefinitionService.getOpenDaysOfWeek( listReservationRules );
        _models.put( PARAMETER_MIN_DATE_OF_OPEN_DAY,
                LocalDate.now( ).with( DayOfWeek.of( setOpenDays.stream( ).min( Comparator.naturalOrder( ) ).orElse( 1 ) ) ) );
        _models.put( PARAMETER_MAX_DATE_OF_OPEN_DAY,
                endingDateOfDisplay.with( DayOfWeek.of( setOpenDays.stream( ).max( Comparator.naturalOrder( ) ).orElse( 1 ) ) ) );

        _models.put( MARK_FORM, _appointmentForm );
        _models.put( PARAMETER_ID_FORM, nIdForm );
        _models.put( MARK_FORM_MESSAGES, formMessages );
        _models.put( PARAMETER_ENDING_DATE_OF_DISPLAY, endingDateOfDisplay );
        _models.put( PARAMETER_STR_ENDING_DATE_OF_DISPLAY, endingDateOfDisplay.format( Utilities.getFormatter( ) ) );
        _models.put( PARAMETER_DATE_OF_DISPLAY, dateOfDisplay );
        _models.put( PARAMETER_DAY_OF_WEEK, listStrBase0OpenDaysOfWeek );
        _models.put( PARAMETER_MIN_TIME, AppointmentUtilities.getMinTimeToDisplay( minStartingTime ) );
        _models.put( PARAMETER_MAX_TIME, AppointmentUtilities.getMaxTimeToDisplay( maxEndingTime ) );
        _models.put( PARAMETER_MIN_DURATION, LocalTime.MIN.plusMinutes( AppointmentUtilities.THIRTY_MINUTES ) );
        _models.put( MARK_NBPLACESTOTAKE, _nNbPlacesToTake );
        _models.put( PARAMETER_EVENTS, listSlots );
        _models.put( PARAMETER_HIDDEN_DAYS, listHiddenDays );
        _models.put( PARAMETER_DAY_VIEW, dayView );
        _models.put( PARAMETER_WEEK_VIEW, weekView );
        _models.put( MARK_MAX_NBPLACESTOTAKE, Integer.valueOf( _strNbPlacesToTakeLength ) );
        HtmlTemplate templateNbPlacesToTakeForm = AppTemplateService.getTemplate( TEMPLATE_HTML_CODE_NB_PLACES_TO_TAKE_FORM, locale, _models.asMap( ) );
        _models.put( MARK_FORM_NB_PLACES_TO_TAKE_HTML, HtmlMarkup.of( templateNbPlacesToTakeForm.getHtml( ) ) );

        return getXPage( calendarTemplate.getTemplatePath( ), locale, _models );
    }

    /**
     * Get the form appointment view (front office)
     *
     * @param request
     *            the request
     * @return the xpage
     * @throws UserNotSignedException
     * @throws SiteMessageException
     *             if the user does not have the role of the form
     */
    @View( VIEW_APPOINTMENT_FORM )
    public synchronized XPage getViewAppointmentForm( HttpServletRequest request ) throws UserNotSignedException, AccessDeniedException, SiteMessageException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        String strNbPlacesToTake = request.getParameter( PARAMETER_NB_PLACE_TO_TAKE );
        String strModifDateAppointment = request.getParameter( PARAMETER_MODIF_DATE );

        if ( strModifDateAppointment != null && Boolean.parseBoolean( strModifDateAppointment ) && _validatedAppointment != null
                && _validatedAppointment.getIdAppointment( ) != 0 )
        {
            return getViewChangeDateAppointment( request );
        }
        if ( !StringUtils.isNumeric( strIdForm ) )
        {
            return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
        }
        if ( StringUtils.isNumeric( strNbPlacesToTake ) )
        {
            _nNbPlacesToTake = Integer.parseInt( strNbPlacesToTake );
        }

        int nIdForm = Integer.parseInt( strIdForm );
        if ( _appointmentForm == null || _appointmentForm.getIdForm( ) != nIdForm )
        {
            _appointmentForm = FormService.buildAppointmentFormWithoutReservationRule( nIdForm );
        }
        if ( _appointmentForm == null )
        {
            return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
        }
        if ( !_appointmentForm.getIsActive( ) )
        {
            addError( ERROR_MESSAGE_FORM_NOT_ACTIVE, getLocale( request ) );
            return redirect( request, VIEW_APPOINTMENT_CALENDAR, PARAMETER_ID_FORM, nIdForm, PARAMETER_NB_PLACE_TO_TAKE, _nNbPlacesToTake );
        }
        if(!_appointmentForm.getIsMultislotAppointment())
        {
            _nNbPlacesToTake = 0;
        }
        checkMyLuteceAuthentication( _appointmentForm, request );
        // Patch needed for authentication after being on the form
        String secondAttempt = request.getParameter( "secondAttempt" );
        boolean bTestSecondAttempt = Boolean.FALSE;
        if ( StringUtils.isNotEmpty( secondAttempt ) )
        {
            bTestSecondAttempt = Boolean.TRUE;
        }
        String isModification = request.getParameter( PARAMETER_IS_MODIFICATION );
        boolean bModificationForm = false;
        List<Slot> listSlot = null;
        if ( isModification != null )

        {
            bModificationForm = true;

        }
        else
        {

            int nNbConsecutiveSlot = ( _nNbPlacesToTake == 0 ) ? 1 : _nNbPlacesToTake;
            LocalDateTime startingDateTime = parseStartingDateTime( request );
            if ( startingDateTime == null )
            {
                return redirect( request, VIEW_APPOINTMENT_CALENDAR, PARAMETER_ID_FORM, nIdForm, PARAMETER_NB_PLACE_TO_TAKE, _nNbPlacesToTake );
            }
            if ( !isAuthorizedDate( startingDateTime ) )
            {

                addError( ERROR_MESSAGE_SLOT_FULL, getLocale( request ) );
                return redirect( request, VIEW_APPOINTMENT_CALENDAR, PARAMETER_ID_FORM, nIdForm, PARAMETER_NB_PLACE_TO_TAKE, _nNbPlacesToTake );
            }
            // Get all the week definitions
            List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findListWeekDefinition( nIdForm );
            Map<WeekDefinition, ReservationRule> mapReservationRule = ReservationRuleService.findAllReservationRule( nIdForm, listWeekDefinition );

            listSlot = SlotService.buildListSlot( nIdForm, mapReservationRule, startingDateTime.toLocalDate( ), startingDateTime.toLocalDate( ) );
            listSlot = listSlot.stream( ).filter(
                    s -> ( ( startingDateTime.compareTo( s.getStartingDateTime( ) ) <= 0 ) && ( s.getNbRemainingPlaces( ) > 0 ) && ( s.getIsOpen( ) ) ) )
                    .limit( nNbConsecutiveSlot ).collect( Collectors.toList( ) );

            if ( listSlot == null || listSlot.stream( ).noneMatch( slot -> slot.getStartingDateTime( ).isEqual( startingDateTime ) )
                    || ( _nNbPlacesToTake > 0 && listSlot.size( ) != _nNbPlacesToTake ) || !AppointmentUtilities.isConsecutiveSlots( listSlot ) )
            {
                addError( ERROR_MESSAGE_SLOT_FULL, getLocale( request ) );
                return redirect( request, VIEW_APPOINTMENT_CALENDAR, PARAMETER_ID_FORM, nIdForm, PARAMETER_NB_PLACE_TO_TAKE, _nNbPlacesToTake );
            }

        }

        if ( _notValidatedAppointment == null || _notValidatedAppointment.getIdForm( ) != _appointmentForm.getIdForm( ) )
        {
            if ( _validatedAppointment != null && _validatedAppointment.getIdForm( ) == _appointmentForm.getIdForm( ) )
            {

                // Try to get the validated appointment in session
                // (in case the user click on back button in the recap view (or
                // modification)
                _notValidatedAppointment = _validatedAppointment;
                _validatedAppointment = null;
            }
            else
            {
                // Need to get back the informations the user has entered
                _notValidatedAppointment = new AppointmentDTO( );
            }
        }
        if ( !bModificationForm )
        {

            boolean bool = true;
            // Displayed again, back from the summary: the places this session still holds on the slots are its own, keep them
            // instead of holding them a second time (the slot would look full)
            int nHeldSeats = _notValidatedAppointment.getNbMaxPotentialBookedSeats( );
            // (also the places held by the change of date of an appointment of this session, adopted as the held slots of the session)
            boolean bSlotsHeld = nHeldSeats > 0
                    && listSlot.stream( ).allMatch( s -> s.getIdSlot( ) != 0 && AppointmentUtilities.isSlotHeldInSession( request, s.getIdSlot( ) ) );
            if ( bSlotsHeld )
            {
                Set<Integer> setOthers = new HashSet<>( _setHeldSlots );
                listSlot.forEach( s -> setOthers.remove( s.getIdSlot( ) ) );
                AppointmentUtilities.releaseSlotsHeldInSession( request, setOthers );
                _setHeldSlots.clear( );
                listSlot.forEach( s -> _setHeldSlots.add( s.getIdSlot( ) ) );
            }
            else
            {
                // Another slot is displayed: the places this session held for its previous choice are given back
                AppointmentUtilities.releaseSlotsHeldInSession( request, _setHeldSlots );
            }
            _notValidatedAppointment.setIdForm( nIdForm );
            _notValidatedAppointment.setSlot( null );
            _notValidatedAppointment.setNbMaxPotentialBookedSeats( 0 );
            for ( Slot slot : listSlot )
            {

                // If nIdSlot == 0, the slot has not been created yet
                if ( slot.getIdSlot( ) == 0 )
                {
                    slot = SlotSafeService.createSlot( slot );
                }
                else
                {
                    slot = SlotService.findSlotById( slot.getIdSlot( ) );
                }

                // Need to check competitive access
                // May be the slot is already taken at the same time
                if ( !bTestSecondAttempt && !bSlotsHeld && slot.getNbPotentialRemainingPlaces( ) <= 0 )
                {
                    _notValidatedAppointment = null;
                    addError( ERROR_MESSAGE_SLOT_FULL, getLocale( request ) );
                    return redirect( request, VIEW_APPOINTMENT_CALENDAR, PARAMETER_ID_FORM, nIdForm, PARAMETER_NB_PLACE_TO_TAKE, _nNbPlacesToTake );
                }

                _notValidatedAppointment.addSlot( slot );

                if ( bool )
                {
                    _notValidatedAppointment.setDateOfTheAppointment( slot.getDate( ).format( Utilities.getFormatter( ) ) );
                    if ( SecurityService.getInstance( ).getRegisteredUser( request ) != null )
                    {
                        setUserInfo( request, _notValidatedAppointment );
                    }
                    FormService.fillAppointmentFormWithReservationRulePart( _appointmentForm,
                            ReservationRuleService.findReservationRuleByIdFormAndClosestToDateOfApply( nIdForm, slot.getDate( ) ) );
                    bool = false;
                }
                if ( !bSlotsHeld )
                {
                    AppointmentUtilities.computeOfferedSeats( slot, _notValidatedAppointment, _appointmentForm.getMaxPeoplePerAppointment( ) );
                }
            }
            if ( bSlotsHeld )
            {
                _notValidatedAppointment.setNbMaxPotentialBookedSeats( nHeldSeats );
            }
            else if ( AppointmentUtilities.holdSlotsInSession( request, _notValidatedAppointment, _appointmentForm.getMaxPeoplePerAppointment( ),
                    _setHeldSlots, true ) == AppointmentUtilities.HoldResult.FULL )
            {
                // The places are held for this session while the form is filled in (one appointment at a time per session and per
                // signed-in user); they have just been taken by another one
                _notValidatedAppointment = null;
                addError( ERROR_MESSAGE_SLOT_FULL, getLocale( request ) );
                return redirect( request, VIEW_APPOINTMENT_CALENDAR, PARAMETER_ID_FORM, nIdForm, PARAMETER_NB_PLACE_TO_TAKE, _nNbPlacesToTake );
            }
            if ( _notValidatedAppointment.getNbMaxPotentialBookedSeats( ) == 0 )
            {
                addError( ERROR_MESSAGE_SLOT_FULL, getLocale( request ) );
                return redirect( request, VIEW_APPOINTMENT_CALENDAR, PARAMETER_ID_FORM, nIdForm, PARAMETER_NB_PLACE_TO_TAKE, _nNbPlacesToTake );
            }
        }
        else
        {
            // Modification of the form only: reload it in modification mode
            if ( StringUtils.isEmpty( request.getParameter( PARAMETER_MODIFICATION_FORM ) ) )
            {
                LinkedHashMap<String, String> additionalParameters = new LinkedHashMap<>( );
                additionalParameters.put( PARAMETER_ID_FORM, strIdForm );
                additionalParameters.put( PARAMETER_MODIFICATION_FORM, String.valueOf( Boolean.TRUE ) );
                additionalParameters.put( PARAMETER_IS_MODIFICATION, String.valueOf( Boolean.TRUE ) );
                    return redirect( request, VIEW_APPOINTMENT_FORM, additionalParameters );
            }
        }

        if ( _notValidatedAppointment.getSlot() == null )
        {
            addError( ERROR_MESSAGE_SLOT_FULL, getLocale( request ) );
            return redirect( request, VIEW_APPOINTMENT_CALENDAR, PARAMETER_ID_FORM, nIdForm, PARAMETER_NB_PLACE_TO_TAKE, _nNbPlacesToTake );
        }

        Locale locale = getLocale( request );
        StringBuilder strBuffer = new StringBuilder( );
        List<Entry> listEntryFirstLevel = EntryService.getFilter( _appointmentForm.getIdForm( ), true );
        Map<String, Object> entryModel = new HashMap<>( _models.asMap( ) );
        for ( Entry entry : listEntryFirstLevel )
        {
            EntryService.getHtmlEntry( entryModel, entry.getIdEntry( ), strBuffer, locale, true, _notValidatedAppointment );
        }
        FormMessage formMessages = FormMessageService.findFormMessageByIdForm( nIdForm );

        if ( _nNbPlacesToTake != 0 )
        {

            _notValidatedAppointment.setNbBookedSeats( _nNbPlacesToTake );
        }
        _models.put( MARK_APPOINTMENT, _notValidatedAppointment );
        _models.put( MARK_NBPLACESTOTAKE, _nNbPlacesToTake );
        _models.put( PARAMETER_DATE_OF_DISPLAY, _notValidatedAppointment.getSlot( ).get( 0 ).getDate( ) );
        _models.put( MARK_FORM, _appointmentForm );
        _models.put( MARK_FORM_MESSAGES, formMessages );
        _models.put( MARK_STR_ENTRY, HtmlMarkup.of( strBuffer.toString( ) ) );
        _models.put( MARK_LOCALE, locale );
        _models.put( MARK_PLACES, _notValidatedAppointment.getNbMaxPotentialBookedSeats( ) );
        _models.put( MARK_LIST_ERRORS, AppointmentDTO.getAllErrors( locale ) );
        LuteceUser user = SecurityService.getInstance( ).getRegisteredUser( request );
        if( user != null )
        {
        	_models.put( MARK_USER,  user );
        	_models.put( MARK_USER_PREFERRED_NAME, user.getUserInfo( AppPropertiesService.getProperty( PROPERTY_USER_ATTRIBUTE_PREFERED_NAME, StringUtils.EMPTY ) ) );
        }
        else
        {
        	_models.put( MARK_USER,  null );
        }

        // Check the Access Controls of the form
        XPage accessControlPage = _accessControlService.doExecuteAccessControl(
        		request,
        		nIdForm,
        		Form.RESOURCE_TYPE,
        		null
        		);
        if ( accessControlPage != null )
        {
        	return accessControlPage;
        }

        _models.put( SecurityTokenService.MARK_TOKEN, _securityTokenService.getToken( request, ACTION_DO_VALIDATE_FORM ) );
        HtmlTemplate templateForm = AppTemplateService.getTemplate( TEMPLATE_HTML_CODE_FORM, locale, _models.asMap( ) );
        _models.put( MARK_FORM_HTML, HtmlMarkup.of( templateForm.getHtml( ) ) );
        XPage xPage = getXPage( TEMPLATE_APPOINTMENT_FORM, locale, _models );

        if ( _appointmentForm.getDisplayTitleFo( ) )
        {
            xPage.setTitle( _appointmentForm.getTitle( ) );
        }
        return xPage;
    }

    /**
     * Do validate data entered by a user to fill a form
     *
     * @param request
     *            The request
     * @return The next URL to redirect to
     * @throws SiteMessageException
     * @throws UserNotSignedException
     * @throws AccessDeniedException
     */
    @Action( ACTION_DO_VALIDATE_FORM )
    public synchronized XPage doValidateForm( HttpServletRequest request ) throws UserNotSignedException, AccessDeniedException, SiteMessageException
    {
        // CSRF Token control
        if ( !_securityTokenService.validate( request, ACTION_DO_VALIDATE_FORM ) )
        {
            throw new AccessDeniedException( MESSAGE_ERROR_TOKEN );
        }
        checkMyLuteceAuthentication( _appointmentForm, request );
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        if ( _notValidatedAppointment == null || _appointmentForm == null || _notValidatedAppointment.getIdForm( ) != _appointmentForm.getIdForm( ) )
        {

            addError( ERROR_MESSAGE_FORM_NO_MORE_VALID, getLocale( request ) );
            _notValidatedAppointment = null;
            _validatedAppointment = null;
            return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
        }
        List<GenericAttributeError> listFormErrors = new ArrayList<>( );
        Locale locale = request.getLocale( );
        String strEmail = request.getParameter( PARAMETER_EMAIL );
        String strEmailConfirm = request.getParameter( PARAMETER_EMAIL_CONFIRMATION );
        String strFirstName = request.getParameter( PARAMETER_FIRST_NAME );
        String strLastName = request.getParameter( PARAMETER_LAST_NAME );
        AppointmentUtilities.checkDateOfTheAppointmentIsNotBeforeNow( _notValidatedAppointment, locale, listFormErrors );
        AppointmentUtilities.checkEmail( strEmail, strEmailConfirm, _appointmentForm, locale, listFormErrors );
        int nbBookedSeats = _nNbPlacesToTake;
        if ( _nNbPlacesToTake == 0 )
        {

            nbBookedSeats = AppointmentUtilities.checkAndReturnNbBookedSeats( request.getParameter( PARAMETER_NUMBER_OF_BOOKED_SEATS ), _appointmentForm,
                    _notValidatedAppointment, locale, listFormErrors );

        }
        AppointmentUtilities.fillAppointmentDTO( _notValidatedAppointment, nbBookedSeats, strEmail, strEmailConfirm, strFirstName, strLastName );
        AppointmentUtilities.validateFormAndEntries( _notValidatedAppointment, request, listFormErrors, false );
        AppointmentUtilities.fillInListResponseWithMapResponse( _notValidatedAppointment );
        AppointmentUtilities.setAppointmentPhoneNumberValuesFromResponse( _notValidatedAppointment );

        boolean bErrors = false;
        if ( _appointmentForm.getEnableMandatoryEmail( )
                && !AppointmentUtilities.checkNbDaysBetweenTwoAppointmentsTaken( _notValidatedAppointment, strEmail, _appointmentForm ) )
        {
            addError( ERROR_MESSAGE_NB_MIN_DAYS_BETWEEN_TWO_APPOINTMENTS, locale );
            bErrors = true;
        }
        if ( _appointmentForm.getEnableMandatoryEmail( )
                && !AppointmentUtilities.checkNbMaxAppointmentsOnAGivenPeriod( _notValidatedAppointment, strEmail, _appointmentForm ) )
        {
            addError( ERROR_MESSAGE_NB_MAX_APPOINTMENTS_ON_A_PERIOD, locale );
            bErrors = true;
        }

        List<AppointmentDTO> listAppointments = new ArrayList<>( );
        if ( _appointmentForm.getEnableMandatoryEmail( )
                && !AppointmentUtilities.checkNbMaxAppointmentsDefinedOnCategory( _notValidatedAppointment, strEmail, _appointmentForm, listAppointments ) )
        {
            // The e-mail typed in the front office is not proven to belong to the visitor: never list the other
            // appointments (names, dates) made with this e-mail
            addError( ERROR_MESSAGE_NB_MAX_APPOINTMENTS_ON_A_CATEGORY, locale );
            bErrors = true;
        }
        if ( CollectionUtils.isNotEmpty( listFormErrors ) )
        {
            _models.put( MARK_FORM_ERRORS, listFormErrors );
            for ( GenericAttributeError error : listFormErrors )
            {
            	addError( error.getErrorMessage( ) );
            }
            bErrors = true;
        }
        if ( bErrors )
        {
            LinkedHashMap<String, String> additionalParameters = new LinkedHashMap<>( );
            additionalParameters.put( PARAMETER_ID_FORM, strIdForm );
            additionalParameters.put( PARAMETER_MODIFICATION_FORM, String.valueOf( Boolean.TRUE ) );
            additionalParameters.put( PARAMETER_IS_MODIFICATION, String.valueOf( Boolean.TRUE ) );
            return redirect( request, VIEW_APPOINTMENT_FORM, additionalParameters );
        }
        // The places held since the display of the form are kept; when they are no longer held (hold expired, or not held because of the cap
        // of the client address) they are held now, if the slots still have them. A multi-slot appointment (nbPlacesToTake) books one place
        // on each of its consecutive slots: its number is the number of slots
        if ( AppointmentUtilities.holdSlotsInSession( request, _notValidatedAppointment, _appointmentForm.getMaxPeoplePerAppointment( ), _setHeldSlots,
                false ) != AppointmentUtilities.HoldResult.HELD
                || ( _nNbPlacesToTake == 0 && nbBookedSeats > _notValidatedAppointment.getNbMaxPotentialBookedSeats( )
                        && !_notValidatedAppointment.getOverbookingAllowed( ) ) )
        {
            AppointmentUtilities.releaseSlotsHeldInSession( request, _setHeldSlots );
            int nIdForm = _notValidatedAppointment.getIdForm( );
            _notValidatedAppointment = null;
            addError( ERROR_MESSAGE_SLOT_FULL, locale );
            return redirect( request, VIEW_APPOINTMENT_CALENDAR, PARAMETER_ID_FORM, nIdForm, PARAMETER_NB_PLACE_TO_TAKE, _nNbPlacesToTake );
        }
        _validatedAppointment = _notValidatedAppointment;
        _notValidatedAppointment = null;
        return redirectView( request, VIEW_DISPLAY_RECAP_APPOINTMENT );
    }

    /**
     * Display the recap before validating an appointment
     *
     * @param request
     *            The request
     * @return The HTML content to display or the next URL to redirect to
     * @throws UserNotSignedException
     * @throws AccessDeniedException
     * @throws SiteMessageException
     *             if the user does not have the role of the form
     */
    @View( VIEW_DISPLAY_RECAP_APPOINTMENT )
    public synchronized XPage displayRecapAppointment( HttpServletRequest request ) throws UserNotSignedException, AccessDeniedException, SiteMessageException
    {
        checkMyLuteceAuthentication( _appointmentForm, request );
        String strModifDateAppointment = request.getParameter( PARAMETER_MODIF_DATE );

        if ( _validatedAppointment == null || _appointmentForm == null || _validatedAppointment.getIdForm( ) != _appointmentForm.getIdForm( ) )
        {
            addError( ERROR_MESSAGE_FORM_NO_MORE_VALID, getLocale( request ) );
            _notValidatedAppointment = null;
            _validatedAppointment = null;
            return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
        }
        Map<String, Object> model = new HashMap<>( );
        if ( _appointmentForm.getEnableCaptcha( ) && _captchaService.isResolvable( ) )
        {
            model.put( MARK_CAPTCHA, HtmlMarkup.of( _captchaService.get( ).getHtmlCode( ) ) );
        }
        if ( strModifDateAppointment != null && Boolean.parseBoolean( strModifDateAppointment ) )
        {
            model.put( MARK_MODIFICATION_DATE_APPOINTMENT, Boolean.TRUE );

        }
        else
        {

            model.put( MARK_MODIFICATION_DATE_APPOINTMENT, Boolean.FALSE );

        }
        model.put( MARK_FORM_MESSAGES, FormMessageService.findFormMessageByIdForm( _validatedAppointment.getIdForm( ) ) );
        fillCommons( model );
        model.put( MARK_APPOINTMENT, _validatedAppointment );
        Locale locale = getLocale( request );
        model.put( MARK_LIST_RESPONSE_RECAP_DTO, AppointmentUtilities.buildListResponse( _validatedAppointment, request, locale ) );
        model.put( MARK_FORM, _appointmentForm );
        model.put( MARK_NBPLACESTOTAKE, _nNbPlacesToTake );
        model.put( PARAMETER_DATE_OF_DISPLAY, _validatedAppointment.getSlot( ).get( 0 ).getDate( ) );
        model.put( SecurityTokenService.MARK_TOKEN, _securityTokenService.getToken( request, ACTION_DO_MAKE_APPOINTMENT ) );

        return getXPage( TEMPLATE_APPOINTMENT_FORM_RECAP, locale, model );
    }

    /**
     * Do save an appointment into the database if it is valid
     *
     * @param request
     *            The request
     * @return The XPage to display
     * @throws UserNotSignedException
     * @throws AccessDeniedException
     * @throws SiteMessageException
     *             if the user does not have the role of the form
     */
    @Action( ACTION_DO_MAKE_APPOINTMENT )
    public synchronized XPage doMakeAppointment( HttpServletRequest request ) throws UserNotSignedException, AccessDeniedException, SiteMessageException
    {
        checkMyLuteceAuthentication( _appointmentForm, request );
        // CSRF Token control
        if ( !_securityTokenService.validate( request, ACTION_DO_MAKE_APPOINTMENT ) )
        {
            throw new AccessDeniedException( MESSAGE_ERROR_TOKEN );
        }
        if ( _validatedAppointment == null || _appointmentForm == null || _validatedAppointment.getIdForm( ) != _appointmentForm.getIdForm( ) )
        {
            addError( ERROR_MESSAGE_FORM_NO_MORE_VALID, getLocale( request ) );
            _notValidatedAppointment = null;
            _validatedAppointment = null;
            return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
        }
        if ( !_appointmentForm.getIsActive( ) )
        {
            addError( ERROR_MESSAGE_FORM_NOT_ACTIVE, getLocale( request ) );
            return redirect( request, VIEW_APPOINTMENT_CALENDAR, PARAMETER_ID_FORM, _appointmentForm.getIdForm( ), PARAMETER_NB_PLACE_TO_TAKE,
                    _nNbPlacesToTake );
        }

        if ( StringUtils.isNotEmpty( request.getParameter( PARAMETER_BACK ) ) )
        {
            LinkedHashMap<String, String> parameters = new LinkedHashMap<>( );
            parameters.put( PARAMETER_ID_FORM, String.valueOf( _validatedAppointment.getIdForm( ) ) );
            parameters.put( PARAMETER_IS_MODIFICATION, String.valueOf( Boolean.TRUE ) );

            return redirect( request, VIEW_APPOINTMENT_FORM, parameters );
        }
        if ( _appointmentForm.getEnableCaptcha( ) && _captchaService.isResolvable( ) && !_captchaService.get( ).validate( request ) )
        {
            addError( ERROR_MESSAGE_CAPTCHA, getLocale( request ) );
            return redirect( request, VIEW_DISPLAY_RECAP_APPOINTMENT, PARAMETER_ID_FORM, _validatedAppointment.getIdForm( ) );
        }

        int nIdAppointment;
        try
        {

            nIdAppointment = SlotSafeService.saveAppointment( _validatedAppointment, request );

        }
        catch( SlotFullException e )
        {

            addError( ERROR_MESSAGE_SLOT_FULL, getLocale( request ) );
            return redirectToCalendar( request, _validatedAppointment.getIdForm( ) );
        }
        catch( AppointmentSavedException e )
        {
            nIdAppointment = _validatedAppointment.getIdAppointment( );
            LOGGER.debug( "The appointment {} was already saved: the second submission is ignored", nIdAppointment );
        }
        LOGGER.debug( "Appointment {} made", nIdAppointment );
        _uploadHandler.removeSessionFiles( request.getSession( ) );
        _nNbPlacesToTake = 0;
        int nIdForm = _validatedAppointment.getIdForm( );
       // _validatedAppointment = null;

        // Remove the session data of this form
        _accessControlService.cleanSessionData( request, nIdForm, Form.RESOURCE_TYPE );

        return redirect( request, VIEW_GET_APPOINTMENT_CREATED, PARAMETER_ID_FORM, nIdForm );
    }

    /**
     * Tells whether the appointment of a reference, to be rescheduled, belongs to the form displayed.
     *
     * @param appointment
     *            the appointment, null when the reference is unknown
     * @param nIdForm
     *            the id of the form displayed
     * @return true if the appointment exists and belongs to the form
     */
    static boolean isAppointmentOfForm( AppointmentDTO appointment, int nIdForm )
    {
        return appointment != null && appointment.getIdForm( ) == nIdForm;
    }

    /**
     * Get the page to notify the user that the appointment has been created
     *
     * @param request
     *            The request
     * @return The XPage to display
     */
    @View( VIEW_GET_APPOINTMENT_CREATED )
    public synchronized XPage getAppointmentCreated( HttpServletRequest request )
    {
    	if( _validatedAppointment == null )
    	{
    		return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
    	}
        int nIdForm = Integer.parseInt( request.getParameter( PARAMETER_ID_FORM ) );
        FormMessage formMessages = FormMessageService.findFormMessageByIdForm( nIdForm );
        AppointmentFormDTO form = FormService.buildAppointmentForm( nIdForm, 0 );
        Slot firstSlot = _validatedAppointment.getSlot().get(0);
        Slot lastSlot = firstSlot;
        if (  _validatedAppointment.getSlot().size( ) > 1 )
        {
                    lastSlot = _validatedAppointment.getSlot().get(_validatedAppointment.getSlot().size( ) -1 );
        }
        formMessages.setTextAppointmentCreated( buildTextAppointmentCreated( formMessages.getTextAppointmentCreated( ), _validatedAppointment.getReference( ),
                firstSlot.getStartingDateTime( ), lastSlot.getEndingDateTime( ) ) );
        Map<String, Object> model = new HashMap<>( );
        model.put( MARK_LIST_RESPONSE_RECAP_DTO, AppointmentUtilities.buildListResponse( _validatedAppointment, request, getLocale( request ) ) );
        model.put( MARK_DATE_APPOINTMENT, firstSlot.getDate().format( Utilities.getFormatter( ) ) );
        model.put( MARK_STARTING_TIME_APPOINTMENT, firstSlot.getStartingTime( ) );
        model.put( MARK_ENDING_TIME_APPOINTMENT, lastSlot.getEndingTime( ) );
        model.put( MARK_USER,  _validatedAppointment.getUser( ) );
        model.put( MARK_PLACES, _validatedAppointment.getNbBookedSeats( ) );
        model.put( MARK_FORM, form );
        model.put( MARK_FORM_MESSAGES, formMessages );
        CalendarButtonConfig calendarButtonConfig = form.getCalendarButtonConfig( );
        if ( calendarButtonConfig.isEnabled( ) && !calendarButtonConfig.getOptions( ).isEmpty( ) )
        {
            UrlItem urlIcs = new UrlItem( AppPathService.getPortalUrl( ) );
            urlIcs.addParameter( MVCUtils.PARAMETER_PAGE, XPAGE_NAME );
            urlIcs.addParameter( MVCUtils.PARAMETER_VIEW, VIEW_GET_APPOINTMENT_ICS );
            urlIcs.addParameter( PARAMETER_REF_APPOINTMENT, _validatedAppointment.getReference( ) );
            String strLocation = CalendarButtonService.getLocation( calendarButtonConfig, form.getAddress( ) );
            model.put( MARK_CALENDAR_BUTTON, calendarButtonConfig );
            model.put( MARK_CALENDAR_LINKS, CalendarButtonService.buildLinks( calendarButtonConfig, form.getTitle( ), firstSlot.getStartingDateTime( ),
                    lastSlot.getEndingDateTime( ), strLocation, CalendarButtonService.toPlainText( formMessages.getTextAppointmentCreated( ) ),
                    urlIcs.getUrl( ) ) );
            Map<String, String> mapCalendarEvent = new HashMap<>( );
            mapCalendarEvent.put( "day", String.valueOf( firstSlot.getStartingDateTime( ).getDayOfMonth( ) ) );
            mapCalendarEvent.put( "month", firstSlot.getStartingDateTime( ).getMonth( ).getDisplayName( TextStyle.SHORT, getLocale( request ) ) );
            mapCalendarEvent.put( "location", strLocation );
            model.put( MARK_CALENDAR_EVENT, mapCalendarEvent );
        }
        _appointmentForm = null;
        _validatedAppointment = null;
        return getXPage( TEMPLATE_APPOINTMENT_CREATED, getLocale( request ), model );
    }

    /**
     * Fill the text shown once an appointment is created: reference, date, starting and ending time
     *
     * @param strText
     *            the text of the form messages, with its %%REF%%, %%DATE%%, %%HEURE_DEBUT%% and %%HEURE_FIN%% marks
     * @param strReference
     *            the reference of the appointment
     * @param dateStart
     *            the start of the appointment
     * @param dateEnd
     *            the end of the appointment
     * @return the text with its marks replaced, empty when there is no text
     */
    private static String buildTextAppointmentCreated( String strText, String strReference, LocalDateTime dateStart, LocalDateTime dateEnd )
    {
        return StringUtils.defaultString( strText ).replace( MARK_REF, StringUtils.defaultString( strReference ) )
                .replace( MARK_DATE_APP, dateStart.format( Utilities.getFormatter( ) ) ).replace( MARK_TIME_BEGIN, dateStart.toLocalTime( ).toString( ) )
                .replace( MARK_TIME_END, dateEnd.toLocalTime( ).toString( ) );
    }

    /**
     * Download the iCalendar file of an appointment, offered by the "add to calendar" button of the confirmation page.
     * The file holds the title of the form, the dates, the location and the text shown once the appointment is created.
     *
     * @param request
     *            The request
     * @return The iCalendar file, or the list of forms when the appointment or the option does not exist
     */
    @View( VIEW_GET_APPOINTMENT_ICS )
    public XPage getAppointmentIcs( HttpServletRequest request )
    {
        String strRefAppointment = request.getParameter( PARAMETER_REF_APPOINTMENT );
        AppointmentDTO appointment = StringUtils.isEmpty( strRefAppointment ) ? null
                : AppointmentService.buildAppointmentDTOFromRefAppointment( strRefAppointment );
        if ( appointment == null || appointment.getIsCancelled( ) )
        {
            return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
        }
        AppointmentFormDTO form = FormService.buildAppointmentForm( appointment.getIdForm( ), 0 );
        CalendarButtonConfig calendarButtonConfig = form.getCalendarButtonConfig( );
        if ( !calendarButtonConfig.isEnabled( ) || calendarButtonConfig.getOptions( ).stream( ).noneMatch( CalendarButtonConfig.VALUES_OPTIONS_ICS::contains ) )
        {
            return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
        }
        FormMessage formMessages = FormMessageService.findFormMessageByIdForm( appointment.getIdForm( ) );
        String strDescription = ( formMessages == null ) ? StringUtils.EMPTY
                : CalendarButtonService.toPlainText( buildTextAppointmentCreated( formMessages.getTextAppointmentCreated( ), appointment.getReference( ),
                        appointment.getStartingDateTime( ), appointment.getEndingDateTime( ) ) );
        String strIcs = CalendarButtonService.buildIcs( "appointment-" + appointment.getReference( ), form.getTitle( ), appointment.getStartingDateTime( ),
                appointment.getEndingDateTime( ), CalendarButtonService.getLocation( calendarButtonConfig, form.getAddress( ) ), strDescription,
                calendarButtonConfig.getAvailability( ) );
        return download( strIcs, "appointment-" + appointment.getReference( ) + ".ics", "text/calendar; charset=utf-8" );
    }

    /**
     * Redirect to the calendar of a form, keeping the reference of the appointment being rescheduled if any
     *
     * @param request
     *            the request
     * @param nIdForm
     *            the id of the form
     * @return the redirection to the calendar
     */
    private XPage redirectToCalendar( HttpServletRequest request, int nIdForm )
    {
        Map<String, String> parameters = new LinkedHashMap<>( );
        parameters.put( PARAMETER_ID_FORM, String.valueOf( nIdForm ) );
        parameters.put( PARAMETER_NB_PLACE_TO_TAKE, String.valueOf( _nNbPlacesToTake ) );
        if ( _validatedAppointment != null && _validatedAppointment.getIdAppointment( ) != 0
                && StringUtils.isNotEmpty( _validatedAppointment.getReference( ) ) )
        {
            parameters.put( PARAMETER_REF_APPOINTMENT, _validatedAppointment.getReference( ) );
        }
        return redirect( request, VIEW_APPOINTMENT_CALENDAR, parameters );
    }

    /**
     * Return to the display recap view with the new date selected on the calendar
     *
     * @param request
     *            the request
     * @return to the display recap view
     * @throws AccessDeniedException
     * @throws SiteMessageException
     */

    @View( VIEW_CHANGE_DATE_APPOINTMENT )
    public synchronized XPage getViewChangeDateAppointment( HttpServletRequest request )
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        LocalDateTime startingDateTime = parseStartingDateTime( request );
        if ( !StringUtils.isNumeric( strIdForm ) || startingDateTime == null || _validatedAppointment == null )
        {
            return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
        }
        Locale locale = getLocale( request );
        int nIdForm = Integer.parseInt( strIdForm );
        Form form = FormService.findFormLightByPrimaryKey( nIdForm );
        if ( form == null )
        {
            return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
        }

        if ( !isAppointmentOfForm( _validatedAppointment, nIdForm ) )
        {
            // the appointment to move belongs to another form: it is never moved to a slot of this one
            _validatedAppointment = null;
            return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
        }
        if ( !form.getIsActive( ) || _validatedAppointment.getStartingDateTime( ).isBefore( LocalDateTime.now( ) )
                || !isAuthorizedDate( startingDateTime ) )
        {
            _validatedAppointment = null;
            addError( ERROR_MESSAGE_FORM_NOT_ACTIVE, getLocale( request ) );
            return redirect( request, VIEW_APPOINTMENT_CALENDAR, PARAMETER_ID_FORM, form.getIdForm( ), PARAMETER_NB_PLACE_TO_TAKE, _nNbPlacesToTake );
        }
        int nNbConsecutiveSlot = ( _nNbPlacesToTake == 0 ) ? 1 : _nNbPlacesToTake;
        List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findListWeekDefinition( nIdForm );
        Map<WeekDefinition, ReservationRule> mapReservationRule = ReservationRuleService.findAllReservationRule( nIdForm, listWeekDefinition );
        List<Slot> listSlot = SlotService.buildListSlot( nIdForm, mapReservationRule, startingDateTime.toLocalDate( ), startingDateTime.toLocalDate( ) );
        listSlot = listSlot.stream( )
                .filter( s -> ( ( startingDateTime.compareTo( s.getStartingDateTime( ) ) <= 0 ) && ( s.getNbRemainingPlaces( ) > 0 ) && ( s.getIsOpen( ) ) ) )
                .limit( nNbConsecutiveSlot ).collect( Collectors.toList( ) );

        if ( listSlot == null || listSlot.stream( ).noneMatch( slot -> slot.getStartingDateTime( ).isEqual( startingDateTime ) )
                || ( _nNbPlacesToTake > 0 && listSlot.size( ) != _nNbPlacesToTake ) || !AppointmentUtilities.isConsecutiveSlots( listSlot ) )
        {
            addError( ERROR_MESSAGE_SLOT_FULL, getLocale( request ) );
            return redirectToCalendar( request, nIdForm );
        }

        boolean bool = true;
        _validatedAppointment.setSlot( null );
        _validatedAppointment.setNbMaxPotentialBookedSeats( 0 );
        for ( Slot slot : listSlot )
        {

            if ( slot.getIdSlot( ) == 0 )
            {

                slot = SlotSafeService.createSlot( slot );

            }
            else
            {

                slot = SlotService.findSlotById( slot.getIdSlot( ) );
            }

            // Need to check competitive access
            // May be the slot is already taken at the same time
            if ( slot.getNbPotentialRemainingPlaces( ) <= 0 )
            {
                addError( ERROR_MESSAGE_SLOT_FULL, locale );
                return redirectToCalendar( request, nIdForm );
            }

            _validatedAppointment.addSlot( slot );

            if ( bool )
            {
                _validatedAppointment.setDateOfTheAppointment( slot.getDate( ).format( Utilities.getFormatter( ) ) );
                ReservationRule reservationRule = ReservationRuleService.findReservationRuleByIdFormAndClosestToDateOfApply( nIdForm, slot.getDate( ) );
                _appointmentForm = FormService.buildAppointmentForm( nIdForm, reservationRule );
                bool = false;
            }
            AppointmentUtilities.holdSlotInSession( request, slot.getIdSlot( ), _validatedAppointment, _appointmentForm.getMaxPeoplePerAppointment( ) );
        }

        if ( _validatedAppointment.getNbMaxPotentialBookedSeats( ) == 0 )
        {
            addError( ERROR_MESSAGE_SLOT_FULL, locale );
            return redirectToCalendar( request, nIdForm );
        }

        for ( Response response : _validatedAppointment.getListResponse( ) )
        {
            if ( response.getFile( ) != null )
            {
            	// load from default generic attribute file service
            	File file = _fileService.load( response.getFile( ).getFileKey( ), null);

                response.setFile( file );
            }
        }

        Map<String, String> additionalParameters = new HashMap<>( );
        additionalParameters.put( PARAMETER_MODIF_DATE, "true" );
        additionalParameters.put( PARAMETER_ID_FORM, Integer.toString( nIdForm ) );
        return redirect( request, VIEW_DISPLAY_RECAP_APPOINTMENT, additionalParameters );
    }

    /**
     * Get the view of all the forms on front office side
     *
     * @param request
     *            the request
     * @return the xpage
     */
    @View( value = VIEW_APPOINTMENT_FORM_LIST, defaultView = true )
    public synchronized XPage getFormList( HttpServletRequest request )
    {
        Locale locale = getLocale( request );
        _appointmentForm = null;
        _validatedAppointment = null;
        String strHtmlContent = getFormListHtml( locale, new HashMap<>( _models.asMap( ) ) );

        XPage xPage = getXPage( );
        xPage.setContent( strHtmlContent );
        return xPage;
    }

    /**
     * Get the view for the user who wants to cancel its appointment
     *
     * @param request
     * @return the view
     */
    @View( VIEW_GET_VIEW_CANCEL_APPOINTMENT )
    public synchronized XPage getViewCancelAppointment( HttpServletRequest request )
    {
        String refAppointment = request.getParameter( PARAMETER_REF_APPOINTMENT );
        Appointment appointment = null;
        if ( StringUtils.isNotEmpty( refAppointment ) )
        {
            appointment = AppointmentService.findAppointmentByReference( refAppointment );
        }
        Map<String, Object> model = new HashMap<>( );
        // the errors of a refused cancellation (doCancelAppointment redirects here) are shown by the template; the common model goes first, the
        // values of this view (the user of the appointment…) must not be overwritten by it
        fillCommons( model );
        model.put( PARAMETER_REF_APPOINTMENT, refAppointment );
        model.put( SecurityTokenService.MARK_TOKEN, _securityTokenService.getToken( request, ACTION_DO_CANCEL_APPOINTMENT ) );
        if ( appointment != null )
        {

            if ( appointment.getIsCancelled( ) )
            {
                model.put( MARK_APPOINTMENT_ALREADY_CANCELLED, Boolean.TRUE );
            }

            int nIdAppointment = appointment.getIdAppointment( );
            AppointmentDTO appointmentDto = AppointmentService.buildAppointmentDTOFromIdAppointment( nIdAppointment );
            // Check if the appointment is passed
            if ( appointmentDto.getStartingDateTime( ).isBefore( LocalDateTime.now( ) ) )
            {
                model.put( MARK_APPOINTMENT_PASSED, Boolean.TRUE );
            }
            model.put( MARK_DATE_APPOINTMENT, appointmentDto.getDateOfTheAppointment( ) );
            model.put( MARK_STARTING_TIME_APPOINTMENT, appointmentDto.getStartingTime( ) );
            model.put( MARK_ENDING_TIME_APPOINTMENT, appointmentDto.getEndingTime( ) );
            model.put( MARK_PLACES, appointment.getNbPlaces( ) );
            model.put( MARK_FORM, FormService.buildAppointmentForm( appointmentDto.getIdForm( ), 0 ) );
            model.put( MARK_FORM_MESSAGES, FormMessageService.findFormMessageByIdForm( appointmentDto.getIdForm( ) ) );
            AppointmentDTO appointmentDTO = AppointmentService.buildAppointmentDTOFromIdAppointment( nIdAppointment );
            appointmentDTO.setListResponse( AppointmentResponseService.findAndBuildListResponseFront( nIdAppointment, request ) );
            appointmentDTO.setMapResponsesByIdEntry( AppointmentResponseService.buildMapFromListResponse( appointmentDTO.getListResponse( ) ) );
            model.put( MARK_LIST_RESPONSE_RECAP_DTO, AppointmentUtilities.buildListResponse( appointmentDTO, request, getLocale( request ) ) );
            model.put( MARK_USER, UserService.findUserById( appointment.getIdUser( ) ) );

        }
        else
        {
            model.put( MARK_NO_APPOINTMENT_WITH_THIS_REFERENCE, Boolean.TRUE );
        }
        Locale locale = getLocale( request );
        XPage xpage = getXPage( TEMPLATE_CANCEL_APPOINTMENT, locale, model );
        xpage.setTitle( I18nService.getLocalizedString( MESSAGE_CANCEL_APPOINTMENT_PAGE_TITLE, locale ) );
        return xpage;

    }

    /**
     * Cancel an appointment
     *
     * @param request
     * @return the confirmation view of the appointment cancelled
     */
    @Action( ACTION_DO_CANCEL_APPOINTMENT )
    public synchronized XPage doCancelAppointment( HttpServletRequest request ) throws AccessDeniedException
    {
        // CSRF Token control
        if ( !_securityTokenService.validate( request, ACTION_DO_CANCEL_APPOINTMENT ) )
        {
            throw new AccessDeniedException( MESSAGE_ERROR_TOKEN );
        }

        String strRef = request.getParameter( PARAMETER_REF_APPOINTMENT );
        if ( StringUtils.isNotEmpty( strRef ) )
        {
            Appointment appointment = AppointmentService.findAppointmentByReference( strRef );
            if ( appointment == null )
            {
                // Unknown reference: back to the cancel page, which says that no appointment has this reference
                Map<String, String> mapParameters = new HashMap<>( );
                mapParameters.put( PARAMETER_REF_APPOINTMENT, strRef );
                return redirect( request, VIEW_GET_VIEW_CANCEL_APPOINTMENT, mapParameters );
            }
            AppointmentDTO appointmentDto = AppointmentService.buildAppointmentDTOFromIdAppointment( appointment.getIdAppointment( ) );

            // Accept only one cancel !!!
            if ( !appointment.getIsCancelled( ) && !appointmentDto.getStartingDateTime( ).isBefore( LocalDateTime.now( ) ) )
            {
                // Check if the appointment is passed
                if ( appointment.getIdActionCancelled( ) > 0 )
                {
                    Map<String, String> mapCancelParameters = new HashMap<>( );
                    mapCancelParameters.put( PARAMETER_REF_APPOINTMENT, strRef );
                    // The workflow does nothing, without error, when the action cannot be processed (state changed, action removed)
                    if ( !_workflowService.canProcessAction( appointment.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE,
                            appointment.getIdActionCancelled( ), appointmentDto.getIdForm( ), request, true ) )
                    {
                        addError( MESSAGE_CANCEL_NOT_POSSIBLE, getLocale( request ) );
                        return redirect( request, VIEW_GET_VIEW_CANCEL_APPOINTMENT, mapCancelParameters );
                    }
                    try
                    {
                        _workflowService.doProcessAction( appointment.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE,
                                appointment.getIdActionCancelled( ), appointmentDto.getIdForm( ), request, request.getLocale( ), true, null );
                        AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( AppointmentWorkflowActionEvent.class ), new AppointmentWorkflowActionEvent( appointment.getIdAppointment( ), appointment.getIdActionCancelled( ) ) );
                    }
                    catch( Exception e )
                    {
                        if ( e.getCause( ) instanceof ResourceWorkflowLockedException )
                        {
                            // Another action is in progress on this appointment (double click, agent, other instance) or its state has changed
                            addError( MESSAGE_ACTION_LOCKED, getLocale( request ) );
                        }
                        else
                        {
                            LOGGER.error( "The workflow of the cancellation of the appointment {} failed", appointment.getIdAppointment( ), e );
                            addError( MESSAGE_CANCEL_NOT_POSSIBLE, getLocale( request ) );
                        }
                        return redirect( request, VIEW_GET_VIEW_CANCEL_APPOINTMENT, mapCancelParameters );
                    }
                }
                else
                {
                    appointment.setIsCancelled( Boolean.TRUE );
                    AppointmentService.updateAppointment( appointment );
                }
                LOGGER.info( "Appointment {} cancelled by its user", appointment.getIdAppointment( ) );
                Map<String, String> mapParameters = new HashMap<>( );
                if ( StringUtils.isNotEmpty( request.getParameter( PARAMETER_FROM_MY_APPOINTMENTS ) ) )
                {
                    String strReferer = request.getHeader( PARAMETER_REFERER );
                    if ( StringUtils.isNotEmpty( strReferer ) )
                    {
                        mapParameters.put( MARK_FROM_URL, strReferer );
                    }
                    mapParameters.put( PARAMETER_FROM_MY_APPOINTMENTS, request.getParameter( PARAMETER_FROM_MY_APPOINTMENTS ) );
                }
                mapParameters.put( PARAMETER_ID_FORM, Integer.toString( appointmentDto.getIdForm( ) ) );
                return redirect( request, VIEW_APPOINTMENT_CANCELED, mapParameters );
            }
        }
        return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
    }

    /**
     * Get the page to confirm that the appointment has been canceled
     *
     * @param request
     *            The request
     * @return The XPage to display
     */
    @View( VIEW_APPOINTMENT_CANCELED )
    public synchronized XPage getAppointmentCanceled( HttpServletRequest request )
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        if ( StringUtils.isNotEmpty( strIdForm ) && StringUtils.isNumeric( strIdForm ) )
        {
            int nIdForm = Integer.parseInt( strIdForm );
            Map<String, Object> model = new HashMap<>( );
            model.put( MARK_FORM_MESSAGES, FormMessageService.findFormMessageByIdForm( nIdForm ) );
            if ( Boolean.parseBoolean( request.getParameter( PARAMETER_FROM_MY_APPOINTMENTS ) ) )
            {
                String strFromUrl = request.getParameter( MARK_FROM_URL );
                // Only a URL of the site (or of an allowed host) may become the back link: no open redirection
                boolean bSafeFromUrl = StringUtils.isNotEmpty( strFromUrl ) && SecurityUtil.isInternalRedirectUrlSafe( strFromUrl, request );
                model.put( MARK_BACK_URL, bSafeFromUrl ? strFromUrl : getViewUrl( VIEW_GET_MY_APPOINTMENTS ) );
            }
            return getXPage( TEMPLATE_APPOINTMENT_CANCELED, getLocale( request ), model );
        }
        return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
    }

    /**
     * Get the page to view the appointments of a user
     *
     * @param request
     *            The request
     * @return The XPage to display
     * @throws UserNotSignedException
     *             If the authentication is enabled and the user has not signed in
     */
    @View( VIEW_GET_MY_APPOINTMENTS )
    public synchronized XPage getMyAppointments( HttpServletRequest request ) throws UserNotSignedException
    {
        if ( !SecurityService.isAuthenticationEnable( ) )
        {
            return redirectView( request, VIEW_APPOINTMENT_FORM_LIST );
        }
        Locale locale = getLocale( request );
        XPage xPage = getXPage( );
        xPage.setContent( getMyAppointmentsHtml( request, locale, new HashMap<>( _models.asMap( ) ) ) );
        xPage.setTitle( I18nService.getLocalizedString( MESSAGE_MY_APPOINTMENTS_PAGE_TITLE, locale ) );
        return xPage;
    }

    /**
     * Get the HTML content of the my appointment page of a user
     *
     * @param request
     *            The request
     * @param locale
     *            The locale
     * @return The HTML content, or null if the
     * @throws UserNotSignedException
     *             If the user has not signed in
     * @deprecated use {@link #getMyAppointmentsHtml(HttpServletRequest, Locale, Map)}
     */
    @Deprecated
    public static String getMyAppointmentsXPage( HttpServletRequest request, Locale locale, Map<String, Object> model ) throws UserNotSignedException
    {
        if ( !SecurityService.isAuthenticationEnable( ) )
        {
            return null;
        }
        LuteceUser luteceUser = SecurityService.getInstance( ).getRegisteredUser( request );
        if ( luteceUser == null )
        {
            throw new UserNotSignedException( );
        }
        AppointmentFilterDTO appointmentFilter = new AppointmentFilterDTO( );
        appointmentFilter.setGuid( luteceUser.getName( ) );
        List<AppointmentDTO> listAppointmentDTO = AppointmentService.findListAppointmentsDTOByFilter( appointmentFilter );
        WorkflowService workflowService = CDI.current( ).select( WorkflowService.class ).get( );
        for ( AppointmentDTO apptDto : listAppointmentDTO )
        {
            Form form = FormService.findFormLightByPrimaryKey( apptDto.getIdForm( ) );
            if ( form.getIdWorkflow( ) > 0 && workflowService.isAvailable( ) )
            {

                apptDto.setListWorkflowActions( workflowService.getActions( apptDto.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE,
                        form.getIdWorkflow( ), luteceUser ) );

            }
        }

        model = ( model == null ) ? new HashMap<>( ) : model;
        model.put( MARK_LIST_APPOINTMENTS, listAppointmentDTO );
        model.put( MARK_FORM_LIST, FormService.findAllInReferenceList( ) );
        model.put( MARK_LOCALE_DATE_TIME, LocalDateTime.now( ) );
        HtmlTemplate template = AppTemplateService.getTemplate( TEMPLATE_MY_APPOINTMENTS, locale, model );
        return template.getHtml( );
    }

    /**
     * Get the HTML content of a user's "My appointments" page
     *
     * @param request
     *            The request
     * @param locale
     *            The locale
     * @return The HTML content, or null if the user is not logged in
     * @throws UserNotSignedException
     *             If the user has not signed in
     */
    public static String getMyAppointmentsHtml( HttpServletRequest request, Locale locale, Map<String, Object> model ) throws UserNotSignedException
    {
        Map<String, Object> modelMyAppointments = ( model == null ) ? new HashMap<>( ) : model;
        if ( !fillMyAppointmentsModel( request, modelMyAppointments ) )
        {
            return null;
        }
        HtmlTemplate template = AppTemplateService.getTemplate( TEMPLATE_MY_APPOINTMENTS, locale, modelMyAppointments );
        return template.getHtml( );
    }

    /**
     * Fill a model with the appointments of the signed in user, their workflow actions, the list of forms and the current date time
     *
     * @param request
     *            The request
     * @param model
     *            The model to fill
     * @return false if the authentication is disabled (the model is left unchanged), true otherwise
     * @throws UserNotSignedException
     *             If the authentication is enabled and the user has not signed in
     */
    public static boolean fillMyAppointmentsModel( HttpServletRequest request, Map<String, Object> model ) throws UserNotSignedException
    {
        if ( !SecurityService.isAuthenticationEnable( ) )
        {
            return false;
        }
        LuteceUser luteceUser = SecurityService.getInstance( ).getRegisteredUser( request );
        if ( luteceUser == null )
        {
            throw new UserNotSignedException( );
        }
        AppointmentFilterDTO appointmentFilter = new AppointmentFilterDTO( );
        appointmentFilter.setGuid( luteceUser.getName( ) );
        List<AppointmentDTO> listAppointmentDTO = AppointmentService.findListAppointmentsDTOByFilter( appointmentFilter );
        WorkflowService workflowService = CDI.current( ).select( WorkflowService.class ).get( );
        for ( AppointmentDTO apptDto : listAppointmentDTO )
        {
            Form form = FormService.findFormLightByPrimaryKey( apptDto.getIdForm( ) );
            if ( form.getIdWorkflow( ) > 0 && workflowService.isAvailable( ) )
            {
                apptDto.setListWorkflowActions( workflowService.getActions( apptDto.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE,
                        form.getIdWorkflow( ), luteceUser ) );
            }
        }

        model.put( MARK_LIST_APPOINTMENTS, listAppointmentDTO );
        model.put( MARK_FORM_LIST, FormService.findAllInReferenceList( ) );
        model.put( MARK_LOCALE_DATE_TIME, LocalDateTime.now( ) );
        return true;
    }

    /**
     * Get the html content of the list of forms
     *
     * @param locale
     *            The locale
     * @param model
     *            The model
     * @return The HTML content to display
     */
    public static String getFormListHtml( Locale locale, Map<String, Object> model )
    {
        Map<String, Object> modelFormList = ( model == null ) ? new HashMap<>( ) : model;
        fillFormListModel( modelFormList );
        HtmlTemplate template = AppTemplateService.getTemplate( TEMPLATE_APPOINTMENT_FORM_LIST, locale, modelFormList );
        return template.getHtml( );
    }

    /**
     * Fill a model with the active forms displayed on portlet, sorted by title, and their icons
     *
     * @param model
     *            The model to fill
     */
    public static void fillFormListModel( Map<String, Object> model )
    {
        List<AppointmentFormDTO> listAppointmentForm = FormService.buildAllActiveAndDisplayedOnPortletAppointmentForm( );
        // We keep only the active
        if ( CollectionUtils.isNotEmpty( listAppointmentForm ) )
        {
            listAppointmentForm = listAppointmentForm.stream( )
                    .filter( a -> ( a.getDateStartValidity( ) != null ) && ( a.getDateStartValidity( ).toLocalDate( ).isBefore( LocalDate.now( ) )
                            || a.getDateStartValidity( ).toLocalDate( ).equals( LocalDate.now( ) ) ) )
                    .sorted( ( a1, a2 ) -> a1.getTitle( ).compareTo( a2.getTitle( ) ) ).collect( Collectors.toList( ) );
        }
        List<String> icons = new ArrayList<>( );
        for ( AppointmentFormDTO form : listAppointmentForm )
        {
            ImageResource img = form.getIcon( );
            if ( img == null || img.getImage( ) == null || StringUtils.isEmpty( img.getMimeType( ) )
                    || StringUtils.equals( img.getMimeType( ), MARK_ICON_NULL ) )
            {
                icons.add( MARK_ICON_NULL );
            }
            else
            {
                byte [ ] imgBytesAsBase64 = Base64.encodeBase64( img.getImage( ) );
                String imgDataAsBase64 = new String( imgBytesAsBase64 );
                String strMimeType = img.getMimeType( );
                String imgAsBase64 = MARK_DATA + MARK_COLON + strMimeType + MARK_SEMI_COLON + MARK_BASE_64 + MARK_COMMA + imgDataAsBase64;
                icons.add( imgAsBase64 );
            }
        }
        model.put( MARK_ICONS, icons );
        model.put( MARK_FORM_LIST, listAppointmentForm );
    }

    /**
     * Get the workflow action form before processing the action. An action without form is not processed here: the request
     * asks for a confirmation whose form posts the processing action.
     *
     * @param request
     *            The request
     * @return The HTML content to display, or the next URL to redirect the user to
     * @throws UserNotSignedException
     *             if the user is not signed in
     * @throws SiteMessageException
     *             to display the confirmation of an action without form
     */
    @View( VIEW_WORKFLOW_ACTION_FORM )
    public synchronized XPage getWorkflowActionForm( HttpServletRequest request ) throws UserNotSignedException, SiteMessageException
    {
        String strIdAction = request.getParameter( PARAMETER_ID_ACTION );
        String refAppointment = request.getParameter( PARAMETER_REF_APPOINTMENT );
        if ( StringUtils.isNotEmpty( strIdAction ) && StringUtils.isNumeric( strIdAction ) && StringUtils.isNotEmpty( refAppointment ) )
        {
            int nIdAction = Integer.parseInt( strIdAction );
            AppointmentDTO appointment = AppointmentService.buildAppointmentDTOFromRefAppointment( refAppointment );
            // Check if an appointment Object was found and built with the given reference
            if ( appointment == null )
            {
                // When the appointment Object doesn't exist, we display an error message to the user
                return getXPage( TEMPLATE_ERROR_APPOINTMENT_REFERENCE, getLocale( request ), (Map<String, Object>) null );
            }
            checkFrontWorkflowAction( appointment, appointment.getIdForm( ), nIdAction, request );
            if ( _workflowService.isDisplayTasksForm( nIdAction, getLocale( request ) ) )
            {
                List<ITask> listActionTasks = _taskService.isResolvable( )
                        ? _taskService.get( ).getListTaskByIdAction( nIdAction, getLocale( request ) )
                        : Collections.emptyList( );
                if ( listActionTasks.stream( ).anyMatch( task -> task.getTaskType( ).getKey( ).equals( "taskReportAppointment" ) ) )
                {
                    Map<String, String> additionalParameters = new HashMap<>( );
                    additionalParameters.put( PARAMETER_REF_APPOINTMENT, appointment.getReference( ) );
                    additionalParameters.put( PARAMETER_NB_PLACE_TO_TAKE, String.valueOf( appointment.getNbBookedSeats( ) ) );
                    additionalParameters.put( PARAMETER_ID_FORM, String.valueOf( appointment.getIdForm( ) ) );
                    return redirect( request, VIEW_APPOINTMENT_CALENDAR, additionalParameters );
                }
                String strHtmlTasksForm = _workflowService.getDisplayTasksForm( appointment.getIdAppointment( ),
                        Appointment.APPOINTMENT_RESOURCE_TYPE, nIdAction, request, getLocale( request ), null );
                _models.put( MARK_TASKS_FORM, HtmlMarkup.of( strHtmlTasksForm ) );
                _models.put( PARAMETER_ID_ACTION, nIdAction );
                _models.put( PARAMETER_REF_APPOINTMENT, refAppointment );
                // a new token at each display, also when the form is displayed again after a failed validation (the posted token is consumed)
                _models.put( SecurityTokenService.MARK_TOKEN, _securityTokenService.getToken( request, ACTION_DO_PROCESS_WORKFLOW_ACTION ) );

                return getXPage( TEMPLATE_TASKS_FORM_WORKFLOW, getLocale( request ), _models );
            }
            UrlItem url = new UrlItem( AppPathService.getPortalUrl( ) );
            url.addParameter( MVCUtils.PARAMETER_PAGE, XPAGE_NAME );
            url.addParameter( MVCUtils.PARAMETER_ACTION, ACTION_DO_PROCESS_WORKFLOW_ACTION );
            url.addParameter( PARAMETER_ID_ACTION, nIdAction );
            url.addParameter( PARAMETER_REF_APPOINTMENT, refAppointment );
            // the confirmation form posts the token of the action as a hidden field
            Map<String, Object> mapParameters = new HashMap<>( );
            mapParameters.put( SecurityTokenService.PARAMETER_TOKEN, _securityTokenService.getToken( request, ACTION_DO_PROCESS_WORKFLOW_ACTION ) );
            SiteMessageService.setMessage( request, MESSAGE_CONFIRM_WORKFLOW_ACTION, SiteMessage.TYPE_CONFIRMATION, url.getUrl( ), mapParameters );
        }
        return getMyAppointments( request );
    }

    /**
     * Do process a workflow action over an appointment
     *
     * @param request
     *            The request
     * @return The next URL to redirect to
     * @throws UserNotSignedException
     *             if the user is not signed in
     * @throws SiteMessageException
     *             when the task form, displayed again on an error, asks for a confirmation
     * @throws AccessDeniedException
     *             if the security token is invalid
     */
    @Action( ACTION_DO_PROCESS_WORKFLOW_ACTION )
    public synchronized XPage doProcessWorkflowAction( HttpServletRequest request ) throws UserNotSignedException, SiteMessageException, AccessDeniedException
    {
        // CSRF Token control
        if ( !_securityTokenService.validate( request, ACTION_DO_PROCESS_WORKFLOW_ACTION ) )
        {
            throw new AccessDeniedException( MESSAGE_ERROR_TOKEN );
        }
        LuteceUser luteceUser = SecurityService.getInstance( ).getRegisteredUser( request );
        String strIdAction = request.getParameter( PARAMETER_ID_ACTION );
        String refAppointment = request.getParameter( PARAMETER_REF_APPOINTMENT );
        if ( StringUtils.isNotEmpty( strIdAction ) && StringUtils.isNumeric( strIdAction ) && StringUtils.isNotEmpty( refAppointment ) )
        {
            int nIdAction = Integer.parseInt( strIdAction );
            Appointment appointment = AppointmentService.findAppointmentByReference( refAppointment );
            // Check if an appointment Object was found and built with the given reference
            if( appointment == null )
            {
            	// When the appointment Object doesn't exist, we display an error message to the user
            	return getXPage( TEMPLATE_ERROR_APPOINTMENT_REFERENCE, getLocale( request ), (Map<String, Object>) null );
            }
            int nIdAppointment = appointment.getIdAppointment( );

            List<AppointmentSlot> listApptSlot = appointment.getListAppointmentSlot( );
            Slot slot = SlotService.findSlotById( listApptSlot.get( 0 ).getIdSlot( ) );
            checkFrontWorkflowAction( appointment, slot.getIdForm( ), nIdAction, request );

            if ( request.getParameter( PARAMETER_BACK ) == null )
            {
                try
                {
                    if ( _workflowService.isDisplayTasksForm( nIdAction, getLocale( request ) ) )
                    {
                        if ( _workflowService.canProcessAction( nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE, nIdAction,
                                slot.getIdForm( ), request, false, luteceUser ) )
                        {

                            String strError = _workflowService.doSaveTasksForm( nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE, nIdAction,
                                    slot.getIdForm( ), request, getLocale( request ), luteceUser );
                            if ( strError != null )
                            {
                                // strError is the URL of the back-office message page: the task form is displayed again, with the posted values
                                // and the message of the task
                                LOGGER.debug( "Validation of the task form of the workflow action {} failed: {}", nIdAction, strError );
                                addError( getTaskFormErrorMessage( request, strError, getLocale( request ) ) );
                                return getWorkflowActionForm( request );
                            }
                            AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( AppointmentWorkflowActionEvent.class ), new AppointmentWorkflowActionEvent( nIdAppointment, nIdAction ) );
                        }
                        else
                        {

                            LOGGER.debug( "The workflow action {} cannot be done on the appointment {}", nIdAction, nIdAppointment );
                            addError( "Error Workflow can not process Action" );
                            return getMyAppointments( request );
                        }
                    }
                    else if ( _taskService.isResolvable( ) )
                    {
                        List<ITask> listActionTasks = _taskService.get( ).getListTaskByIdAction( nIdAction, getLocale( request ) );
                        for ( ITask task : listActionTasks )
                        {
                            if ( task.getTaskType( ).getKey( ).equals( "taskChangeAppointmentStatus" ) && ( appointment.getIsCancelled( ) ) )
                            {
                                for ( AppointmentSlot apptSlt : listApptSlot )
                                {

                                    Slot slt = SlotService.findSlotById( apptSlt.getIdSlot( ) );

                                    if ( apptSlt.getNbPlaces( ) > slt.getNbRemainingPlaces( ) )
                                    {
                                        LOGGER.debug( "The workflow action {} is refused on the appointment {}: the slot is full", nIdAction, nIdAppointment );
                                        addError( ERROR_MESSAGE_SLOT_FULL, getLocale( request ) );
                                        return getMyAppointments( request );

                                    }
                                }
                            }
                        }

                        _workflowService.doProcessAction( nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE, nIdAction, slot.getIdForm( ),
                                request, getLocale( request ), false, luteceUser );
                        AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( AppointmentWorkflowActionEvent.class ), new AppointmentWorkflowActionEvent( nIdAppointment, nIdAction ) );

                    }
                    addInfo( MESSAGE_WF_ACTION_SUCESS, getLocale( request ) );
                }
                catch( Exception e )
                {
                    if ( e.getCause( ) instanceof ResourceWorkflowLockedException )
                    {
                        addError( MESSAGE_ACTION_LOCKED, getLocale( request ) );
                    }
                    else
                    {
                        LOGGER.error( "The workflow action {} failed on the appointment {}", nIdAction, nIdAppointment, e );
                    }
                }

            }
        }
        return getMyAppointments( request );
    }

    /**
     * Returns the message of a failed validation of a workflow task form. The task components report it the back-office way: they store an
     * AdminMessage in the session and answer the URL of the back-office message page, which must not be shown to a front-office user.
     *
     * @param request
     *            The request
     * @param strError
     *            The error answered by the validation of the task form
     * @param locale
     *            The locale
     * @return the text of the message of the task, or a generic error message
     */
    static String getTaskFormErrorMessage( HttpServletRequest request, String strError, Locale locale )
    {
        AdminMessage message = strError.contains( AdminMessageService.getMessageRelativeUrl( ) ) ? AdminMessageService.getMessage( request ) : null;

        if ( message != null )
        {
            return message.getText( locale );
        }

        return I18nService.getLocalizedString( MESSAGE_WORKFLOW_ACTION_ERROR, locale );
    }

    /**
     * Get the URL
     *
     * @param request
     *            Get the URL to cancel an appointment in FO
     * @param appointment
     *            The appointment
     * @return The URL to cancel the appointment
     */
    public static String getCancelAppointmentUrl( HttpServletRequest request, Appointment appointment )
    {
        UrlItem urlItem = new UrlItem( AppPathService.getProdUrl( request ) + AppPathService.getPortalUrl( ) );
        urlItem.addParameter( MVCUtils.PARAMETER_PAGE, XPAGE_NAME );
        urlItem.addParameter( MVCUtils.PARAMETER_VIEW, VIEW_GET_VIEW_CANCEL_APPOINTMENT );
        urlItem.addParameter( PARAMETER_REF_APPOINTMENT, appointment.getReference( ) );
        return urlItem.getUrl( );
    }

    /**
     * Get the URL
     *
     * @param request
     *            Get the URL to cancel an appointment in FO
     * @param appointment
     *            The appointment
     * @return The URL to cancel the appointment
     */
    public static String getCancelAppointmentUrl( Appointment appointment )
    {
        UrlItem urlItem = new UrlItem( AppPathService.getProdUrl( StringUtils.EMPTY ) + AppPathService.getPortalUrl( ) );
        urlItem.addParameter( MVCUtils.PARAMETER_PAGE, XPAGE_NAME );
        urlItem.addParameter( MVCUtils.PARAMETER_VIEW, VIEW_GET_VIEW_CANCEL_APPOINTMENT );
        urlItem.addParameter( PARAMETER_REF_APPOINTMENT, appointment.getReference( ) );
        return urlItem.getUrl( );
    }

    /**
     * Get the URL
     *
     * @param request
     *            Get the URL to report an appointment in FO
     * @param appointment
     *            The appointment
     * @return The URL to report the appointment
     */
    public static String getReportAppointmentUrl( AppointmentDTO appointment )
    {
        UrlItem urlItem = new UrlItem( AppPathService.getProdUrl( StringUtils.EMPTY ) + AppPathService.getPortalUrl( ) );
        urlItem.addParameter( MVCUtils.PARAMETER_PAGE, XPAGE_NAME );
        urlItem.addParameter( MVCUtils.PARAMETER_VIEW, VIEW_APPOINTMENT_CALENDAR );
        urlItem.addParameter( PARAMETER_ID_FORM, appointment.getIdForm( ) );
        urlItem.addParameter( PARAMETER_NB_PLACE_TO_TAKE, appointment.getNbBookedSeats( ) );
        urlItem.addParameter( PARAMETER_REF_APPOINTMENT, appointment.getReference( ) );
        return urlItem.getUrl( );
    }

    /**
     * Set the user infos to the appointment DTO
     *
     * @param request
     *            the request
     * @param appointment
     *            the appointment DTO
     */
    public void setUserInfo( HttpServletRequest request, AppointmentDTO appointment )
    {
        if ( SecurityService.isAuthenticationEnable( ) && ( appointment != null ) )
        {
            LuteceUser user = SecurityService.getInstance( ).getRegisteredUser( request );

            if ( user != null )
            {
                appointment.setGuid( user.getName( ) );
                appointment.setFirstName( user.getUserInfo( AppPropertiesService.getProperty( PROPERTY_USER_ATTRIBUTE_FIRST_NAME, StringUtils.EMPTY ) ) );
                appointment.setEmail( user.getUserInfo( AppPropertiesService.getProperty( PROPERTY_USER_ATTRIBUTE_EMAIL, StringUtils.EMPTY ) ) );
                String lastName = user.getUserInfo( AppPropertiesService.getProperty( PROPERTY_USER_ATTRIBUTE_PREFERED_NAME, StringUtils.EMPTY ) );
                if ( ( lastName == null ) || lastName.isEmpty( ) )
                {
                    lastName = user.getUserInfo( AppPropertiesService.getProperty( PROPERTY_USER_ATTRIBUTE_LAST_NAME, StringUtils.EMPTY ) );
                }
                appointment.setLastName( lastName );
            }
        }
    }

    /**
     * check if authentication
     *
     * @param form
     *            Form
     * @param request
     *            HttpServletRequest
     * @throws UserNotSignedException
     *             exception if the form requires an authentication and the user is not logged
     * @throws SiteMessageException
     *             if the user does not have the role of the form
     */
    private void checkMyLuteceAuthentication( AppointmentFormDTO form, HttpServletRequest request ) throws UserNotSignedException, SiteMessageException
    {
        if ( !SecurityService.isAuthenticationEnable( ) )
        {
            return;
        }

        // Try to register the user in case of external authentication
        SecurityService securityService = SecurityService.getInstance( );
        if ( securityService.isExternalAuthentication( ) )
        {
            if ( form != null && form.getActiveAuthentication( ) )
            {
                // The authentication is external
                // Should register the user if it's not already done
                if ( securityService.getRegisteredUser( request ) == null && securityService.getRemoteUser( request ) == null )
                {
                    // Authentication is required to access to the portal
                    throw new UserNotSignedException( );
                }

                if ( !Form.ROLE_NONE.equals( form.getRole( ) ) && !securityService.isUserInRole( request, form.getRole( ) ) )
                {
                    // User must have the right role: the front office shows a message, not the admin access denied error
                    SiteMessageService.setMessage( request, MESSAGE_PAGE_ACCESS_DENIED, SiteMessage.TYPE_STOP );
                }
            }
        }
        else
        {
            // If portal authentication is enabled and user is null and the
            // requested URL
            // is not the login URL, user cannot access to Portal
            if ( form.getActiveAuthentication( ) && securityService.getRegisteredUser( request ) == null && !securityService.isLoginUrl( request ) )
            {
                // Authentication is required to access to the portal
                throw new UserNotSignedException( );
            }
            if ( form.getActiveAuthentication( ) && StringUtils.isNotEmpty( form.getRole( ) ) && !Form.ROLE_NONE.equals( form.getRole( ) )
                    && !securityService.isUserInRole( request, form.getRole( ) ) )
            {
                // The role of the form is required whatever the kind of authentication
                SiteMessageService.setMessage( request, MESSAGE_PAGE_ACCESS_DENIED, SiteMessage.TYPE_STOP );
            }
        }
    }

    /**
     * Check that a workflow action may be run from the front office on an appointment: the visitor is the signed-in owner of the
     * appointment, the form of the appointment has a workflow, the action is one of the actions this workflow offers to the visitor in
     * the current state of the appointment (the list of the "My appointments" page) and it can be processed now
     *
     * @param appointment
     *            the appointment
     * @param nIdForm
     *            the id of the form of the appointment
     * @param nIdAction
     *            the id of the workflow action
     * @param request
     *            the request
     * @throws SiteMessageException
     *             the access denied message, when the action is not allowed
     */
    private void checkFrontWorkflowAction( Appointment appointment, int nIdForm, int nIdAction, HttpServletRequest request ) throws SiteMessageException
    {
        if ( !isFrontWorkflowActionAllowed( appointment, nIdForm, nIdAction, request ) )
        {
            SecurityRefusalLog.log( "response.action.denied", SecurityRefusalLog.REASON_NOT_ALLOWED, SecurityRefusalLog.frontOfficeAccount( request ), request,
                    "appointment:" + appointment.getIdAppointment( ) + ",action:" + nIdAction + ",form:" + nIdForm );
            SiteMessageService.setMessage( request, MESSAGE_PAGE_ACCESS_DENIED, SiteMessage.TYPE_STOP );
        }
    }

    private boolean isFrontWorkflowActionAllowed( Appointment appointment, int nIdForm, int nIdAction, HttpServletRequest request )
    {
        LuteceUser luteceUser = SecurityService.getInstance( ).getRegisteredUser( request );
        if ( luteceUser == null || !_workflowService.isAvailable( ) )
        {
            return false;
        }
        fr.paris.lutece.plugins.appointment.business.user.User user = UserService.findUserById( appointment.getIdUser( ) );
        if ( user == null || StringUtils.isEmpty( user.getGuid( ) ) || !user.getGuid( ).equals( luteceUser.getName( ) ) )
        {
            return false;
        }
        Form form = FormService.findFormLightByPrimaryKey( nIdForm );
        if ( form == null || form.getIdWorkflow( ) <= 0 )
        {
            return false;
        }
        Collection<fr.paris.lutece.plugins.workflowcore.business.action.Action> listActions = _workflowService
                .getActions( appointment.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE, form.getIdWorkflow( ), luteceUser );
        if ( listActions == null || listActions.stream( ).noneMatch( action -> action.getId( ) == nIdAction ) )
        {
            return false;
        }
        return _workflowService.canProcessAction( appointment.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE, nIdAction, nIdForm, request,
                false, luteceUser );
    }

    /**
     * Check if the date are in the validity date display range of the form
     *
     * @param date
     *            the starting date of slot
     * @return true if the starting date of slot is displayed on FO
     */
    private boolean isAuthorizedDate( LocalDateTime date )
    {
        // Get the min time from now before a user can take an appointment (in hours)
        LocalDateTime startingDateOfDisplay = LocalDateTime.now( ).plusHours( _appointmentForm.getMinTimeBeforeAppointment( ) );
        // validity date range of the form
        LocalDateTime startingValidityDate = _appointmentForm.getDateStartValidity( ).toLocalDate( ).atStartOfDay( );
        if ( startingValidityDate.isAfter( startingDateOfDisplay ) )
        {
            startingDateOfDisplay = startingValidityDate;
        }
        // Calculate the ending date of display with the nb weeks to display since today
        // We calculate the number of weeks including the current week, so it and will end to the (n) next sunday
        LocalDate endingDateOfDisplay = AppointmentUtilities.getEndingDateOfDisplay( startingDateOfDisplay.toLocalDate( ), _appointmentForm.getNbWeeksToDisplay( ) );
        return !( date.toLocalDate( ).isAfter( endingDateOfDisplay ) || date.isBefore( startingDateOfDisplay ) );

    }

    /**
     * Fill the booking form of a form in advance, with the information another service knows of the user: the next
     * opening of the form of that form in this session shows it filled in.
     *
     * @param appointment
     *            the appointment being prepared, its form id set
     */
    public synchronized void prefillAppointment( AppointmentDTO appointment )
    {
        _notValidatedAppointment = appointment;
        _validatedAppointment = null;
    }

    /**
     * The slot start the booking form is asked for.
     *
     * @param request
     *            the request
     * @return the starting date time, null when the request carries none or a malformed one
     */
    private static LocalDateTime parseStartingDateTime( HttpServletRequest request )
    {
        String strStartingDateTime = request.getParameter( PARAMETER_STARTING_DATE_TIME );
        if ( StringUtils.isBlank( strStartingDateTime ) )
        {
            return null;
        }
        try
        {
            return LocalDateTime.parse( strStartingDateTime );
        }
        catch( DateTimeParseException e )
        {
            return null;
        }
    }
}
