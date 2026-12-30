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

import fr.paris.lutece.portal.service.security.AccessLoggerConstants;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import freemarker.core.TemplateHTMLOutputModel;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;

import fr.paris.lutece.api.user.User;
import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentResponseHome;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentSlot;
import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.business.message.FormMessage;
import fr.paris.lutece.plugins.appointment.business.planning.WeekDefinition;
import fr.paris.lutece.plugins.appointment.business.rule.FormRule;
import fr.paris.lutece.plugins.appointment.business.rule.ReservationRule;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.exception.AppointmentSavedException;
import fr.paris.lutece.plugins.appointment.exception.SlotFullException;
import fr.paris.lutece.plugins.appointment.service.AppointmentResourceIdService;
import fr.paris.lutece.plugins.appointment.service.AppointmentResponseService;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.appointment.service.AppointmentUtilities;
import fr.paris.lutece.plugins.appointment.service.CommentService;
import fr.paris.lutece.plugins.appointment.service.EntryService;
import fr.paris.lutece.plugins.appointment.service.FormMessageService;
import fr.paris.lutece.plugins.appointment.service.FormRuleService;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.service.ReservationRuleService;
import fr.paris.lutece.plugins.appointment.service.SlotSafeService;
import fr.paris.lutece.plugins.appointment.service.SlotService;
import fr.paris.lutece.plugins.appointment.service.Utilities;
import fr.paris.lutece.plugins.appointment.service.WeekDefinitionService;
import fr.paris.lutece.plugins.appointment.service.addon.AppointmentAddOnManager;
import fr.paris.lutece.plugins.appointment.service.export.AppointmentExportService;
import fr.paris.lutece.plugins.appointment.service.export.ExcelAppointmentGenerator;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentEvents;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentWorkflowActionEvent;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.spi.CDI;
import fr.paris.lutece.plugins.appointment.service.upload.AppointmentAsynchronousUploadHandler;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFilterDTO;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.plugins.filegenerator.service.TemporaryFileGeneratorService;
import fr.paris.lutece.plugins.genericattributes.business.Entry;
import fr.paris.lutece.plugins.genericattributes.business.EntryHome;
import fr.paris.lutece.plugins.genericattributes.business.GenericAttributeError;
import fr.paris.lutece.plugins.genericattributes.business.Response;
import fr.paris.lutece.plugins.genericattributes.business.ResponseHome;
import fr.paris.lutece.plugins.genericattributes.service.entrytype.EntryTypeServiceManager;
import fr.paris.lutece.plugins.genericattributes.service.file.GenericAttributeFileService;
import fr.paris.lutece.plugins.workflowcore.business.state.State;
import fr.paris.lutece.plugins.workflowcore.business.state.StateFilter;
import fr.paris.lutece.plugins.workflowcore.service.state.StateService;
import fr.paris.lutece.plugins.workflowcore.service.task.ITask;
import fr.paris.lutece.plugins.workflowcore.service.task.ITaskService;
import fr.paris.lutece.plugins.workflowcore.exception.ResourceWorkflowLockedException;
import fr.paris.lutece.portal.business.file.File;
import fr.paris.lutece.portal.business.user.AdminUser;
import fr.paris.lutece.portal.business.user.AdminUserHome;
import fr.paris.lutece.portal.service.admin.AccessDeniedException;
import fr.paris.lutece.portal.service.admin.AdminAuthenticationService;
import fr.paris.lutece.portal.service.i18n.I18nService;
import fr.paris.lutece.portal.service.mailinglist.AdminMailingListService;
import fr.paris.lutece.portal.service.message.AdminMessage;
import fr.paris.lutece.portal.service.message.AdminMessageService;
import fr.paris.lutece.portal.service.plugin.Plugin;
import fr.paris.lutece.portal.service.plugin.PluginService;
import fr.paris.lutece.portal.service.rbac.RBACService;
import fr.paris.lutece.portal.service.template.AppTemplateService;
import fr.paris.lutece.portal.service.template.HtmlMarkup;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import fr.paris.lutece.portal.service.util.AppPathService;
import fr.paris.lutece.portal.service.util.AppPropertiesService;
import fr.paris.lutece.portal.service.workflow.WorkflowService;
import fr.paris.lutece.portal.service.workgroup.AdminWorkgroupService;
import fr.paris.lutece.portal.util.mvc.admin.annotations.Controller;
import fr.paris.lutece.portal.web.cdi.mvc.Models;
import fr.paris.lutece.portal.web.constants.Parameters;
import fr.paris.lutece.portal.util.mvc.commons.annotations.Action;
import fr.paris.lutece.portal.util.mvc.commons.annotations.View;
import fr.paris.lutece.portal.util.mvc.utils.MVCUtils;
import fr.paris.lutece.portal.web.util.IPager;
import fr.paris.lutece.portal.web.util.Pager;
import fr.paris.lutece.util.ReferenceList;
import fr.paris.lutece.util.html.HtmlTemplate;
import fr.paris.lutece.util.url.UrlItem;

import jakarta.enterprise.context.SessionScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * This class provides the user interface to manage Appointment features ( manage, create, modify, remove )
 *
 * @author Laurent Payen
 *
 */
@SessionScoped
@Named
@Controller( controllerJsp = "ManageAppointments.jsp", controllerPath = "jsp/admin/plugins/appointment/", right = AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM, securityTokenEnabled = true )
public class AppointmentJspBean extends AbstractAppointmentJspBean
{
    private static final Logger LOGGER = LogManager.getLogger( );
    /**
     * Serial version UID
     */
    private static final long serialVersionUID = 1978001810468444844L;

    @Inject
    private WorkflowService _workflowService;

    @Inject
    private Instance<StateService> _stateService;

    @Inject
    private Instance<ITaskService> _taskService;
    @Inject
    private Models _models;
    @Inject
    private AppointmentAsynchronousUploadHandler _uploadHandler;
    @Inject
    private GenericAttributeFileService _fileService;
    @Inject
    private TemporaryFileGeneratorService _temporaryFileGeneratorService;

    @Inject
    @Pager( listBookmark = MARK_APPOINTMENT_LIST, defaultItemsPerPage = PROPERTY_DEFAULT_LIST_APPOINTMENT_PER_PAGE )
    private IPager<Integer, AppointmentDTO> _pager;

    // //////////////////////////////////////////////////////////////////////////
    // Constants

    // templates
    private static final String TEMPLATE_MANAGE_APPOINTMENTS_CALENDAR = "/admin/plugins/appointment/appointment/manage_appointments_calendar.html";
    private static final String TEMPLATE_MANAGE_APPOINTMENTS_CALENDAR_MULTI_SLOT = "/admin/plugins/appointment/appointment/manage_appointments_multislot_calendar.html";
    private static final String TEMPLATE_MANAGE_APPOINTMENTS_CALENDAR_GROUPED = "/admin/plugins/appointment/appointment/appointment_form_list_open_slots_grouped.html";
    private static final String TEMPLATE_CREATE_APPOINTMENT = "/admin/plugins/appointment/appointment/create_appointment.html";
    private static final String TEMPLATE_MANAGE_APPOINTMENTS = "/admin/plugins/appointment/appointment/manage_appointments.html";
    private static final String TEMPLATE_VIEW_APPOINTMENT = "/admin/plugins/appointment/appointment/view_appointment.html";
    private static final String TEMPLATE_HTML_CODE_FORM_ADMIN = "admin/plugins/appointment/html_code_form.html";
    private static final String TEMPLATE_APPOINTMENT_FORM_RECAP = "/admin/plugins/appointment/appointment/appointment_form_recap.html";
    private static final String TEMPLATE_TASKS_FORM_WORKFLOW = "admin/plugins/appointment/appointment/tasks_form_workflow.html";

    // Properties for page titles
    private static final String PROPERTY_PAGE_TITLE_MANAGE_APPOINTMENTS = "appointment.manageAppointments.pageTitle";
    private static final String PROPERTY_PAGE_TITLE_MANAGE_APPOINTMENTS_CALENDAR = "appointment.manageAppointmentCalendar.pageTitle";
    private static final String PROPERTY_PAGE_TITLE_CREATE_APPOINTMENT = "appointment.name.create";
    private static final String PROPERTY_PAGE_TITLE_VIEW_APPOINTMENT = "appointment.viewAppointment.pageTitle";
    private static final String PROPERTY_PAGE_TITLE_RECAP_APPOINTMENT = "appointment.appointmentApp.recap.title";
    private static final String PROPERTY_PAGE_TITLE_TASKS_FORM_WORKFLOW = "appointment.taskFormWorkflow.pageTitle";

    private static final String UNRESERVED = "appointment.message.labelStatusUnreserved";
    private static final String RESERVED = "appointment.message.labelStatusReserved";

    // Parameters
    private static final String PARAMETER_ID_RESPONSE = "idResponse";
    private static final String PARAMETER_STARTING_DATE_TIME = "starting_date_time";
    private static final String PARAMETER_ENDING_DATE_TIME = "ending_date_time";
    private static final String PARAMETER_STARTING_DATE_OF_DISPLAY = "starting_date_of_display";
    private static final String PARAMETER_STR_STARTING_DATE_OF_DISPLAY = "str_starting_date_of_display";
    private static final String PARAMETER_ENDING_DATE_OF_DISPLAY = "ending_date_of_display";
    private static final String PARAMETER_STR_ENDING_DATE_OF_DISPLAY = "str_ending_date_of_display";
    private static final String PARAMETER_DATE_OF_DISPLAY = "date_of_display";
    private static final String PARAMETER_DAY_OF_WEEK = "dow";
    private static final String PARAMETER_EVENTS = "events";
    private static final String MARK_SLOTS_OUT_OF_OPENING_HOURS = "slots_out_of_opening_hours";
    private static final String PARAMETER_EVENTS_COMMENTS = "comment_events";
    private static final String PARAMETER_MIN_DURATION = "min_duration";
    private static final String PARAMETER_MIN_TIME = "min_time";
    private static final String PARAMETER_MAX_TIME = "max_time";
    private static final String PARAMETER_ID_APPOINTMENT = "id_appointment";
    private static final String PARAMETER_ID_ACTION = "id_action";
    private static final String PARAMETER_ID_FORM = "id_form";
    private static final String PARAMETER_COME_FROM_CALENDAR = "comeFromCalendar";
    private static final String PARAMETER_EMAIL = "email";
    private static final String PARAMETER_EMAIL_CONFIRMATION = "emailConfirm";
    private static final String PARAMETER_FIRST_NAME = "firstname";
    private static final String PARAMETER_LAST_NAME = "lastname";
    private static final String PARAMETER_BACK = "back";
    // Parameters of the sort links of the @sort macro
    private static final String PARAMETER_ORDER_BY = Parameters.SORTED_ATTRIBUTE_NAME;
    private static final String PARAMETER_ORDER_ASC = Parameters.SORTED_ASC;
    private static final String PARAMETER_ID_APPOINTMENT_DELETE = "apmt";
    private static final String PARAMETER_DELETE_AND_BACK = "eraseAll";
    private static final String PARAMETER_SEARCH = "Search";
    private static final String PARAMETER_RESET = "reset";
    private static final String PARAMETER_NUMBER_OF_BOOKED_SEATS = "nbBookedSeats";
    private static final String PARAMETER_STATUS_CANCELLED = "status_cancelled";
    private static final String PARAMETER_MODIF_DATE = "modif_date";
    private static final String PARAMETER_IS_MODIFICATION = "is_modification";
    private static final String PARAMETER_NB_PLACE_TO_TAKE = "nbPlacesToTake";
    private static final String PARAMETER_SELECTED_DEFAULT_FIELD = "selectedDefaultFieldList";
    private static final String PARAMETER_SELECTED_CUSTOM_FIELD = "selectedCustomFieldList";
    private static final String PARAMETER_PAGE_INDEX = "page_index";

    // Markers
    private static final String MARK_TASKS_FORM = "tasks_form";
    private static final String MARK_WEBAPP_URL = "webapp_url";
    private static final String MARK_APPOINTMENT_LIST = "appointment_list";
    private static final String MARK_APPOINTMENT = "appointment";
    private static final String MARK_FORM_MESSAGES = "formMessages";
    private static final String MARK_FORM_HTML = "form_html";
    private static final String MARK_FORM = "form";
    private static final String MARK_MODIFICATION_DATE_APPOINTMENT = "modifDateAppointment";
    private static final String MARK_FORM_CALENDAR_ERRORS = "formCalendarErrors";
    private static final String MARK_FORM_ERRORS = "form_errors";
    private static final String MARK_LIST_ERRORS = "listAllErrors";
    private static final String MARK_LOCALE = "locale";
    private static final String MARK_PLACES = "nbplaces";
    private static final String MARK_STR_ENTRY = "str_entry";
    private static final String MARK_RIGHT_CREATE = "rightCreate";
    private static final String MARK_RIGHT_DELETE = "rightDelete";
    private static final String MARK_RIGHT_VIEW = "rightView";
    private static final String MARK_RIGHT_CHANGE_STATUS = "rightChangeStatus";
    private static final String MARK_FILTER = "filter";
    private static final String MARK_LIST_STATUS = "listStatus";
    private static final String MARK_RESOURCE_HISTORY = "resource_history";
    private static final String MARK_ADDON = "addon";
    private static final String MARK_LIST_RESPONSE_RECAP_DTO = "listResponseRecapDTO";
    private static final String PARAMETER_FILE_INDEX = "file_index";
    private static final String MARK_READ_ONLY_ENTRIES = "readOnlyEntries";
    private static final String MARK_READ_ONLY_ENTRY = "entry";
    private static final String MARK_READ_ONLY_LIST_RESPONSES = "list_responses";
    private static final String MARK_REGEX_URL = "regex_url";
    private static final String REGEX_URL = "((http|https)://)[a-zA-Z0-9@:\\-%.\\+~#?&//=]{2,256}\\.[a-z]{2,6}\\b([-a-zA-Z0-9@:%.\\+~#?&;//=]*)";
    private static final String MARK_LANGUAGE = "language";
    private static final String MARK_ACTIVATE_WORKFLOW = "activateWorkflow";
    private static final String MARK_FORM_OVERBOOKING_ALLOWED = "overbookingAllowed";
    private static final String MARK_DEFAULT_FIELD_LIST = "defaultFieldList";
    private static final String MARK_CUSTOM_FIELD_LIST = "customFieldList";
    private static final String MARK_IS_OVERBOOKING = "isOverbooking";
    private static final String MARK_MAILING_LIST = "mailing_list";
    private static final String MARK_USER_CREATOR = "userCreator";
    private static final String JSP_MANAGE_APPOINTMENTS = "jsp/admin/plugins/appointment/ManageAppointments.jsp";
    private static final String ERROR_MESSAGE_SLOT_FULL = "appointment.message.error.slotFull";
    private static final String ERROR_MESSAGE_LIST_NOT_AVAILABLE = "appointment.message.error.listNotAvailable";
    private static final String ERROR_MESSAGE_NB_PLACES_TO_TAKE = "appointment.message.error.nbPlacesToTake";
    private static final String ERROR_MESSAGE_SLOT_EDIT_TASK_EXPIRED_TIME = "appointment.message.error.appointment.edit.expired.time";
    private static final String MARK_APPOINTMENT_DESK_ENABLED = "isDeskInstalled";

    // Messages
    private static final String MESSAGE_CONFIRM_REMOVE_APPOINTMENT = "appointment.message.confirmRemoveAppointment";
    private static final String MESSAGE_CONFIRM_WORKFLOW_ACTION = "appointment.message.confirmWorkflowAction";
    private static final String MESSAGE_CONFIRM_REMOVE_MASSAPPOINTMENT = "appointment.message.confirmRemoveMassAppointment";
    private static final String ERROR_MESSAGE_NB_MAX_APPOINTMENTS_ON_A_CATEGORY = "appointment.validation.appointment.NbMaxAppointmentsOnCategory.error";
    private static final String ERROR_MESSAGE_NB_MIN_DAYS_BETWEEN_TWO_APPOINTMENTS = "appointment.validation.appointment.NbMinDaysBetweenTwoAppointments.error";
    private static final String ERROR_MESSAGE_NB_MAX_APPOINTMENTS_ON_A_PERIOD = "appointment.validation.appointment.NbMaxAppointmentsOnAPeriod.error";

    // Properties
    private static final String PROPERTY_DEFAULT_LIST_APPOINTMENT_PER_PAGE = "appointment.listAppointments.itemsPerPage";
    private static final String PROPERTY_NB_WEEKS_TO_DISPLAY_IN_BO = "appointment.nbWeeksToDisplayInBO";
    private static final String PROPERTY_MODULE_APPOINTMENT_DESK_NAME = "appointment.moduleAppointmentDesk.name";

    // Views
    private static final String VIEW_MANAGE_APPOINTMENTS = "manageAppointments";
    private static final String VIEW_CREATE_APPOINTMENT = "createAppointment";
    private static final String VIEW_VIEW_APPOINTMENT = "viewAppointment";
    private static final String VIEW_DISPLAY_RECAP_APPOINTMENT = "displayRecapAppointment";
    private static final String VIEW_CALENDAR_MANAGE_APPOINTMENTS = "viewCalendarManageAppointment";
    private static final String VIEW_WORKFLOW_ACTION_FORM = "viewWorkflowActionForm";
    private static final String VIEW_CHANGE_DATE_APPOINTMENT = "viewChangeDateAppointment";
    private static final String VIEW_DOWNLOAD_FILE = "downloadFile";
    private static final String VIEW_DOWNLOAD_FILE_FROM_SESSION = "downloadFileFromSession";

    // Actions
    private static final String ACTION_DO_VALIDATE_FORM = "doValidateForm";
    private static final String ACTION_REMOVE_APPOINTMENT = "removeAppointment";
    private static final String ACTION_REMOVE_MASSAPPOINTMENT = "removeMassAppointment";
    private static final String VIEW_CONFIRM_REMOVE_APPOINTMENT = "confirmRemoveAppointment";
    private static final String ACTION_CONFIRM_REMOVE_MASS_APPOINTMENT = "confirmRemoveMassAppointment";
    private static final String ACTION_DO_MAKE_APPOINTMENT = "doMakeAppointment";
    private static final String ACTION_DO_PROCESS_WORKFLOW_ACTION = "doProcessWorkflowAction";
    private static final String ACTION_DO_CHANGE_APPOINTMENT_STATUS = "doChangeAppointmentStatus";
    private static final String ACTION_EXPORT_APPOINTMENTS = "doExportAppointments";

    // Infos
    private static final String INFO_APPOINTMENT_CREATED = "appointment.info.appointment.created";
    private static final String INFO_APPOINTMENT_REMOVED = "appointment.info.appointment.removed";
    private static final String INFO_APPOINTMENT_MASSREMOVED = "appointment.info.appointment.removed";

    // Error
    private static final String ERROR_MESSAGE_FORM_NOT_ACTIVE = "appointment.validation.appointment.formNotActive";
    private static final String ERROR_MESSAGE_NO_STARTING_VALIDITY_DATE = "appointment.validation.appointment.noStartingValidityDate";
    private static final String ERROR_MESSAGE_FORM_NO_MORE_VALID = "appointment.validation.appointment.formNoMoreValid";
    private static final String MESSAGE_UNVAILABLE_SLOT = "appointment.message.error.slotFull";
    private static final String MESSAGE_ACTION_LOCKED = "appointment.message.error.actionLocked";
    private static final String ERROR_MESSAGE_REPORT_APPOINTMENT = "appointment.message.error.report.appointment";
    private static final String ERROR_MESSAGE_EMPTY_RESERVATIONS_RULES = "appointment.message.error.empty.reservationsRules";

    // Constants
    public static final String ACTIVATEWORKFLOW = AppPropertiesService.getProperty( "appointment.activate.workflow" );
    public static final String PREVIOUS_FORM = "calendar";
    private static final String DATE_APPOINTMENT = "date_appointment";
    // services

    // Session variable to store working values
    private int _nNbPlacesToTake;
    private AppointmentFilterDTO _filter;
    private AppointmentFormDTO _appointmentForm;
    private AppointmentDTO _notValidatedAppointment;
    private AppointmentDTO _validatedAppointment;
    // The holds created by the changes of date, by id of appointment then by id of slot: a change of date gives back only its own
    // holds (two tabs of the session may move two appointments, with overlapping requests: concurrent maps)
    private Map<Integer, Map<Integer, Integer>> _mapChangeDateHolds = new ConcurrentHashMap<>( );
    List<GenericAttributeError> listFormErrors = new ArrayList<>( );
    Plugin _moduleAppointmentDesk = PluginService.getPlugin( AppPropertiesService.getProperty( PROPERTY_MODULE_APPOINTMENT_DESK_NAME ) );

    /**
     * Get the page to manage appointments. Appointments are displayed in a calendar.
     *
     * @param request
     *            The request
     * @return The HTML code to display
     * @throws AccessDeniedException
     */
    @View( value = VIEW_CALENDAR_MANAGE_APPOINTMENTS, defaultView = true, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String getViewCalendarManageAppointments( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        if ( !StringUtils.isNumeric( strIdForm ) )
        {
            return redirect( request, AppointmentFormJspBean.getURLManageAppointmentForms( request ) );
        }

        if ( !isAuthorizedForm( Integer.parseInt( strIdForm ), AppointmentResourceIdService.PERMISSION_VIEW_FORM ) )
        {
            throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_VIEW_FORM );
        }

        cleanSession( request.getSession( ) );
        String strIdAppointment = request.getParameter( PARAMETER_ID_APPOINTMENT );
        String nbPlacesToTake = request.getParameter( PARAMETER_NB_PLACE_TO_TAKE );
        boolean bError = false;

        if ( StringUtils.isNotEmpty( strIdAppointment ) )
        {
            // If we want to change the date of an appointment: it must be an appointment of the checked form, the agent
            // must be allowed to see it, and it is never moved to another form
            AppointmentDTO appointmentDTO = getAuthorizedAppointment( NumberUtils.toInt( strIdAppointment, -1 ),
                    AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
            if ( appointmentDTO.getIdForm( ) != Integer.parseInt( strIdForm ) )
            {
                throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
            }
            if ( appointmentDTO.getIsCancelled( ) )
            {
                addError( ERROR_MESSAGE_REPORT_APPOINTMENT, getLocale( ) );
                bError = true;
            }
            else
            {
                _validatedAppointment = appointmentDTO;
                AppointmentService.addAppointmentResponses( _validatedAppointment );
                nbPlacesToTake = Integer.toString( _validatedAppointment.getNbBookedSeats( ) );
            }
        }
        int nIdForm = Integer.parseInt( strIdForm );
        AppointmentFormDTO appointmentForm = FormService.buildAppointmentFormWithoutReservationRule( nIdForm );

        if ( !appointmentForm.getIsActive( ) )
        {
            addError( ERROR_MESSAGE_FORM_NOT_ACTIVE, getLocale( ) );
            bError = true;
        }
        // Check if the date of display and the endDateOfDisplay are in the
        // validity date range of the form
        if ( appointmentForm.getDateStartValidity( ) == null )
        {
            addError( ERROR_MESSAGE_NO_STARTING_VALIDITY_DATE, getLocale( ) );
            bError = true;
        }

        int nNbWeeksToDisplay = AppPropertiesService.getPropertyInt( PROPERTY_NB_WEEKS_TO_DISPLAY_IN_BO, appointmentForm.getNbWeeksToDisplay( ) );
        LocalDate startingDateOfDisplay = LocalDate.now( ).minusWeeks( nNbWeeksToDisplay );
        LocalDate endingDateOfDisplay = LocalDate.now( ).plusWeeks( nNbWeeksToDisplay );
        if ( appointmentForm.getDateEndValidity( ) != null )
        {
            if ( startingDateOfDisplay.isAfter( endingDateOfDisplay ) )
            {
                addError( ERROR_MESSAGE_FORM_NO_MORE_VALID, getLocale( ) );
                bError = true;
            }
            if ( endingDateOfDisplay.isAfter( appointmentForm.getDateEndValidity( ).toLocalDate( ) ) )
            {
                endingDateOfDisplay = appointmentForm.getDateEndValidity( ).toLocalDate( );
            }
        }
        String strDateOfDisplay = request.getParameter( PARAMETER_DATE_OF_DISPLAY );
        LocalDate dateOfDisplay = LocalDate.now( );
        if ( StringUtils.isNotEmpty( strDateOfDisplay ) )
        {
            dateOfDisplay = LocalDate.parse( strDateOfDisplay );
        }
        List<Slot> listSlot = new ArrayList<>( );
        List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findListWeekDefinition( nIdForm );
        Map<WeekDefinition, ReservationRule> mapReservationRule = ReservationRuleService.findAllReservationRule( nIdForm, listWeekDefinition );
        List<ReservationRule> listReservationRules = new ArrayList<>( mapReservationRule.values( ) );

        LocalTime maxEndingTime = WeekDefinitionService.getMaxEndingTimeOfAListOfWeekDefinition( listReservationRules );
        LocalTime minStartingTime = WeekDefinitionService.getMinStartingTimeOfAListOfWeekDefinition( listReservationRules );

        if ( listReservationRules.isEmpty( ) )
        {
            addError( ERROR_MESSAGE_EMPTY_RESERVATIONS_RULES, getLocale( ) );
            // Reset range to prevent calendar crash on empty rules
            minStartingTime = LocalTime.MIN;
            maxEndingTime = LocalTime.NOON;
            bError = true;
        }

        List<String> listDayOfWeek = new ArrayList<>( WeekDefinitionService.getSetDaysOfWeekOfAListOfWeekDefinitionForFullCalendar( listReservationRules ) );
        List<Slot> listSlotOutOfOpeningHours = new ArrayList<>( );
        if ( !bError )
        {

            boolean isNewNbPlacesToTake = ( nbPlacesToTake != null && StringUtils.isNumeric( nbPlacesToTake ) );
            if ( appointmentForm.getIsMultislotAppointment( ) && ( ( _nNbPlacesToTake != 0 || isNewNbPlacesToTake ) && nbPlacesToTake != null ) )
            {

                _nNbPlacesToTake = isNewNbPlacesToTake ? parseNbPlacesToTake( nbPlacesToTake, appointmentForm.getNbConsecutiveSlots( ) ) : _nNbPlacesToTake;
                if ( _nNbPlacesToTake < 1 )
                {
                    // Out of 1..max consecutive slots of the form: one slot
                    _nNbPlacesToTake = 1;
                    addError( ERROR_MESSAGE_NB_PLACES_TO_TAKE, getLocale( ) );
                }
                listSlot = SlotService.buildListSlot( nIdForm, mapReservationRule, startingDateOfDisplay, endingDateOfDisplay, _nNbPlacesToTake,
                        appointmentForm.getBoOverbooking( ) && RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm,
                                AppointmentResourceIdService.PERMISSION_OVERBOOKING_FORM, (User) getUser( ) ) );

            }
            else
            {

                _nNbPlacesToTake = 0;
                listSlot = SlotService.buildListSlot( nIdForm, mapReservationRule, startingDateOfDisplay, endingDateOfDisplay );
            }

            listSlotOutOfOpeningHours = findSlotsOutOfOpeningHours( nIdForm, listSlot, startingDateOfDisplay, endingDateOfDisplay );
            listSlotOutOfOpeningHours.forEach( slot -> slot.setIsOpen( Boolean.FALSE ) );
            listSlot.addAll( listSlotOutOfOpeningHours );

            // Tag as passed the slots passed
            List<Slot> listSlotsPassed = listSlot.stream( ).filter( s -> s.getEndingDateTime( ).isBefore( LocalDateTime.now( ) ) )
                    .collect( Collectors.toList( ) );
            for ( Slot slotPassed : listSlotsPassed )
            {
                slotPassed.setIsPassed( Boolean.TRUE );
            }
        }
        if ( bError )
        {
            _models.put( MARK_FORM_CALENDAR_ERRORS, bError );
        }
        // If we change the date of an appointment
        // filter the list of slot with only the ones that have enough places at
        // the moment of the edition
        if ( _validatedAppointment != null )
        {
            int nbBookedSeats = _validatedAppointment.getNbBookedSeats( );
            // The places this session holds itself (a slot chosen, then Back from the recap) are not taken for this agent: the slot
            // stays in the calendar and can be chosen again, it is still full for the others
            Map<Integer, Integer> mapPlacesHeldInSession = AppointmentUtilities.getPlacesHeldInSession( request );
            for ( Slot slot : listSlot )
            {
                Integer nbPlacesHeld = ( slot.getIdSlot( ) != 0 ) ? mapPlacesHeldInSession.get( slot.getIdSlot( ) ) : null;
                if ( nbPlacesHeld != null )
                {
                    slot.setNbPotentialRemainingPlaces( slot.getNbPotentialRemainingPlaces( ) + nbPlacesHeld );
                }
            }
            listSlot = listSlot.stream( ).filter( s -> s.getNbPotentialRemainingPlaces( ) >= nbBookedSeats && s.getIsOpen( ) ).collect( Collectors.toList( ) );
            _models.put( MARK_MODIFICATION_DATE_APPOINTMENT, true );
        }
        else
        {
            _models.put( MARK_MODIFICATION_DATE_APPOINTMENT, false );
        }

        _models.put( MARK_FORM, appointmentForm );
        _models.put( PARAMETER_ID_FORM, nIdForm );
        _models.put( MARK_FORM_MESSAGES, FormMessageService.findFormMessageByIdForm( nIdForm ) );
        _models.put( PARAMETER_STARTING_DATE_OF_DISPLAY, startingDateOfDisplay );
        _models.put( PARAMETER_STR_STARTING_DATE_OF_DISPLAY, startingDateOfDisplay.format( Utilities.getFormatter( ) ) );
        _models.put( PARAMETER_ENDING_DATE_OF_DISPLAY, endingDateOfDisplay );
        _models.put( PARAMETER_STR_ENDING_DATE_OF_DISPLAY, endingDateOfDisplay.format( Utilities.getFormatter( ) ) );
        _models.put( PARAMETER_DATE_OF_DISPLAY, dateOfDisplay );
        _models.put( PARAMETER_DAY_OF_WEEK, listDayOfWeek );
        _models.put( PARAMETER_EVENTS, listSlot );
        _models.put( MARK_SLOTS_OUT_OF_OPENING_HOURS, listSlotOutOfOpeningHours.stream( ).map( Slot::getIdSlot ).collect( Collectors.toList( ) ) );
        _models.put( PARAMETER_EVENTS_COMMENTS, CommentService
                .buildCommentDTO( CommentService.finListComments( Date.valueOf( startingDateOfDisplay ), Date.valueOf( endingDateOfDisplay ), nIdForm ) ) );
        _models.put( PARAMETER_MIN_TIME, minStartingTime );
        _models.put( PARAMETER_MAX_TIME, maxEndingTime );
        _models.put( PARAMETER_MIN_DURATION, LocalTime.MIN.plusMinutes( AppointmentUtilities.THIRTY_MINUTES ) );
        _models.put( MARK_FORM_OVERBOOKING_ALLOWED, appointmentForm.getBoOverbooking( ) && RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm,

                AppointmentResourceIdService.PERMISSION_OVERBOOKING_FORM, (User) getUser( ) ) );
        _models.put( MARK_LOCALE, getLocale( ) );
        _models.put( MARK_MAILING_LIST, AdminMailingListService.getMailingLists( getUser( ) ) );
        _models.put( AppointmentUtilities.MARK_PERMISSION_ADD_COMMENT, String.valueOf( RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE,
                String.valueOf( appointmentForm.getIdForm( ) ), AppointmentResourceIdService.PERMISSION_ADD_COMMENT_FORM, (User) getUser( ) ) ) );
        _models.put( AppointmentUtilities.MARK_PERMISSION_MODERATE_COMMENT, String.valueOf( RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE,
                String.valueOf( appointmentForm.getIdForm( ) ), AppointmentResourceIdService.PERMISSION_MODERATE_COMMENT_FORM, (User) getUser( ) ) ) );
        _models.put( AppointmentUtilities.MARK_PERMISSION_ACCESS_CODE, getUser( ).getAccessCode( ) );
        _models.put( MARK_APPOINTMENT_DESK_ENABLED, ( _moduleAppointmentDesk != null && _moduleAppointmentDesk.isInstalled( ) ) );

        _models.put( MARK_WEBAPP_URL, AppPathService.getBaseUrl( request ) );
        if ( appointmentForm.getIsMultislotAppointment( ) && _nNbPlacesToTake <= 0 )
        {

            return getPage( PROPERTY_PAGE_TITLE_MANAGE_APPOINTMENTS_CALENDAR, TEMPLATE_MANAGE_APPOINTMENTS_CALENDAR_MULTI_SLOT, _models );

        }
        else
            if ( appointmentForm.getIsMultislotAppointment( ) && _nNbPlacesToTake >= 1 )
            {

                return getPage( PROPERTY_PAGE_TITLE_MANAGE_APPOINTMENTS_CALENDAR, TEMPLATE_MANAGE_APPOINTMENTS_CALENDAR_GROUPED, _models );

            }
            else
            {

                return getPage( PROPERTY_PAGE_TITLE_MANAGE_APPOINTMENTS_CALENDAR, TEMPLATE_MANAGE_APPOINTMENTS_CALENDAR, _models );
            }
    }

    /**
     * Find the slots with appointments that are not in the list of slots built from the typical weeks, because they are out of the opening hours
     *
     * @param nIdForm
     *            the form id
     * @param listSlot
     *            the list of slots built from the typical weeks
     * @param startingDate
     *            the starting date of the period
     * @param endingDate
     *            the ending date of the period
     * @return the slots with appointments out of the opening hours
     */
    private List<Slot> findSlotsOutOfOpeningHours( int nIdForm, List<Slot> listSlot, LocalDate startingDate, LocalDate endingDate )
    {
        Set<Integer> setIdSlotBuilt = listSlot.stream( ).map( Slot::getIdSlot ).collect( Collectors.toSet( ) );

        return SlotService.findSlotWithAppointmentByDateRange( nIdForm, startingDate.atStartOfDay( ), endingDate.atTime( LocalTime.MAX ) ).stream( )
                .filter( slot -> slot.getNbPlacesTaken( ) > 0 && !setIdSlotBuilt.contains( slot.getIdSlot( ) ) ).collect( Collectors.toList( ) );
    }

    /**
     * Get the page to manage appointments. The list needs the permission to view the appointments of the form. A user who can only view the
     * form goes back to its calendar, with a message: the slots of the calendar and the breadcrumb lead to the list.
     *
     * @param request
     *            The request
     * @return The HTML code to display
     * @throws AccessDeniedException
     *             If the user can view neither the appointments nor the form
     */
    @View( value = VIEW_MANAGE_APPOINTMENTS, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String getManageAppointments( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        if ( !StringUtils.isNumeric( strIdForm ) )
        {
            return redirect( request, AppointmentFormJspBean.getURLManageAppointmentForms( request ) );
        }

        if ( !isAuthorizedForm( Integer.parseInt( strIdForm ), AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT ) )
        {
            return redirectToCalendar( request, strIdForm );
        }
        String strModifDateAppointment = request.getParameter( PARAMETER_MODIF_DATE );
        if ( strModifDateAppointment != null && Boolean.parseBoolean( strModifDateAppointment ) )
        {
            return getViewChangeDateAppointment( request );
        }
        // Clean session
        _uploadHandler.removeSessionFiles( request.getSession( ) );
        _notValidatedAppointment = null;
        _validatedAppointment = null;
        _appointmentForm = null;
        int nIdForm = Integer.parseInt( strIdForm );

        // If it is a new search
        if ( request.getParameter( PARAMETER_SEARCH ) != null )
        {
            if ( _filter == null )
            {
                _filter = new AppointmentFilterDTO( );
                _filter.setIdForm( nIdForm );
            }
            // Populate the filter: its form stays the checked one, whatever the request says (idForm, id_form...)
            populate( _filter, request );
            _filter.setIdForm( nIdForm );
        }
        else
            if ( request.getParameter( PARAMETER_RESET ) != null || _filter == null || _filter.getIdForm( ) != nIdForm )
            {
                _filter = new AppointmentFilterDTO( );
                _filter.setIdForm( nIdForm );
                // if we come from the calendar, need to get the starting and ending
                // time of the slot
                String strStartingDateTime = request.getParameter( PARAMETER_STARTING_DATE_TIME );
                String strEndingDateTime = request.getParameter( PARAMETER_ENDING_DATE_TIME );
                if ( strStartingDateTime != null && strEndingDateTime != null )
                {
                    LocalDateTime startingDateTime = LocalDateTime.parse( strStartingDateTime );
                    LocalDateTime endingDateTime = LocalDateTime.parse( strEndingDateTime );
                    _filter.setStartingDateOfSearch( Date.valueOf( startingDateTime.toLocalDate( ) ) );
                    _filter.setStartingTimeOfSearch( startingDateTime.toLocalTime( ).toString( ) );
                    _filter.setEndingDateOfSearch( Date.valueOf( endingDateTime.toLocalDate( ) ) );
                    _filter.setEndingTimeOfSearch( endingDateTime.toLocalTime( ).toString( ) );
                }
            }
        // Sorting
        String strOrderBy = request.getParameter( PARAMETER_ORDER_BY );
        String strOrderAsc = request.getParameter( PARAMETER_ORDER_ASC );
        if ( strOrderBy == null )
        {
            strOrderBy = DATE_APPOINTMENT;
        }

        boolean bAsc = Boolean.FALSE;
        if ( strOrderAsc != null )
        {
            bAsc = Boolean.parseBoolean( strOrderAsc );
        }
        _filter.setOrderBy( strOrderBy );
        _filter.setOrderAsc( bAsc );

        // Mass deletion
        if ( StringUtils.isNotEmpty( request.getParameter( PARAMETER_DELETE_AND_BACK ) ) )
        {
            String [ ] tabIdAppointmentToDelete = request.getParameterValues( PARAMETER_ID_APPOINTMENT_DELETE );
            if ( tabIdAppointmentToDelete != null )
            {
                request.getSession( ).setAttribute( PARAMETER_ID_APPOINTMENT_DELETE, tabIdAppointmentToDelete );
                return getConfirmRemoveMassAppointment( request, nIdForm );
            }
        }

        UrlItem url = new UrlItem( JSP_MANAGE_APPOINTMENTS );
        url.addParameter( MVCUtils.PARAMETER_VIEW, VIEW_MANAGE_APPOINTMENTS );
        url.addParameter( PARAMETER_ID_FORM, strIdForm );
        _pager.withBaseUrl( url.getUrl( ) );

        boolean bRefreshIds = request.getParameter( PARAMETER_SEARCH ) != null
                || request.getParameter( PARAMETER_RESET ) != null
                || request.getParameter( PARAMETER_ORDER_BY ) != null
                || request.getParameter( PARAMETER_PAGE_INDEX ) == null;

        if ( bRefreshIds )
        {
            _pager.withIdList( AppointmentService.findListAppointmentsIdsByFilter( _filter ) );
        }

        // The pager loads the page through a callback: give it the filter, not the field of the session bean
        AppointmentFilterDTO filter = _filter;
        _pager.populateModels( request, _models, listIds -> loadAppointmentDTOs( listIds, filter ), getLocale( ) );

        AppointmentFormDTO form = FormService.buildAppointmentFormLight( nIdForm );
        User user = getUser( );
        _models.put( MARK_FORM, form );
        _models.put( MARK_FORM_MESSAGES, FormMessageService.findFormMessageByIdForm( nIdForm ) );
        _models.put( MARK_LANGUAGE, getLocale( ) );
        _models.put( MARK_ACTIVATE_WORKFLOW, ACTIVATEWORKFLOW );
        _models.put( MARK_FILTER, _filter );
        _models.put( MARK_LIST_STATUS, getListStatus( ) );
        _models.put( MARK_RIGHT_CREATE,
                RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm, AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT, user ) );
        _models.put( MARK_RIGHT_DELETE,
                RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm, AppointmentResourceIdService.PERMISSION_DELETE_APPOINTMENT, user ) );
        _models.put( MARK_RIGHT_VIEW,
                RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT, user ) );
        _models.put( MARK_RIGHT_CHANGE_STATUS, RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm,
                AppointmentResourceIdService.PERMISSION_CHANGE_APPOINTMENT_STATUS, user ) );
        _models.put( MARK_DEFAULT_FIELD_LIST, AppointmentExportService.getDefaultColumnList( getLocale( ) ) );
        _models.put( MARK_CUSTOM_FIELD_LIST, AppointmentExportService.getCustomColumnList( strIdForm ) );
        _models.put( MARK_LOCALE, getLocale( ) );
        _models.put( MARK_APPOINTMENT_DESK_ENABLED, ( _moduleAppointmentDesk != null && _moduleAppointmentDesk.isInstalled( ) ) );

        return getPage( PROPERTY_PAGE_TITLE_MANAGE_APPOINTMENTS, TEMPLATE_MANAGE_APPOINTMENTS, _models );
    }

    /**
     * Manages the removal form of a appointment whose identifier is in the HTTP request
     *
     * @param request
     *            The HTTP request
     * @return the HTML code to confirm
     */
    @View( value = VIEW_CONFIRM_REMOVE_APPOINTMENT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String getConfirmRemoveAppointment( HttpServletRequest request )
    {
        UrlItem url = new UrlItem( getActionUrl( ACTION_REMOVE_APPOINTMENT ) );
        url.addParameter( PARAMETER_ID_APPOINTMENT, request.getParameter( PARAMETER_ID_APPOINTMENT ) );
        url.addParameter( PARAMETER_ID_FORM, request.getParameter( PARAMETER_ID_FORM ) );
        String strMessageUrl = AdminMessageService.getMessageUrl( request, MESSAGE_CONFIRM_REMOVE_APPOINTMENT, url.getUrl( ), AdminMessage.TYPE_CONFIRMATION );
        return redirect( request, strMessageUrl );
    }

    /**
     * Handles the removal form of a appointment
     *
     * @param request
     *            The HTTP request
     * @return the JSP URL to display the form to manage appointments
     * @throws AccessDeniedException
     *             If the user is not authorized to access this feature
     */

    @Action( value = ACTION_REMOVE_APPOINTMENT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String doRemoveAppointment( HttpServletRequest request ) throws AccessDeniedException
    {
        int nIdAppointment = Integer.parseInt( request.getParameter( PARAMETER_ID_APPOINTMENT ) );
        Integer idForm = getAuthorizedAppointment( nIdAppointment, AppointmentResourceIdService.PERMISSION_DELETE_APPOINTMENT ).getIdForm( );
        AppointmentService.deleteAppointment( nIdAppointment );
        releaseChangeDateHolds( request, nIdAppointment );
        logAdminAction( AccessLoggerConstants.EVENT_TYPE_DELETE, "appointment.removeAppointment", Map.of( "id_appointment", nIdAppointment ) );
        addInfo( INFO_APPOINTMENT_REMOVED, getLocale( ) );

        return redirect( request, VIEW_MANAGE_APPOINTMENTS, PARAMETER_ID_FORM, idForm );
    }

    /**
     * Manages the removal form of a appointment whose identifier is in the HTTP request
     *
     * @param request
     *            The HTTP request
     * @return the HTML code to confirm
     */
    @Action( value = ACTION_CONFIRM_REMOVE_MASS_APPOINTMENT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String getConfirmRemoveMassAppointment( HttpServletRequest request, int nIdForm )
    {
        UrlItem url = new UrlItem( getActionUrl( ACTION_REMOVE_MASSAPPOINTMENT ) );
        url.addParameter( PARAMETER_ID_FORM, nIdForm );
        String strMessageUrl = AdminMessageService.getMessageUrl( request, MESSAGE_CONFIRM_REMOVE_MASSAPPOINTMENT, url.getUrl( ),
                AdminMessage.TYPE_CONFIRMATION );
        return redirect( request, strMessageUrl );
    }

    /**
     * Handles the removal form of a appointment
     *
     * @param request
     *            The HTTP request
     * @return the JSP URL to display the form to manage appointments
     * @throws AccessDeniedException
     *             If the user is not authorized to access this feature
     */
    @Action( value = ACTION_REMOVE_MASSAPPOINTMENT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String doRemoveMassAppointment( HttpServletRequest request ) throws AccessDeniedException
    {
        String [ ] tabIdAppointmentToDelete = (String [ ]) request.getSession( ).getAttribute( PARAMETER_ID_APPOINTMENT_DELETE );
        request.getSession( ).removeAttribute( PARAMETER_ID_APPOINTMENT_DELETE );
        Integer idForm = Integer.parseInt( request.getParameter( PARAMETER_ID_FORM ) );
        if ( !RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, Integer.toString( idForm ),
                AppointmentResourceIdService.PERMISSION_DELETE_APPOINTMENT, (User) getUser( ) ) )
        {
            throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_DELETE_APPOINTMENT );
        }
        if ( tabIdAppointmentToDelete != null )
        {
            for ( String strIdAppointment : tabIdAppointmentToDelete )
            {
                getAuthorizedAppointment( Integer.parseInt( strIdAppointment ), AppointmentResourceIdService.PERMISSION_DELETE_APPOINTMENT );
            }
            int nDone = 0;
            boolean bCompleted = false;
            try
            {
                for ( String strIdAppointment : tabIdAppointmentToDelete )
                {
                    AppointmentService.deleteAppointment( Integer.valueOf( strIdAppointment ) );
                    nDone++;
                    logAdminAction( AccessLoggerConstants.EVENT_TYPE_DELETE, "appointment.removeAppointment", Map.of( "id_appointment", Integer.valueOf( strIdAppointment ) ) );
                }
                bCompleted = true;
            }
            finally
            {
                logAdminBulkAction( AccessLoggerConstants.EVENT_TYPE_DELETE, "appointment.removeMassAppointment", tabIdAppointmentToDelete.length, nDone, bCompleted,
                        Map.of( "id_form", idForm ) );
            }
            addInfo( INFO_APPOINTMENT_MASSREMOVED, getLocale( ) );
        }

        return redirect( request, VIEW_MANAGE_APPOINTMENTS, PARAMETER_ID_FORM, idForm );
    }

    /**
     * Load an appointment and check a permission on its own form: the form given in the request may be another one
     *
     * @param nIdAppointment
     *            the appointment id
     * @param strPermission
     *            the permission
     * @return the appointment
     * @throws AccessDeniedException
     *             if the appointment does not exist or the user does not have the permission on its form
     */
    private AppointmentDTO getAuthorizedAppointment( int nIdAppointment, String strPermission ) throws AccessDeniedException
    {
        AppointmentDTO appointmentDTO = AppointmentService.buildAppointmentDTOFromIdAppointment( nIdAppointment );
        if ( appointmentDTO == null || !isAuthorizedForm( appointmentDTO.getIdForm( ), strPermission ) )
        {
            throw new AccessDeniedException( strPermission );
        }
        return appointmentDTO;
    }

    /**
     * Check a permission on a form and its workgroup: the list of forms hides the forms of the other workgroups, their pages are refused too
     *
     * @param nIdForm
     *            the form id
     * @param strPermission
     *            the permission
     * @return true if the user has the permission on the form and belongs to its workgroup
     */
    private boolean isAuthorizedForm( int nIdForm, String strPermission )
    {
        Form form = FormService.findFormLightByPrimaryKey( nIdForm );
        return form != null && RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, Integer.toString( nIdForm ), strPermission, (User) getUser( ) )
                && AdminWorkgroupService.isAuthorized( form, (User) getUser( ) );
    }

    /**
     * Go back from the list of the appointments to the calendar of the form, on the day of the slot asked for if there is one
     *
     * @param request
     *            the request
     * @param strIdForm
     *            the form id
     * @return the redirection
     * @throws AccessDeniedException
     *             if the user cannot view the form
     */
    private String redirectToCalendar( HttpServletRequest request, String strIdForm ) throws AccessDeniedException
    {
        if ( !isAuthorizedForm( Integer.parseInt( strIdForm ), AppointmentResourceIdService.PERMISSION_VIEW_FORM ) )
        {
            throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        }
        addError( ERROR_MESSAGE_LIST_NOT_AVAILABLE, getLocale( ) );
        Map<String, String> additionalParameters = new HashMap<>( );
        additionalParameters.put( PARAMETER_ID_FORM, strIdForm );
        String strStartingDateTime = request.getParameter( PARAMETER_STARTING_DATE_TIME );
        if ( StringUtils.isNotEmpty( strStartingDateTime ) )
        {
            try
            {
                additionalParameters.put( PARAMETER_DATE_OF_DISPLAY, LocalDateTime.parse( strStartingDateTime ).toLocalDate( ).toString( ) );
            }
            catch( DateTimeParseException e )
            {
                LOGGER.debug( "The starting date is not a date: the calendar opens on its default day" );
            }
        }
        return redirect( request, VIEW_CALENDAR_MANAGE_APPOINTMENTS, additionalParameters );
    }

    /**
     * Read a number of consecutive slots to book: it must be between 1 and the maximum of the form
     *
     * @param strNbPlacesToTake
     *            the value of the request
     * @param nNbConsecutiveSlotsMax
     *            the maximum number of consecutive slots of the form (at least 1)
     * @return the number, or -1 if the value is not a number between 1 and the maximum
     */
    static int parseNbPlacesToTake( String strNbPlacesToTake, int nNbConsecutiveSlotsMax )
    {
        int nNbPlacesToTake = NumberUtils.toInt( StringUtils.trim( strNbPlacesToTake ), -1 );
        int nMax = Math.max( 1, nNbConsecutiveSlotsMax );
        return ( nNbPlacesToTake >= 1 && nNbPlacesToTake <= nMax ) ? nNbPlacesToTake : -1;
    }

    /**
     * View details of an appointment
     *
     * @param request
     *            The request
     * @return The HTML content to display
     * @throws AccessDeniedException
     *             If the user is not authorized to access this feature
     * @throws FileServiceException
     *             If there is an error with the file service
     */
    @View( value = VIEW_VIEW_APPOINTMENT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String getViewAppointment( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdAppointment = request.getParameter( PARAMETER_ID_APPOINTMENT );
        int nIdAppointment = Integer.parseInt( strIdAppointment );
        AppointmentDTO appointmentDTO = getAuthorizedAppointment( nIdAppointment, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        int nIdForm = appointmentDTO.getIdForm( );
        String strIdForm = Integer.toString( nIdForm );
        Form form = FormService.findFormLightByPrimaryKey( nIdForm );
        _models.put( MARK_APPOINTMENT, appointmentDTO );
        if ( appointmentDTO.getAdminUserCreate( ) != null )
        {

            _models.put( MARK_USER_CREATOR, AdminUserHome.findUserByLogin( appointmentDTO.getAdminUserCreate( ) ) );
        }
        _models.put( MARK_FORM_MESSAGES, FormMessageService.findFormMessageByIdForm( nIdForm ) );
        _models.put( MARK_FORM, form );
        if ( ( form.getIdWorkflow( ) > 0 ) && _workflowService.isAvailable( ) )
        {
            _models.put( MARK_RESOURCE_HISTORY, HtmlMarkup.of( _workflowService.getDisplayDocumentHistory( nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE,
                    form.getIdWorkflow( ), request, getLocale( ), (User) getUser( ) ) ) );
        }
        if ( ( form.getIdWorkflow( ) > 0 ) && _workflowService.isAvailable( ) )
        {
            int nIdWorkflow = form.getIdWorkflow( );
            StateFilter stateFilter = new StateFilter( );
            stateFilter.setIdWorkflow( nIdWorkflow );
            State stateAppointment = _stateService.isResolvable( )
                    ? _stateService.get( ).findByResource( appointmentDTO.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE, nIdWorkflow )
                    : null;
            if ( stateAppointment != null )
            {
                appointmentDTO.setState( stateAppointment );
            }
            appointmentDTO.setListWorkflowActions( _workflowService.getActions( appointmentDTO.getIdAppointment( ),
                    Appointment.APPOINTMENT_RESOURCE_TYPE, form.getIdWorkflow( ), (User) getUser( ) ) );
        }
        Locale locale = getLocale( );
        List<Response> listResponse = AppointmentResponseService.findListResponse( nIdAppointment );
        for ( Response response : listResponse )
        {
            if ( response.getFile( ) != null )
            {
            	// load from default generic attribute file service
            	File file = _fileService.load( response.getFile( ).getFileKey( ), null);


                response.setFile( file );
            }
            if ( response.getEntry( ) != null )
            {
                response.setEntry( EntryHome.findByPrimaryKey( response.getEntry( ).getIdEntry( ) ) );
            }
        }
        appointmentDTO.setListResponse( listResponse );
        _models.put( MARK_LIST_RESPONSE_RECAP_DTO, AppointmentUtilities.buildListResponse( appointmentDTO, request, locale ) );
        _models.put( MARK_READ_ONLY_ENTRIES, buildReadOnlyEntries( listResponse, locale ) );
        _models.put( MARK_ADDON, HtmlMarkup.of( AppointmentAddOnManager.getAppointmentAddOn( appointmentDTO.getIdAppointment( ), getLocale( ) ) ) );
        User user = getUser( );
        _models.put( MARK_RIGHT_CREATE,
                RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm, AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT, user ) );
        _models.put( MARK_RIGHT_DELETE,
                RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm, AppointmentResourceIdService.PERMISSION_DELETE_APPOINTMENT, user ) );
        _models.put( MARK_RIGHT_VIEW,
                RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT, user ) );
        _models.put( MARK_RIGHT_CHANGE_STATUS, RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm,
                AppointmentResourceIdService.PERMISSION_CHANGE_APPOINTMENT_STATUS, user ) );
        _models.put( MARK_LANGUAGE, getLocale( ) );
        _models.put( MARK_ACTIVATE_WORKFLOW, ACTIVATEWORKFLOW );
        _models.put( MARK_LOCALE, getLocale( ) );
        return getPage( PROPERTY_PAGE_TITLE_VIEW_APPOINTMENT, TEMPLATE_VIEW_APPOINTMENT, _models );
    }

    /**
     * Do download a file from an appointment response
     *
     * @param request
     *            The request
     * @param response
     *            The response
     * @return nothing.
     * @throws AccessDeniedException
     *             If the user is not authorized to access this feature
     */
    @Action( value = ACTION_EXPORT_APPOINTMENTS, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String doExportAppointments( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        if ( StringUtils.isEmpty( strIdForm ) || !StringUtils.isNumeric( strIdForm ) )
        {
            return redirect( request, AppointmentFormJspBean.getURLManageAppointmentForms( request ) );
        }
        if ( !isAuthorizedForm( Integer.parseInt( strIdForm ), AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT ) )
        {
            throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        }
        Locale locale = getLocale( );
        List<AppointmentDTO> listAppointmentsDTO = new ArrayList<>( );
        if ( _filter != null && _filter.getIdForm( ) == Integer.parseInt( strIdForm ) )
        {

            listAppointmentsDTO = AppointmentService.findListAppointmentsDTOByFilter( _filter );
        }

        List<String> defaultColumnList = new ArrayList<>( );
        List<Integer> customColumnList = new ArrayList<>( );
        if ( ArrayUtils.isNotEmpty( request.getParameterValues( PARAMETER_SELECTED_DEFAULT_FIELD ) ) )
        {
            defaultColumnList = Arrays.asList( request.getParameterValues( PARAMETER_SELECTED_DEFAULT_FIELD ) );
        }
        if ( ArrayUtils.isNotEmpty( request.getParameterValues( PARAMETER_SELECTED_CUSTOM_FIELD ) ) )
        {
            customColumnList = Arrays.asList( request.getParameterValues( PARAMETER_SELECTED_CUSTOM_FIELD ) ).stream( ).map( Integer::parseInt )
                    .collect( Collectors.toList( ) );
        }

        ExcelAppointmentGenerator generator = new ExcelAppointmentGenerator( defaultColumnList, locale, listAppointmentsDTO, customColumnList );

        _temporaryFileGeneratorService.generateFile( generator, getUser( ) );
        logAdminAction( AccessLoggerConstants.EVENT_TYPE_READ, "appointment.exportAppointments", Map.of( "id_form", Integer.parseInt( strIdForm ), "appointments", listAppointmentsDTO.size( ) ) );
        addInfo( "appointment.export.async.message", getLocale( ) );

        return getManageAppointments( request );
    }

    /**
     * Returns the form to create an appointment
     *
     * @param request
     *            The HTTP request
     * @return the HTML code of the appointment form
     * @throws AccessDeniedException
     *             If the user is not authorized to access this feature
     */
    @View( value = VIEW_CREATE_APPOINTMENT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String getViewCreateAppointment( HttpServletRequest request ) throws AccessDeniedException
    {
        clearUploadFilesIfNeeded( request.getSession( ) );
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        int nIdForm = Integer.parseInt( strIdForm );

        String strNbPlacesToTake = request.getParameter( PARAMETER_NB_PLACE_TO_TAKE );
        if ( !isAuthorizedForm( nIdForm, AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT ) )
        {
            throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT );
        }
        FormRule formRule = FormRuleService.findFormRuleWithFormId( nIdForm );
        // A full slot can be booked only when the form allows the overbooking AND the agent has the permission
        boolean bOverbookingAllowed = formRule.getBoOverbooking( ) && RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm,
                AppointmentResourceIdService.PERMISSION_OVERBOOKING_FORM, (User) getUser( ) );
        Locale locale = getLocale( );

        String isModification = request.getParameter( PARAMETER_IS_MODIFICATION );
        boolean bModificationForm = false;
        List<Slot> listSlot = null;
        if ( isModification != null )

        {
            bModificationForm = true;

        }
        else
        {
            if ( strNbPlacesToTake != null )
            {
                Form form = FormService.findFormLightByPrimaryKey( nIdForm );
                _nNbPlacesToTake = parseNbPlacesToTake( strNbPlacesToTake, form.getNbConsecutiveSlots( ) );
                if ( _nNbPlacesToTake < 1 )
                {
                    // Refused: the session keeps no value, the next booking starts again from one slot
                    _nNbPlacesToTake = 0;
                    return redirect( request, AdminMessageService.getMessageUrl( request, ERROR_MESSAGE_NB_PLACES_TO_TAKE, AdminMessage.TYPE_STOP ) );
                }
            }
            int nNbConsecutiveSlot = ( _nNbPlacesToTake == 0 ) ? 1 : _nNbPlacesToTake;
            LocalDateTime startingDateTime = LocalDateTime.parse( request.getParameter( PARAMETER_STARTING_DATE_TIME ) );

            // Get all the week definitions
            List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findListWeekDefinition( nIdForm );
            Map<WeekDefinition, ReservationRule> mapReservationRule = ReservationRuleService.findAllReservationRule( nIdForm, listWeekDefinition );

            listSlot = SlotService.buildListSlot( nIdForm, mapReservationRule, startingDateTime.toLocalDate( ), startingDateTime.toLocalDate( ) );

            if ( bOverbookingAllowed )
            {
                listSlot = listSlot.stream( ).filter( s -> ( ( startingDateTime.compareTo( s.getStartingDateTime( ) ) <= 0 ) && ( s.getIsOpen( ) ) ) )
                        .limit( nNbConsecutiveSlot ).collect( Collectors.toList( ) );

            }
            else
            {
                listSlot = listSlot.stream( ).filter(
                        s -> ( ( startingDateTime.compareTo( s.getStartingDateTime( ) ) <= 0 ) && ( s.getNbRemainingPlaces( ) > 0 ) && ( s.getIsOpen( ) ) ) )
                        .limit( nNbConsecutiveSlot ).collect( Collectors.toList( ) );

            }
            if ( listSlot == null || listSlot.stream( ).noneMatch( slot -> slot.getStartingDateTime( ).isEqual( startingDateTime ) )
                    || ( _nNbPlacesToTake > 0 && _nNbPlacesToTake != listSlot.size( ) ) || !AppointmentUtilities.isConsecutiveSlots( listSlot ) )
            {
                return redirect( request, AdminMessageService.getMessageUrl( request, ERROR_MESSAGE_SLOT_FULL, AdminMessage.TYPE_STOP ) );
            }
        }

        if ( !bModificationForm )
        {
            // A booking left unfinished in the session on another form is not continued here: its answers belong to the
            // questions of that form
            if ( _notValidatedAppointment != null && _notValidatedAppointment.getIdForm( ) != nIdForm )
            {
                _notValidatedAppointment = null;
            }
            if ( _validatedAppointment != null && _validatedAppointment.getIdForm( ) != nIdForm )
            {
                _validatedAppointment = null;
            }
        }

        // Get the not validated appointment in session if it exists

        if ( _notValidatedAppointment == null )
        {

            if ( _validatedAppointment != null )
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
        else
            if ( _nNbPlacesToTake == 0 && bModificationForm )
            {
                _nNbPlacesToTake = _notValidatedAppointment.getNbBookedSeats( );
            }
        if ( !bModificationForm )
        {
            boolean bool = true;
            // Displayed again after a refused validation: the places this session still holds on the slots are its own, keep them
            // instead of holding them a second time (the slot would look full)
            int nHeldSeats = _notValidatedAppointment.getNbMaxPotentialBookedSeats( );
            boolean bSlotsHeld = nHeldSeats > 0
                    && listSlot.stream( ).allMatch( s -> s.getIdSlot( ) != 0 && AppointmentUtilities.isSlotHeldInSession( request, s.getIdSlot( ) ) );
            _notValidatedAppointment.setSlot( null );
            _notValidatedAppointment.setIdForm( nIdForm );
            _notValidatedAppointment.setNbMaxPotentialBookedSeats( 0 );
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
                if ( !bSlotsHeld && slot.getNbPotentialRemainingPlaces( ) <= 0 && !bOverbookingAllowed )
                {
                    _notValidatedAppointment = null;
                    return redirect( request, AdminMessageService.getMessageUrl( request, ERROR_MESSAGE_SLOT_FULL, AdminMessage.TYPE_STOP ) );
                }

                _notValidatedAppointment.addSlot( slot );

                if ( bool )
                {

                    LocalDateTime startingDateTime = LocalDateTime.parse( request.getParameter( PARAMETER_STARTING_DATE_TIME ) );

                    _notValidatedAppointment.setDateOfTheAppointment( slot.getDate( ).format( Utilities.getFormatter( ) ) );
                    _notValidatedAppointment.setEndingDateTime( listSlot.get( listSlot.size( ) - 1 ).getEndingDateTime( ) );
                    _notValidatedAppointment.setStartingDateTime( startingDateTime );
                    ReservationRule reservationRule = ReservationRuleService.findReservationRuleByIdFormAndClosestToDateOfApply( nIdForm, slot.getDate( ) );
                    _appointmentForm = FormService.buildAppointmentForm( nIdForm, reservationRule );
                    bool = false;
                }
                if ( !bSlotsHeld )
                {
                    AppointmentUtilities.holdSlotInSession( request, slot.getIdSlot( ), _notValidatedAppointment, _appointmentForm.getMaxPeoplePerAppointment( ) );
                }
            }
            if ( bSlotsHeld )
            {
                _notValidatedAppointment.setNbMaxPotentialBookedSeats( nHeldSeats );
            }

            if ( _notValidatedAppointment.getNbMaxPotentialBookedSeats( ) == 0 && !bOverbookingAllowed )

            {
                return redirect( request, AdminMessageService.getMessageUrl( request, ERROR_MESSAGE_SLOT_FULL, AdminMessage.TYPE_STOP ) );
            }
        }

        if ( CollectionUtils.isNotEmpty( listFormErrors ) )
        {
            _models.put( MARK_FORM_ERRORS, listFormErrors );
            listFormErrors = new ArrayList<>( );
        }
        List<Entry> listEntryFirstLevel = EntryService.getFilter( _appointmentForm.getIdForm( ), false );
        StringBuilder strBuffer = new StringBuilder( );
        Map<String, Object> entryModel = new HashMap<>( _models.asMap( ) );
        for ( Entry entry : listEntryFirstLevel )
        {
            EntryService.getHtmlEntry( entryModel, entry.getIdEntry( ), strBuffer, locale, false, _notValidatedAppointment );
        }

        boolean isOverbooking = !_appointmentForm.getIsMultislotAppointment( ) && formRule.getBoOverbooking( ) && RBACService
                .isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm, AppointmentResourceIdService.PERMISSION_OVERBOOKING_FORM, (User) getUser( ) );

        _models.put( MARK_STR_ENTRY, HtmlMarkup.of( strBuffer.toString( ) ) );
        _models.put( MARK_FORM, _appointmentForm );
        _models.put( MARK_APPOINTMENT, _notValidatedAppointment );
        _models.put( PARAMETER_DATE_OF_DISPLAY, _notValidatedAppointment.getSlot( ).get( 0 ).getDate( ) );
        _models.put( MARK_PLACES, _notValidatedAppointment.getNbMaxPotentialBookedSeats( ) );
        _models.put( MARK_IS_OVERBOOKING, isOverbooking );
        FormMessage formMessages = FormMessageService.findFormMessageByIdForm( nIdForm );
        _models.put( MARK_FORM_MESSAGES, formMessages );
        _models.put( MARK_LOCALE, locale );
        _models.put( MARK_LIST_ERRORS, AppointmentDTO.getAllErrors( locale ) );
        HtmlTemplate templateForm = AppTemplateService.getTemplate( TEMPLATE_HTML_CODE_FORM_ADMIN, getLocale( ), _models.asMap( ) );
        _models.put( MARK_FORM_HTML, HtmlMarkup.of( templateForm.getHtml( ) ) );
        _models.put( MARK_LOCALE, getLocale( ) );


        return getPage( PROPERTY_PAGE_TITLE_CREATE_APPOINTMENT, TEMPLATE_CREATE_APPOINTMENT, _models );
    }

    /**
     * Do validate data entered by a user to fill a form
     *
     * @param request
     *            The request
     * @return The next URL to redirect to
     * @throws AccessDeniedException
     *             If the user is not authorized to access this feature
     */
    @Action( value = ACTION_DO_VALIDATE_FORM, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String doValidateForm( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        int nIdForm = Integer.parseInt( strIdForm );
        if ( _notValidatedAppointment == null || _appointmentForm == null )
        {
            // The appointment of this session was dropped (calendar or list opened in another tab): start again from the calendar
            addError( ERROR_MESSAGE_FORM_NO_MORE_VALID, getLocale( ) );
            _notValidatedAppointment = null;
            return redirect( request, VIEW_CALENDAR_MANAGE_APPOINTMENTS, PARAMETER_ID_FORM, nIdForm );
        }
        String strEmail = request.getParameter( PARAMETER_EMAIL );
        String strEmailConfirm = request.getParameter( PARAMETER_EMAIL_CONFIRMATION );
        Locale locale = getLocale( );
        AppointmentUtilities.checkDateOfTheAppointmentIsNotBeforeNow( _notValidatedAppointment, locale, listFormErrors );
        AppointmentUtilities.checkEmail( strEmail, strEmailConfirm, _appointmentForm, locale, listFormErrors );

        if ( _appointmentForm.getBoOverbooking( ) && RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm,
                AppointmentResourceIdService.PERMISSION_OVERBOOKING_FORM, (User) getUser( ) ) )
        {

            _notValidatedAppointment.setOverbookingAllowed( true );
        }

        if ( _nNbPlacesToTake != 0 && parseNbPlacesToTake( Integer.toString( _nNbPlacesToTake ), _appointmentForm.getNbConsecutiveSlots( ) ) < 1 )
        {
            // A value out of 1..max consecutive slots of the form never reaches the booking
            _nNbPlacesToTake = 0;
            _notValidatedAppointment = null;
            addError( ERROR_MESSAGE_NB_PLACES_TO_TAKE, getLocale( ) );
            return redirect( request, VIEW_CALENDAR_MANAGE_APPOINTMENTS, PARAMETER_ID_FORM, nIdForm );
        }
        int nbBookedSeats = _nNbPlacesToTake;
        if ( _nNbPlacesToTake == 0 )
        {

            nbBookedSeats = AppointmentUtilities.checkAndReturnNbBookedSeats( request.getParameter( PARAMETER_NUMBER_OF_BOOKED_SEATS ), _appointmentForm,
                    _notValidatedAppointment, locale, listFormErrors );

        }

        if ( _appointmentForm.getEnableMandatoryEmail( )
                && !AppointmentUtilities.checkNbDaysBetweenTwoAppointmentsTaken( _notValidatedAppointment, strEmail, _appointmentForm ) )
        {
            addWarning( ERROR_MESSAGE_NB_MIN_DAYS_BETWEEN_TWO_APPOINTMENTS, locale );
        }
        if ( _appointmentForm.getEnableMandatoryEmail( )
                && !AppointmentUtilities.checkNbMaxAppointmentsOnAGivenPeriod( _notValidatedAppointment, strEmail, _appointmentForm ) )
        {
            addWarning( ERROR_MESSAGE_NB_MAX_APPOINTMENTS_ON_A_PERIOD, locale );
        }
        List<AppointmentDTO> listAppointments = new ArrayList<>( );
        if ( _appointmentForm.getEnableMandatoryEmail( )
                && !AppointmentUtilities.checkNbMaxAppointmentsDefinedOnCategory( _notValidatedAppointment, strEmail, _appointmentForm, listAppointments ) )
        {
            StringJoiner builder = new StringJoiner( StringUtils.SPACE );
            String lf = System.getProperty( "line.separator" );
            for ( AppointmentDTO appt : listAppointments )
            {
                builder.add( appt.getLastName( ) );
                builder.add( appt.getFirstName( ) );
                builder.add( appt.getDateOfTheAppointment( ) );
                builder.add( appt.getStartingTime( ).toString( ) );
                builder.add( lf );
            }
            Object [ ] tabAppointment = {
                    builder.toString( )
            };

            String strErrorMessageDateWithAppointments = I18nService.getLocalizedString( ERROR_MESSAGE_NB_MAX_APPOINTMENTS_ON_A_CATEGORY, tabAppointment,
                    locale );
            addWarning( strErrorMessageDateWithAppointments );
        }
        AppointmentUtilities.fillAppointmentDTO( _notValidatedAppointment, nbBookedSeats, strEmail, strEmailConfirm, request.getParameter( PARAMETER_FIRST_NAME ),
                request.getParameter( PARAMETER_LAST_NAME ) );
        AppointmentUtilities.validateFormAndEntries( _notValidatedAppointment, request, listFormErrors, true );
        AppointmentUtilities.fillInListResponseWithMapResponse( _notValidatedAppointment );
        AppointmentUtilities.setAppointmentPhoneNumberValuesFromResponse( _notValidatedAppointment );

        if ( CollectionUtils.isNotEmpty( listFormErrors ) )
        {
            LinkedHashMap<String, String> additionalParameters = new LinkedHashMap<>( );
            additionalParameters.put( PARAMETER_ID_FORM, strIdForm );
            additionalParameters.put( PARAMETER_STARTING_DATE_TIME, _notValidatedAppointment.getStartingDateTime( ).toString( ) );
            additionalParameters.put( PARAMETER_ENDING_DATE_TIME, _notValidatedAppointment.getEndingDateTime( ).toString( ) );
            return redirect( request, VIEW_CREATE_APPOINTMENT, additionalParameters );
        }
        _validatedAppointment = _notValidatedAppointment;
        _notValidatedAppointment = null;
        return redirect( request, VIEW_DISPLAY_RECAP_APPOINTMENT, PARAMETER_ID_FORM, nIdForm );
    }

    /**
     * Return to the display recap view with the new date selected on the calendar
     *
     * @param request
     *            the request
     * @return to the display recap view
     * @throws FileServiceException
     *             If there is an error with the file service
     */
    @View( value = VIEW_CHANGE_DATE_APPOINTMENT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String getViewChangeDateAppointment( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        if ( _validatedAppointment == null || !StringUtils.isNumeric( strIdForm ) )
        {
            return redirect( request, AppointmentFormJspBean.getURLManageAppointmentForms( request ) );
        }
        int nIdForm = Integer.parseInt( strIdForm );
        // The appointment of the session is moved inside its own form only, by an agent allowed on that form
        if ( _validatedAppointment.getIdForm( ) != nIdForm || !isAuthorizedForm( nIdForm, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT ) )
        {
            throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        }
        LocalDateTime startingDateTime = LocalDateTime.parse( request.getParameter( PARAMETER_STARTING_DATE_TIME ) );
        LocalDateTime endingDateTime = LocalDateTime.parse( request.getParameter( PARAMETER_ENDING_DATE_TIME ) );
        LocalDateTime now = LocalDateTime.now( );
        // Get all the week definitions
        List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findListWeekDefinition( nIdForm );
        Map<WeekDefinition, ReservationRule> mapReservationRule = ReservationRuleService.findAllReservationRule( nIdForm, listWeekDefinition );

        List<Slot> listSlot = SlotService.buildListSlot( nIdForm, mapReservationRule, startingDateTime.toLocalDate( ), endingDateTime.toLocalDate( ) );

        FormRule formRule = FormRuleService.findFormRuleWithFormId( nIdForm );
        if ( formRule.getBoOverbooking( ) && RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm,
                AppointmentResourceIdService.PERMISSION_OVERBOOKING_FORM, (User) getUser( ) ) )
        {

            listSlot = listSlot.stream( ).filter( s -> ( ( startingDateTime.compareTo( s.getStartingDateTime( ) ) <= 0 )
                    && ( endingDateTime.compareTo( s.getEndingDateTime( ) ) >= 0 ) && ( s.getIsOpen( ) ) && s.getStartingDateTime( ).isAfter( now ) ) )
                    .collect( Collectors.toList( ) );

        }
        else
        {

            listSlot = listSlot.stream( )
                    .filter( s -> ( ( startingDateTime.compareTo( s.getStartingDateTime( ) ) <= 0 )
                            && ( endingDateTime.compareTo( s.getEndingDateTime( ) ) >= 0 ) && ( s.getNbRemainingPlaces( ) > 0 ) && ( s.getIsOpen( ) )
                            && s.getStartingDateTime( ).isAfter( now ) ) )
                    .collect( Collectors.toList( ) );
        }
        boolean bool = true;

        // If nIdSlot == 0, the slot has not been created yet
        List<Slot> listPreviousSlot = _validatedAppointment.getSlot( );
        int nPreviousNbMaxPotentialBookedSeats = _validatedAppointment.getNbMaxPotentialBookedSeats( );
        _validatedAppointment.setSlot( null );
        _validatedAppointment.setNbMaxPotentialBookedSeats( 0 );
        int nIdAppointmentMoved = _validatedAppointment.getIdAppointment( );
        Map<Integer, Integer> mapEditionHolds = _mapChangeDateHolds.computeIfAbsent( nIdAppointmentMoved, k -> new ConcurrentHashMap<>( ) );
        Map<Integer, Integer> mapNewHolds = new ConcurrentHashMap<>( );
        for ( Slot slot : listSlot )
        {
            // A hold of the session on the slot not created by this change of date belongs to another tab of the session: it is never
            // given back when another slot is chosen
            boolean bHeldByAnotherTab = false;
            if ( slot.getIdSlot( ) == 0 )
            {
                slot = SlotSafeService.createSlot( slot );
            }
            else
            {
                int nIdHold = AppointmentUtilities.getIdSlotHoldOfSession( request, slot.getIdSlot( ) );
                bHeldByAnotherTab = nIdHold != 0 && !Integer.valueOf( nIdHold ).equals( mapEditionHolds.get( slot.getIdSlot( ) ) );
                // The places this session already holds on the slot are not taken by another one
                AppointmentUtilities.releaseSlotHeldInSession( request, slot.getIdSlot( ) );
                slot = SlotService.findSlotById( slot.getIdSlot( ) );
            }

            if ( bool )
            {
                _validatedAppointment.setDateOfTheAppointment( slot.getDate( ).format( Utilities.getFormatter( ) ) );
                ReservationRule reservationRule = ReservationRuleService.findReservationRuleByIdFormAndClosestToDateOfApply( nIdForm, slot.getDate( ) );
                _appointmentForm = FormService.buildAppointmentForm( nIdForm, reservationRule );
                bool = false;
            }
            // Need to check competitive access
            // May be the slot is already taken at the same time
            if ( slot.getNbPotentialRemainingPlaces( ) <= 0
                    && ( !_appointmentForm.getBoOverbooking( ) || !RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm,
                            AppointmentResourceIdService.PERMISSION_OVERBOOKING_FORM, (User) getUser( ) ) ) )
            {
                _validatedAppointment.setSlot( listPreviousSlot );
                _validatedAppointment.setNbMaxPotentialBookedSeats( nPreviousNbMaxPotentialBookedSeats );
                mapEditionHolds.putAll( mapNewHolds );
                return redirect( request, AdminMessageService.getMessageUrl( request, ERROR_MESSAGE_SLOT_FULL, AdminMessage.TYPE_STOP ) );
            }

            _validatedAppointment.addSlot( slot );

            if ( AppointmentUtilities.holdSlotInSession( request, slot.getIdSlot( ), _validatedAppointment, _appointmentForm.getMaxPeoplePerAppointment( ) )
                    && !bHeldByAnotherTab )
            {
                mapNewHolds.put( slot.getIdSlot( ), AppointmentUtilities.getIdSlotHoldOfSession( request, slot.getIdSlot( ) ) );
            }
        }

        if ( _validatedAppointment.getNbMaxPotentialBookedSeats( ) == 0 && ( !_appointmentForm.getBoOverbooking( ) || !RBACService
                .isAuthorized( AppointmentFormDTO.RESOURCE_TYPE, strIdForm, AppointmentResourceIdService.PERMISSION_OVERBOOKING_FORM, (User) getUser( ) ) ) )
        {
            _validatedAppointment.setSlot( listPreviousSlot );
            _validatedAppointment.setNbMaxPotentialBookedSeats( nPreviousNbMaxPotentialBookedSeats );
            mapEditionHolds.putAll( mapNewHolds );
            return redirect( request, AdminMessageService.getMessageUrl( request, ERROR_MESSAGE_SLOT_FULL, AdminMessage.TYPE_STOP ) );
        }

        // The slots chosen before by this change of date and not chosen again are given back at once, not at the end of their hold
        // a copy: another request of the session may change the map meanwhile
        for ( Map.Entry<Integer, Integer> previousHold : new HashMap<>( mapEditionHolds ).entrySet( ) )
        {
            if ( !mapNewHolds.containsKey( previousHold.getKey( ) ) )
            {
                AppointmentUtilities.releaseSlotHoldOfSession( request, previousHold.getValue( ) );
            }
        }
        _mapChangeDateHolds.put( nIdAppointmentMoved, mapNewHolds );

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
        additionalParameters.put( PARAMETER_ID_FORM, Integer.toString( nIdForm ) );
        additionalParameters.put( PARAMETER_COME_FROM_CALENDAR, Boolean.TRUE.toString( ) );
        return redirect( request, VIEW_DISPLAY_RECAP_APPOINTMENT, additionalParameters );
    }

    /**
     * Check that the user is allowed to see the appointment of the session: to view it when it exists, to create one on its form when it is new
     *
     * @throws AccessDeniedException
     *             If the user is not allowed
     */
    private void checkValidatedAppointmentPermission( ) throws AccessDeniedException
    {
        if ( _validatedAppointment.getIdAppointment( ) != 0 )
        {
            getAuthorizedAppointment( _validatedAppointment.getIdAppointment( ), AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        }
        else
            if ( !isAuthorizedForm( _validatedAppointment.getIdForm( ), AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT ) )
            {
                throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT );
            }
    }

    /**
     * Display the recap before validating an appointment
     *
     * @param request
     *            The request
     * @return The HTML content to display or the next URL to redirect to
     * @throws AccessDeniedException
     *             If the user is not allowed to see the appointment being entered
     */
    @View( value = VIEW_DISPLAY_RECAP_APPOINTMENT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String displayRecapAppointment( HttpServletRequest request ) throws AccessDeniedException
    {
        if ( _validatedAppointment == null || _appointmentForm == null || CollectionUtils.isEmpty( _validatedAppointment.getSlot( ) ) )
        {
            return redirect( request,
                    AdminMessageService.getMessageUrl( request, ERROR_MESSAGE_SLOT_EDIT_TASK_EXPIRED_TIME, AdminMessage.TYPE_STOP ) );
        }

        checkValidatedAppointmentPermission( );

        String strComeFromCalendar = request.getParameter( PARAMETER_COME_FROM_CALENDAR );
        if ( StringUtils.isNotEmpty( strComeFromCalendar ) )
        {
            _models.put( PARAMETER_COME_FROM_CALENDAR, strComeFromCalendar );
            _models.put( PARAMETER_DATE_OF_DISPLAY, _validatedAppointment.getSlot( ).get( 0 ).getDate( ) );
        }
        _models.put( MARK_FORM_MESSAGES, FormMessageService.findFormMessageByIdForm( _validatedAppointment.getIdForm( ) ) );
        _models.put( MARK_APPOINTMENT, _validatedAppointment );
        Locale locale = getLocale( );
        _models.put( MARK_ADDON, HtmlMarkup.of( AppointmentAddOnManager.getAppointmentAddOn( _validatedAppointment.getIdAppointment( ), getLocale( ) ) ) );
        _models.put( MARK_LIST_RESPONSE_RECAP_DTO, AppointmentUtilities.buildListResponse( _validatedAppointment, request, locale ) );
        _models.put( MARK_READ_ONLY_ENTRIES, buildReadOnlyEntries( _validatedAppointment.getListResponse( ), locale ) );
        _models.put( MARK_FORM, _appointmentForm );
        _models.put( MARK_LOCALE, getLocale( ) );
        return getPage( PROPERTY_PAGE_TITLE_RECAP_APPOINTMENT, TEMPLATE_APPOINTMENT_FORM_RECAP, _models );
    }

    /**
     * Do save an appointment into the database if it is valid
     *
     * @param request
     *            The request
     * @return The XPage to display
     * @throws AccessDeniedException
     *             If the user is not authorized to access this feature
     */
    @Action( value = ACTION_DO_MAKE_APPOINTMENT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String doMakeAppointment( HttpServletRequest request ) throws AccessDeniedException
    {
        if ( _validatedAppointment == null || _appointmentForm == null || CollectionUtils.isEmpty( _validatedAppointment.getSlot( ) ) )
        {
            return redirect( request,
                    AdminMessageService.getMessageUrl( request, ERROR_MESSAGE_SLOT_EDIT_TASK_EXPIRED_TIME, AdminMessage.TYPE_STOP ) );
        }
        boolean overbookingAllowed = false;
        if ( StringUtils.isNotEmpty( request.getParameter( PARAMETER_BACK ) ) )
        {
            return redirect( request, VIEW_CREATE_APPOINTMENT, PARAMETER_ID_FORM, _validatedAppointment.getIdForm( ) );
        }
        if ( _appointmentForm.getBoOverbooking( ) && RBACService.isAuthorized( AppointmentFormDTO.RESOURCE_TYPE,
                Integer.toString( _appointmentForm.getIdForm( ) ), AppointmentResourceIdService.PERMISSION_OVERBOOKING_FORM, (User) getUser( ) ) )
        {
            overbookingAllowed = true;
        }
        if ( !isAuthorizedForm( _appointmentForm.getIdForm( ), AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT ) || !_appointmentForm.getIsActive( )
                || _validatedAppointment.getIdForm( ) != _appointmentForm.getIdForm( ) )
        {
            throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT );
        }
        if ( _validatedAppointment.getIdAppointment( ) != 0 )
        {
            // An existing appointment stays on its form: the one stored, not the one of the session
            getAuthorizedAppointment( _validatedAppointment.getIdAppointment( ), AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
            Appointment appointmentDb = AppointmentService.findAppointmentById( _validatedAppointment.getIdAppointment( ) );
            Slot slotDb = SlotService.findSlotById( appointmentDb.getListAppointmentSlot( ).get( 0 ).getIdSlot( ) );
            if ( slotDb.getIdForm( ) != _appointmentForm.getIdForm( ) )
            {
                throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_CREATE_APPOINTMENT );
            }
        }
        int nIdAppointment;
        int nIdAppointmentMoved = _validatedAppointment.getIdAppointment( );
        if ( _validatedAppointment.getIdAppointment( ) == 0 )
        {
            // set the admin user who is creating the appointment
            AdminUser adminLuteceUser = AdminAuthenticationService.getInstance( ).getRegisteredUser( request );
            _validatedAppointment.setAdminUserCreate( adminLuteceUser.getAccessCode( ) );
        }
        try
        {
            _validatedAppointment.setOverbookingAllowed( overbookingAllowed );
            nIdAppointment = SlotSafeService.saveAppointment( _validatedAppointment, request );

        }
        catch( SlotFullException e )
        {
            addError( ERROR_MESSAGE_SLOT_FULL, getLocale( ) );
            return redirect( request, VIEW_CALENDAR_MANAGE_APPOINTMENTS, PARAMETER_ID_FORM, _validatedAppointment.getIdForm( ) );
        }
        catch( AppointmentSavedException e )
        {

            nIdAppointment = _validatedAppointment.getIdAppointment( );
            LOGGER.debug( "The appointment {} was already saved: the second submission is ignored", nIdAppointment );
        }
        _nNbPlacesToTake = 0;
        // the holds of the slots booked are given back by the save
        _mapChangeDateHolds.remove( nIdAppointmentMoved );
        logAdminAction( nIdAppointmentMoved == 0 ? AccessLoggerConstants.EVENT_TYPE_CREATE : AccessLoggerConstants.EVENT_TYPE_MODIFY,
                nIdAppointmentMoved == 0 ? "appointment.createAppointment" : "appointment.modifyAppointment", Map.of( "id_appointment", nIdAppointment ) );
        addInfo( INFO_APPOINTMENT_CREATED, getLocale( ) );
        _uploadHandler.removeSessionFiles( request.getSession( ) );
        Map<String, String> additionalParameters = new HashMap<>( );
        additionalParameters.put( PARAMETER_ID_FORM, Integer.toString( _appointmentForm.getIdForm( ) ) );
        additionalParameters.put( PARAMETER_DATE_OF_DISPLAY, _validatedAppointment.getSlot( ).get( 0 ).getDate( ).toString( ) );
        _validatedAppointment = null;
        return redirect( request, VIEW_CALENDAR_MANAGE_APPOINTMENTS, additionalParameters );
    }

    /**
     * Do download a file from an appointment response stored in session and not yet on server fs
     *
     * @param request
     *            The request
     * @return null once the download is sent, or the URL of the forms list when the file is not found
     * @throws AccessDeniedException
     *             If the user is not allowed to see the appointment being entered
     */
    @View( VIEW_DOWNLOAD_FILE_FROM_SESSION )
    public synchronized String getDownloadFileFromSession( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdResponse = request.getParameter( PARAMETER_ID_RESPONSE );
        File respfile = null;
        if ( StringUtils.isEmpty( strIdResponse ) || !StringUtils.isNumeric( strIdResponse ) )
        {
            return redirect( request, AppointmentFormJspBean.getURLManageAppointmentForms( request ) );
        }

        int nIdResponse = Integer.parseInt( strIdResponse );
        // The rank of the file among the files of the question (one response per file)
        int nFileIndex = NumberUtils.toInt( request.getParameter( PARAMETER_FILE_INDEX ), 0 );
        if ( _validatedAppointment != null )
        {
            checkValidatedAppointmentPermission( );
        }
        List<Response> lResponse = ( _validatedAppointment != null ) ? _validatedAppointment.getListResponse( ) : List.of( );

        int nFile = 0;
        for ( Response response : lResponse )
        {
            if ( response.getEntry( ).getIdEntry( ) == nIdResponse && response.getFile( ) != null )
            {
                if ( nFile == nFileIndex )
                {
                    respfile = response.getFile( );
                    break;
                }
                nFile++;
            }
        }

        if ( respfile == null || respfile.getPhysicalFile( ) == null )
        {
            return redirect( request, AppointmentFormJspBean.getURLManageAppointmentForms( request ) );
        }

        download( respfile.getPhysicalFile( ).getValue( ), respfile.getTitle( ), respfile.getMimeType( ) );

        return null;
    }

    /**
     * Do download a file from an appointment response
     *
     * @param request
     *            The request
     * @return null once the download is sent, or the URL of the forms list when the file is not found
     */
    @View( VIEW_DOWNLOAD_FILE )
    public synchronized String getDownloadFile( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdResponse = request.getParameter( PARAMETER_ID_RESPONSE );

        if ( StringUtils.isEmpty( strIdResponse ) || !StringUtils.isNumeric( strIdResponse ) )
        {
            return redirect( request, AppointmentFormJspBean.getURLManageAppointmentForms( request ) );
        }

        int nIdResponse = Integer.parseInt( strIdResponse );
        // The file of an appointment answer: the agent must be allowed to see the appointments of its form
        int nIdAppointment = AppointmentResponseHome.findIdAppointmentByIdResponse( nIdResponse );
        if ( nIdAppointment == 0 )
        {
            throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        }
        getAuthorizedAppointment( nIdAppointment, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
        Response response = ResponseHome.findByPrimaryKey( nIdResponse );
        File file = ( response != null && response.getFile( ) != null ) ? _fileService.load( response.getFile( ).getFileKey( ), null ) : null;

        if ( file == null || file.getPhysicalFile( ) == null )
        {
            return redirect( request, AppointmentFormJspBean.getURLManageAppointmentForms( request ) );
        }

        download( file.getPhysicalFile( ).getValue( ), file.getTitle( ), file.getMimeType( ) );

        return null;
    }

    /**
     * Give back the holds created by the change of date of an appointment and forget them, the holds of the other appointments are kept
     *
     * @param request
     *            the request
     * @param nIdAppointment
     *            the id of the appointment
     */
    private void releaseChangeDateHolds( HttpServletRequest request, int nIdAppointment )
    {
        Map<Integer, Integer> mapEditionHolds = _mapChangeDateHolds.remove( nIdAppointment );
        if ( mapEditionHolds != null )
        {
            new ArrayList<>( mapEditionHolds.values( ) ).forEach( nIdHold -> AppointmentUtilities.releaseSlotHoldOfSession( request, nIdHold ) );
        }
    }

    private void cleanSession( HttpSession session )
    {
        _filter = null;
        _notValidatedAppointment = null;
        _validatedAppointment = null;
        _uploadHandler.removeSessionFiles( session );
    }

    /**
     * Clear uploaded files if needed.
     *
     * @param session
     *            The session of the current user
     */
    private void clearUploadFilesIfNeeded( HttpSession session )
    {
        // If we do not reload an appointment, we clear uploaded files.
        if ( _notValidatedAppointment == null && _validatedAppointment == null )
        {
            _uploadHandler.removeSessionFiles( session );
        }
    }

    /**
     * Get the URL to display the form of a workflow action. If the action has no form, then the user is redirected to the page to execute the workflow action
     *
     * @param request
     *            The request
     * @param strIdAppointment
     *            The id of the appointment
     * @param strIdAction
     *            The id of the workflow action
     * @return The URL
     */
    public static String getUrlExecuteWorkflowAction( HttpServletRequest request, String strIdAppointment, String strIdAction )
    {
        UrlItem url = new UrlItem( AppPathService.getAdminProdUrl( request ) + JSP_MANAGE_APPOINTMENTS );
        url.addParameter( MVCUtils.PARAMETER_VIEW, VIEW_WORKFLOW_ACTION_FORM );
        url.addParameter( PARAMETER_ID_APPOINTMENT, strIdAppointment );
        url.addParameter( PARAMETER_ID_ACTION, strIdAction );

        return url.getUrl( );
    }

    /**
     * Get the workflow action form before processing the action. An action without form is not processed here: the request
     * asks for a confirmation whose form posts the processing action.
     *
     * @param request
     *            The request
     * @return The HTML content to display, or the next URL to redirect the user to
     */
    @View( value = VIEW_WORKFLOW_ACTION_FORM, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String getWorkflowActionForm( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdAction = request.getParameter( PARAMETER_ID_ACTION );
        String strIdAppointment = request.getParameter( PARAMETER_ID_APPOINTMENT );
        if ( StringUtils.isNotEmpty( strIdAction ) && StringUtils.isNumeric( strIdAction ) && StringUtils.isNotEmpty( strIdAppointment )
                && StringUtils.isNumeric( strIdAppointment ) )
        {
            int nIdAction = Integer.parseInt( strIdAction );
            int nIdAppointment = Integer.parseInt( strIdAppointment );
            // The action is run on an appointment of a form the agent is allowed on (RBAC and workgroup)
            getAuthorizedAppointment( nIdAppointment, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
            if ( _workflowService.isDisplayTasksForm( nIdAction, getLocale( ) ) && _taskService.isResolvable( ) )
            {
                List<ITask> listActionTasks = _taskService.get( ).getListTaskByIdAction( nIdAction, getLocale( ) );
                if ( listActionTasks.stream( ).anyMatch( task -> task.getTaskType( ).getKey( ).equals( "taskReportAppointment" ) )
                /*
                 * && _workflowService.canProcessAction( nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE, nIdAction, nExternalParentId,
                 * request, false, null )
                 */ )
                {
                    AppointmentDTO appointment = AppointmentService.buildAppointmentDTOFromIdAppointment( nIdAppointment );
                    Map<String, String> additionalParameters = new HashMap<>( );
                    additionalParameters.put( PARAMETER_ID_APPOINTMENT, strIdAppointment );
                    additionalParameters.put( PARAMETER_NB_PLACE_TO_TAKE, String.valueOf( appointment.getNbBookedSeats( ) ) );
                    additionalParameters.put( PARAMETER_ID_FORM, String.valueOf( appointment.getIdForm( ) ) );

                    return redirect( request, VIEW_CALENDAR_MANAGE_APPOINTMENTS, additionalParameters );
                }
                String strHtmlTasksForm = _workflowService.getDisplayTasksForm( nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE, nIdAction,
                        request, getLocale( ), null );
                Map<String, Object> model = new HashMap<>( );
                model.put( MARK_TASKS_FORM, HtmlMarkup.of( strHtmlTasksForm ) );
                model.put( PARAMETER_ID_ACTION, nIdAction );
                model.put( PARAMETER_ID_APPOINTMENT, nIdAppointment );
                return getPage( PROPERTY_PAGE_TITLE_TASKS_FORM_WORKFLOW, TEMPLATE_TASKS_FORM_WORKFLOW, model );
            }
            UrlItem url = new UrlItem( getActionUrl( ACTION_DO_PROCESS_WORKFLOW_ACTION ) );
            url.addParameter( PARAMETER_ID_ACTION, nIdAction );
            url.addParameter( PARAMETER_ID_APPOINTMENT, nIdAppointment );
            return redirect( request, AdminMessageService.getMessageUrl( request, MESSAGE_CONFIRM_WORKFLOW_ACTION, url.getUrl( ), AdminMessage.TYPE_CONFIRMATION ) );
        }
        return redirect( request, AppointmentFormJspBean.getURLManageAppointmentForms( request ) );
    }

    /**
     * Do process a workflow action over an appointment
     *
     * @param request
     *            The request
     * @return The next URL to redirect to
     */
    @Action( value = ACTION_DO_PROCESS_WORKFLOW_ACTION, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String doProcessWorkflowAction( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdAction = request.getParameter( PARAMETER_ID_ACTION );
        String strIdAppointment = request.getParameter( PARAMETER_ID_APPOINTMENT );
        if ( StringUtils.isNotEmpty( strIdAction ) && StringUtils.isNumeric( strIdAction ) && StringUtils.isNotEmpty( strIdAppointment )
                && StringUtils.isNumeric( strIdAppointment ) )
        {
            int nIdAction = Integer.parseInt( strIdAction );
            int nIdAppointment = Integer.parseInt( strIdAppointment );
            // The action is run on an appointment of a form the agent is allowed on (RBAC and workgroup)
            getAuthorizedAppointment( nIdAppointment, AppointmentResourceIdService.PERMISSION_VIEW_APPOINTMENT );
            Appointment appointment = AppointmentService.findAppointmentById( nIdAppointment );

            List<AppointmentSlot> listApptSlot = appointment.getListAppointmentSlot( );
            Slot slot = SlotService.findSlotById( listApptSlot.get( 0 ).getIdSlot( ) );

            if ( request.getParameter( PARAMETER_BACK ) == null )
            {
                try
                {
                    if ( _workflowService.isDisplayTasksForm( nIdAction, getLocale( ) ) )
                    {
                        String strError = _workflowService.doSaveTasksForm( nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE, nIdAction,
                                slot.getIdForm( ), request, getLocale( ), null );
                        if ( strError != null )
                        {
                            return redirect( request, strError );
                        }
                        AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( AppointmentWorkflowActionEvent.class ), new AppointmentWorkflowActionEvent( nIdAppointment, nIdAction ) );
                        logAdminAction( AccessLoggerConstants.EVENT_TYPE_ACTION, "appointment.processWorkflowAction", Map.of( "id_appointment", nIdAppointment, "id_action", nIdAction ) );
                    }
                    else if ( _taskService.isResolvable( ) )
                    {
                        ITaskService taskService = _taskService.get( );
                        List<ITask> listActionTasks = taskService.getListTaskByIdAction( nIdAction, getLocale( ) );
                        for ( ITask task : listActionTasks )
                        {
                            if ( task.getTaskType( ).getKey( ).equals( "taskChangeAppointmentStatus" ) && ( appointment.getIsCancelled( ) ) )
                            {
                                for ( AppointmentSlot apptSlt : listApptSlot )
                                {

                                    Slot slt = SlotService.findSlotById( apptSlt.getIdSlot( ) );

                                    if ( apptSlt.getNbPlaces( ) > slt.getNbRemainingPlaces( ) )
                                    {

                                        return redirect( request,
                                                AdminMessageService.getMessageUrl( request, MESSAGE_UNVAILABLE_SLOT, AdminMessage.TYPE_STOP ) );

                                    }
                                }
                            }
                        }

                        _workflowService.doProcessAction( nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE, nIdAction, slot.getIdForm( ),
                                request, getLocale( ), false, null );
                        AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( AppointmentWorkflowActionEvent.class ), new AppointmentWorkflowActionEvent( nIdAppointment, nIdAction ) );
                        logAdminAction( AccessLoggerConstants.EVENT_TYPE_ACTION, "appointment.processWorkflowAction", Map.of( "id_appointment", nIdAppointment, "id_action", nIdAction ) );
                    }
                }
                catch( Exception e )
                {
                    // Another action is in progress on this appointment (other agent or instance) or its state has changed
                    if ( e.getCause( ) instanceof ResourceWorkflowLockedException )
                    {
                        addError( MESSAGE_ACTION_LOCKED, getLocale( ) );
                    }
                    else
                    {
                        LOGGER.error( "The workflow action {} failed on the appointment {}", nIdAction, nIdAppointment, e );
                    }
                }
                Map<String, String> mapParams = new HashMap<>( );
                mapParams.put( PARAMETER_ID_FORM, Integer.toString( slot.getIdForm( ) ) );
                return redirect( request, VIEW_MANAGE_APPOINTMENTS, mapParams );
            }
            return redirect( request, VIEW_MANAGE_APPOINTMENTS, PARAMETER_ID_FORM, slot.getIdForm( ) );
        }
        return redirect( request, AppointmentFormJspBean.getURLManageAppointmentForms( request ) );
    }

    /**
     * Do change the status of an appointment
     *
     * @param request
     *            The request
     * @return The next URL to redirect to
     * @throws AccessDeniedException
     *             If the user is not authorized to access this feature
     */
    @Action( value = ACTION_DO_CHANGE_APPOINTMENT_STATUS, securityTokenAction = SECURITY_TOKEN_ACTION )
    public synchronized String doChangeAppointmentStatus( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdAppointment = request.getParameter( PARAMETER_ID_APPOINTMENT );
        String strStatusCancelled = request.getParameter( PARAMETER_STATUS_CANCELLED );
        if ( StringUtils.isNotEmpty( strIdAppointment ) && StringUtils.isNumeric( strIdAppointment ) && StringUtils.isNotEmpty( strStatusCancelled ) )
        {
            int nIdAppointment = Integer.parseInt( strIdAppointment );
            boolean bStatusCancelled = Boolean.parseBoolean( strStatusCancelled );
            Appointment appointment = AppointmentService.findAppointmentById( nIdAppointment );
            int idSlot = appointment.getListAppointmentSlot( ).get( 0 ).getIdSlot( );
            Slot slot = SlotService.findSlotById( idSlot );
            if ( !isAuthorizedForm( slot.getIdForm( ), AppointmentResourceIdService.PERMISSION_CHANGE_APPOINTMENT_STATUS ) )
            {
                throw new AccessDeniedException( AppointmentResourceIdService.PERMISSION_CHANGE_APPOINTMENT_STATUS );
            }
            if ( appointment.getIsCancelled( ) && !bStatusCancelled )
            {

                for ( AppointmentSlot apptSlot : appointment.getListAppointmentSlot( ) )
                {

                    slot = SlotService.findSlotById( apptSlot.getIdSlot( ) );

                    if ( ( apptSlot.getNbPlaces( ) > slot.getNbRemainingPlaces( ) ) )
                    {
                        return redirect( request, AdminMessageService.getMessageUrl( request, MESSAGE_UNVAILABLE_SLOT, AdminMessage.TYPE_STOP ) );
                    }

                }
            }
            if ( appointment.getIsCancelled( ) != bStatusCancelled )
            {
                appointment.setIsCancelled( bStatusCancelled );
                AppointmentService.updateAppointment( appointment );
                if ( bStatusCancelled )
                {
                    releaseChangeDateHolds( request, nIdAppointment );
                }
                logAdminAction( AccessLoggerConstants.EVENT_TYPE_MODIFY, "appointment.modifyAppointmentStatus", Map.of( "id_appointment", appointment.getIdAppointment( ), "cancelled", bStatusCancelled ) );
            }
            return redirect( request, VIEW_MANAGE_APPOINTMENTS, PARAMETER_ID_FORM, slot.getIdForm( ) );
        }
        return redirect( request, AppointmentFormJspBean.getURLManageAppointmentForms( request ) );
    }

    /**
     * List of all the available status of an appointment
     *
     * @return the list of the status
     */
    private ReferenceList getListStatus( )
    {
        ReferenceList refListStatus = new ReferenceList( );
        refListStatus.addItem( -1, StringUtils.EMPTY );
        refListStatus.addItem( 0, I18nService.getLocalizedString( RESERVED, getLocale( ) ) );
        refListStatus.addItem( 1, I18nService.getLocalizedString( UNRESERVED, getLocale( ) ) );
        return refListStatus;
    }

    /**
     * Delegate for batch loading: loads full DTOs only for the current page IDs,
     * and enriches with workflow state and actions.
     *
     * @param listIds the appointment IDs of the current page
     * @param filter the filter of the list
     * @return the enriched DTOs
     */
    private List<AppointmentDTO> loadAppointmentDTOs( List<Integer> listIds, AppointmentFilterDTO filter )
    {
        if ( listIds == null || listIds.isEmpty( ) )
        {
            return Collections.emptyList( );
        }

        AppointmentFilterDTO pageFilter = new AppointmentFilterDTO( );
        pageFilter.setIdForm( filter.getIdForm( ) );
        pageFilter.setListIdAppointment( listIds );
        pageFilter.setOrderBy( filter.getOrderBy( ) );
        pageFilter.setOrderAsc( filter.isOrderAsc( ) );

        List<AppointmentDTO> listDTOs = AppointmentService.findListAppointmentsDTOByFilter( pageFilter );

        // Enrich with workflow states and actions
        AppointmentFormDTO form = FormService.buildAppointmentFormLight( filter.getIdForm( ) );
        if ( ( form.getIdWorkflow( ) > 0 ) && _workflowService.isAvailable( ) )
        {
            int nIdWorkflow = form.getIdWorkflow( );
            for ( AppointmentDTO appointment : listDTOs )
            {
                if ( _stateService.isResolvable( ) )
                {
                    State state = _stateService.get( ).findByResource( appointment.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE, nIdWorkflow );
                    if ( state != null )
                    {
                        appointment.setState( state );
                    }
                }
                appointment.setListWorkflowActions( _workflowService.getActions( appointment.getIdAppointment( ),
                        Appointment.APPOINTMENT_RESOURCE_TYPE, nIdWorkflow, (User) getUser( ) ) );
            }
        }
        return listDTOs;
    }


    /**
     * Renders the back office read-only template of each question whose entry type provides one.
     *
     * @param listResponse
     *            the responses of the appointment
     * @param locale
     *            the locale
     * @return the rendered HTML by question id, marked as markup, only for the questions whose entry type has a read-only template
     */
    private Map<String, TemplateHTMLOutputModel> buildReadOnlyEntries( List<Response> listResponse, Locale locale )
    {
        Map<String, TemplateHTMLOutputModel> mapHtml = new HashMap<>( );
        if ( CollectionUtils.isEmpty( listResponse ) )
        {
            return mapHtml;
        }
        Map<Integer, List<Response>> mapResponses = new LinkedHashMap<>( );
        for ( Response response : listResponse )
        {
            if ( response.getEntry( ) != null )
            {
                mapResponses.computeIfAbsent( response.getEntry( ).getIdEntry( ), k -> new ArrayList<>( ) ).add( response );
            }
        }
        for ( Map.Entry<Integer, List<Response>> entryResponses : mapResponses.entrySet( ) )
        {
            Entry entry = EntryHome.findByPrimaryKey( entryResponses.getKey( ) );
            String strTemplate = ( entry != null ) ? EntryTypeServiceManager.getEntryTypeService( entry ).getTemplateEntryReadOnly( false ) : null;
            if ( StringUtils.isNotEmpty( strTemplate ) )
            {
                Map<String, Object> model = new HashMap<>( );
                model.put( MARK_READ_ONLY_ENTRY, entry );
                model.put( MARK_READ_ONLY_LIST_RESPONSES, entryResponses.getValue( ) );
                model.put( MARK_REGEX_URL, REGEX_URL );
                mapHtml.put( String.valueOf( entry.getIdEntry( ) ), HtmlMarkup.of( AppTemplateService.getTemplate( strTemplate, locale, model ).getHtml( ) ) );
            }
        }
        return mapHtml;
    }
}
