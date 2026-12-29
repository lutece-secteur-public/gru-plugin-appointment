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
import org.apache.commons.lang3.math.NumberUtils;
import fr.paris.lutece.plugins.appointment.business.planning.WorkingDayHome;
import fr.paris.lutece.plugins.appointment.business.planning.TimeSlotHome;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletRequest;

import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import fr.paris.lutece.api.user.User;
import fr.paris.lutece.plugins.appointment.business.planning.TimeSlot;
import fr.paris.lutece.plugins.appointment.business.planning.WeekDefinition;
import fr.paris.lutece.plugins.appointment.business.planning.WorkingDay;
import fr.paris.lutece.plugins.appointment.business.rule.ReservationRule;
import fr.paris.lutece.plugins.appointment.business.rule.ReservationRuleHome;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHome;
import fr.paris.lutece.plugins.appointment.service.AppointmentResourceIdService;
import fr.paris.lutece.plugins.appointment.service.AppointmentUtilities;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.service.ReservationRuleService;
import fr.paris.lutece.plugins.appointment.service.SlotSafeService;
import fr.paris.lutece.plugins.appointment.service.SlotService;
import fr.paris.lutece.plugins.appointment.service.TimeSlotService;
import fr.paris.lutece.plugins.appointment.service.WeekDefinitionService;
import fr.paris.lutece.plugins.appointment.service.WorkingDayService;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentEvents;
import fr.paris.lutece.plugins.appointment.service.event.WeekDefinitionEvent;
import fr.paris.lutece.portal.service.i18n.I18nService;
import fr.paris.lutece.portal.service.event.EventAction;
import fr.paris.lutece.portal.service.event.Type.TypeQualifier;
import jakarta.enterprise.inject.spi.CDI;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFormDTO;
import fr.paris.lutece.portal.service.admin.AccessDeniedException;
import fr.paris.lutece.portal.service.message.AdminMessage;
import fr.paris.lutece.portal.service.message.AdminMessageService;
import fr.paris.lutece.portal.service.rbac.RBACService;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import fr.paris.lutece.portal.util.mvc.admin.annotations.Controller;
import fr.paris.lutece.portal.util.mvc.commons.annotations.Action;
import fr.paris.lutece.portal.util.mvc.commons.annotations.View;
import fr.paris.lutece.portal.web.cdi.mvc.Models;
import fr.paris.lutece.util.url.UrlItem;

import jakarta.enterprise.context.SessionScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * JspBean to manage calendar slots
 *
 * @author Laurent Payen
 *
 */
@SessionScoped
@Named
@Controller( controllerJsp = TypicalWeekJspBean.JSP_MANAGE_APPOINTMENT_SLOTS, controllerPath = "jsp/admin/plugins/appointment/", right = AppointmentFormJspBean.RIGHT_MANAGEAPPOINTMENTFORM, securityTokenEnabled = true )
public class TypicalWeekJspBean extends AbstractAppointmentFormAndSlotJspBean
{
    private static final Logger LOGGER = LogManager.getLogger( );
    /**
     * JSP of this JSP Bean
     */
    public static final String JSP_MANAGE_APPOINTMENT_SLOTS = "ManageAppointmentSlots.jsp";

    /**
     * Serial version UID
     */
    private static final long serialVersionUID = 2376721852596997810L;

    // Messages
    private static final String MESSAGE_TYPICAL_WEEK_PAGE_TITLE = "appointment.typicalWeek.pageTitle";
    private static final String MESSAGE_MODIFY_TIME_SLOT_PAGE_TITLE = "appointment.modifyCalendarSlots.pageTitle";
    private static final String MESSAGE_WARNING_CHANGES_APPLY_TO_ALL = "appointment.modifyCalendarSlots.warningModifiyingEndingTime";
    private static final String MESSAGE_ERROR_TIME_END_BEFORE_TIME_START = "appointment.modifyCalendarSlots.errorTimeEndBeforeTimeStart";
    private static final String MESSAGE_SLOT_CAN_NOT_END_AFTER_DAY_OR_FORM = "appointment.message.error.slotCanNotEndAfterDayOrForm";
    private static final String MESSAGE_ERROR_APPOINTMENT_ON_SLOT = "appointment.message.error.appointmentOnSlot";
    private static final String MESSAGE_INFO_SLOT_UPDATED = "appointment.modifyCalendarSlots.messageSlotUpdated";
    private static final String MESSAGE_INFO_VALIDATED_APPOINTMENTS_IMPACTED = "appointment.modifyCalendarSlots.messageValidatedAppointmentsImpacted";

    private static final String MESSAGE_ERROR_MODIFY_FORM_HAS_APPOINTMENTS_AFTER_DATE_OF_MODIFICATION = "appointment.message.error.refreshDays.modifyFormHasAppointments";
    private static final String MESSAGE_ERROR_SLOT_OUT_OF_GRID = "appointment.message.error.typicalWeek.slotOutOfGrid";
    private static final String VALIDATION_ATTRIBUTES_PREFIX = "appointment.model.entity.appointmentform.attribute.";
    private static final String MESSAGE_CONFIRM_REMOVE_WEEK_DEFINITION = "appointment.message.confirmRemoveWeekDefinition";
    private static final String MESSAGE_ERROR_RULE_ASSIGNED = "appointment.message.error.rule.assigned";
    private static final String MESSAGE_ERROR_MODIFICATION_WEEK_ASSIGNED_IN_PAST = "appointment.message.error.week.assigned.past";
    private static final String MESSAGE_ERROR_WEEK_NOT_COPIED = "appointment.message.error.week.notCopied";
    private static final String MESSAGE_ERROR_PARSING_JSON = "appointment.message.error.parsing.json";

    // Parameters
    private static final String PARAMETER_ID_FORM = "id_form";
    private static final String PARAMETER_ID_TIME_SLOT = "id_time_slot";
    private static final String PARAMETER_DAY_OF_WEEK = "dow";
    private static final String PARAMETER_EVENTS = "events";
    private static final String PARAMETER_MIN_DURATION = "min_duration";
    private static final String PARAMETER_MIN_TIME = "min_time";
    private static final String PARAMETER_MAX_TIME = "max_time";
    private static final String PARAMETER_IS_OPEN = "is_open";
    private static final String PARAMETER_ENDING_TIME = "ending_time";
    private static final String PARAMETER_MAX_CAPACITY = "max_capacity";
    private static final String PARAMETER_ID_RULE = "id_reservation_rule";
    private static final String PARAMETER_TIME_SLOT_DATA = "timeSlotData";
    private static final String PARAMETER_SHIFT_SLOT = "shift_slot";

    // Marks
    private static final String MARK_TIME_SLOT = "timeSlot";
    private static final String MARK_LIST_RESERVATION_RULE = "listReservationRule";
    private static final String MARK_ID_RULE = "id_reservation_rule";
    private static final String CAN_UPDATE_ADVANCED_PARAM = "canUpdateAdvancedParam";
    private static final String CAN_UPDATE_LIMITED_ADVANCED_PARAM = "canUpdateLimitedAdvancedParam";
    private static final String MARK_SLOTS_WITH_APPOINTMENT = "slotsWithAppointment";
    private static final String MARK_NB_CUSTOMISED_TIME_SLOTS = "nbCustomisedTimeSlots";

    // Views
    private static final String VIEW_MANAGE_TYPICAL_WEEK = "manageTypicalWeek";
    private static final String VIEW_MODIFY_TIME_SLOT = "viewModifyTimeSlot";

    // Actions
    private static final String ACTION_DO_MODIFY_TIME_SLOT = "doModifyTimeSlot";
    private static final String ACTION_DO_MODIFY_LIST_TIME_SLOT = "doModifyListTimeSlot";
    private static final String ACTION_MODIFY_ADVANCED_PARAMETERS = "modifyAdvancedParameters";
    private static final String ACTION_MODIFY_GLOBAL_PARAM = "modifyGlobalParameters";
    private static final String ACTION_CONFIRM_REMOVE_PARAMETER = "confirmRemoveParameter";
    private static final String ACTION_REMOVE_PARAMETER = "doRemoveParameter";
    private static final String ACTION_CREATE_TYPICAL_WEEK = "createTypicalWeek";
    private static final String ACTION_DO_COPY_WEEK = "copyTypicalWeek";

    // Templates
    private static final String TEMPLATE_MANAGE_TYPICAL_WEEK = "admin/plugins/appointment/slots/manage_typical_week.html";
    private static final String TEMPLATE_MODIFY_TIME_SLOT = "admin/plugins/appointment/slots/modify_time_slot.html";

    // Porperties

    // Infos
    private static final String INFO_ADVANCED_PARAMETERS_UPDATED = "appointment.info.advancedparameters.updated";
    private static final String INFO_GLOBAL_PARAMETERS_UPDATED = "appointment.info.globalparameters.updated";

    private static final String INFO_PARAMETER_REMOVED = "appointment.info.advancedparameters.removed";

    @Inject
    private Models _models;

    private AppointmentFormDTO _appointmentForm;
    private TimeSlot _timeSlot;

    /**
     * Get the view of the typical week
     * 
     * @param request
     *            the request
     * @return the page
     * @throws AccessDeniedException
     */
    @View( value = VIEW_MANAGE_TYPICAL_WEEK, securityTokenAction = SECURITY_TOKEN_ACTION )
    public String getViewManageTypicalWeek( HttpServletRequest request ) throws AccessDeniedException
    {
        _timeSlot = null;
        boolean bCanUpdateAdvancedParam = true;
        boolean bCanUpdateLimitedAdvancedParam = false;
        List<List<String>> listSlotWithAppointment = new ArrayList<>( );
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        int nIdForm = Integer.parseInt( strIdForm );
        String strIdReservationRule = request.getParameter( PARAMETER_ID_RULE );
        checkFormPermission( request, strIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        int nIdReservationRule = 0;
        if ( StringUtils.isNotEmpty( strIdReservationRule ) )
        {
            nIdReservationRule = Integer.parseInt( strIdReservationRule );
            // 0 is no rule (the screen of a new typical week, shown again after a refused creation): only an existing rule is checked
            if ( nIdReservationRule != 0 )
            {
                checkRuleOfForm( nIdReservationRule, nIdForm );
            }
        }
        LocalDate dateOfApply = LocalDate.now( );
        ReservationRule reservationRule;
        if ( nIdReservationRule != 0 )
        {
            reservationRule = ReservationRuleService.findReservationRuleById( nIdReservationRule );
            LocalDate dateNow = LocalDate.now( );
            List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findByReservationRule( nIdReservationRule );
            if ( listWeekDefinition.stream( ).anyMatch( week -> !week.getDateOfApply( ).isAfter( dateNow ) ) )
            {

                bCanUpdateAdvancedParam = false;
                bCanUpdateLimitedAdvancedParam = true;
                listSlotWithAppointment = findSlotsWithAppointmentFromToday( nIdForm, listWeekDefinition );
            }
        }
        else
        {
            reservationRule = new ReservationRule( );
        }

        List<String> listDayOfWeek = new ArrayList<>( );
        List<TimeSlot> listTimeSlot = new ArrayList<>( );
        LocalTime minStartingTime = LocalTime.MIN;
        LocalTime maxEndingTime = LocalTime.MAX;

        if ( nIdReservationRule == 0
                && ( _appointmentForm == null || _appointmentForm.getIdReservationRule( ) != 0 || _appointmentForm.getIdForm( ) != nIdForm ) )
        {
            _appointmentForm = FormService.buildAppointmentFormWithoutReservationRule( nIdForm );

        }
        else
            if ( nIdReservationRule != 0 )
            {
                _appointmentForm = FormService.buildAppointmentForm( nIdForm, nIdReservationRule );
                List<WorkingDay> listWorkingDay = reservationRule.getListWorkingDay( );
                listDayOfWeek = new ArrayList<>( WorkingDayService.getSetDaysOfWeekOfAListOfWorkingDayForFullCalendar( listWorkingDay ) );
                listTimeSlot = TimeSlotService.getListTimeSlotOfAListOfWorkingDay( listWorkingDay, dateOfApply );
                minStartingTime = WorkingDayService.getMinStartingTimeOfAListOfWorkingDay( listWorkingDay );
                maxEndingTime = WorkingDayService.getMaxEndingTimeOfAListOfWorkingDay( listWorkingDay );
            }

        _models.put( CAN_UPDATE_ADVANCED_PARAM, bCanUpdateAdvancedParam );
        _models.put( CAN_UPDATE_LIMITED_ADVANCED_PARAM, bCanUpdateLimitedAdvancedParam );
        _models.put( MARK_SLOTS_WITH_APPOINTMENT, listSlotWithAppointment );
        _models.put( MARK_NB_CUSTOMISED_TIME_SLOTS, nIdReservationRule == 0 ? 0
                : ReservationRuleService.countCustomisedTimeSlots( nIdReservationRule, _appointmentForm.getMaxCapacityPerSlot( ),
                        _appointmentForm.getDurationAppointments( ) ) );
        _models.put( PARAMETER_DAY_OF_WEEK, listDayOfWeek );
        _models.put( PARAMETER_EVENTS, listTimeSlot );
        _models.put( PARAMETER_MIN_TIME, minStartingTime );
        _models.put( PARAMETER_MAX_TIME, maxEndingTime );
        _models.put( PARAMETER_MIN_DURATION, LocalTime.MIN.plusMinutes( AppointmentUtilities.THIRTY_MINUTES ) );
        _models.put( MARK_ID_RULE, nIdReservationRule );
        _models.put( MARK_LIST_RESERVATION_RULE, ReservationRuleService.findListReservationRule( nIdForm ) );
        addElementsToModel( _appointmentForm, getUser( ), getLocale( ), _models );
        return getPage( MESSAGE_TYPICAL_WEEK_PAGE_TITLE, TEMPLATE_MANAGE_TYPICAL_WEEK, _models );
    }

    /**
     * Create typical week
     * 
     * @param request
     *            the request
     * @return Html Page
     * @throws AccessDeniedException
     */
    @Action( value = ACTION_CREATE_TYPICAL_WEEK, securityTokenAction = SECURITY_TOKEN_ACTION )
    public String doCreateTypicalWeek( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        int nIdForm = Integer.parseInt( strIdForm );
        checkFormPermission( request, strIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        populate( _appointmentForm, request );
        // the rule is created for the checked form, whatever the spelling of its identifier posted
        _appointmentForm.setIdForm( nIdForm );
        _appointmentForm.setCalendarTemplateId( 1 );
        if ( !validateBean( _appointmentForm, VALIDATION_ATTRIBUTES_PREFIX ) || !validateReservationRuleBean( request, VALIDATION_ATTRIBUTES_PREFIX )
                || !checkConstraints( _appointmentForm ) )
        {
            return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, nIdForm, PARAMETER_ID_RULE, _appointmentForm.getIdReservationRule( ) );
        }

        int nIdreservationRule = ReservationRuleService.createTypicalWeek( _appointmentForm );
        logAdminAction( AccessLoggerConstants.EVENT_TYPE_CREATE, "appointment.createTypicalWeek", Map.of( "id_form", nIdForm, "id_rule", nIdreservationRule ) );
        addInfo( INFO_ADVANCED_PARAMETERS_UPDATED, getLocale( ) );
        return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, nIdForm, PARAMETER_ID_RULE, nIdreservationRule );
    }

    /**
     * Modify typical week
     * 
     * @param request
     *            the request
     * @return the page
     * @throws AccessDeniedException
     */
    @Action( value = ACTION_MODIFY_ADVANCED_PARAMETERS, securityTokenAction = SECURITY_TOKEN_ACTION )
    public String doModifyAdvancedParameters( HttpServletRequest request ) throws AccessDeniedException
    {

        checkFormPermission( request, String.valueOf( _appointmentForm.getIdForm( ) ), AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        // The advanced parameters as stored, to know whether the grid of time slots changes
        AppointmentFormDTO appointmentFormStored = FormService.buildAppointmentForm( _appointmentForm.getIdForm( ), _appointmentForm.getIdReservationRule( ) );
        // The advanced parameters do not post the activation of the form: populate would set it to false and skip the check of the weeks open in FO
        boolean bIsActive = _appointmentForm.getIsActive( );
        int nIdFormChecked = _appointmentForm.getIdForm( );
        int nIdRuleChecked = _appointmentForm.getIdReservationRule( );
        if ( nIdRuleChecked != 0 )
        {
            checkRuleOfForm( nIdRuleChecked, nIdFormChecked );
        }
        populate( _appointmentForm, request );
        _appointmentForm.setIsActive( bIsActive );
        // the form and the rule written are the ones checked, whatever the identifiers posted (id_form, id_reservation_rule...)
        _appointmentForm.setIdForm( nIdFormChecked );
        _appointmentForm.setIdReservationRule( nIdRuleChecked );
        List<Slot> listSlotsImpacted = new ArrayList<>( );
        List<Slot> listSlotsImpactedWithAppointment = new ArrayList<>( );

        LocalDate dateNow = LocalDate.now( );
        List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findByReservationRule( _appointmentForm.getIdReservationRule( ) );
        boolean bAlreadyApplied = listWeekDefinition.stream( ).anyMatch( week -> !week.getDateOfApply( ).isAfter( dateNow ) );
        if ( bAlreadyApplied )
        {
            _appointmentForm = keepOnlyEditableAdvancedParameters( _appointmentForm );
        }
        if ( !validateReservationRuleBean( _appointmentForm, VALIDATION_ATTRIBUTES_PREFIX ) || !validateBean( _appointmentForm, VALIDATION_ATTRIBUTES_PREFIX )
                || !checkConstraints( _appointmentForm ) )
        {
            return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, _appointmentForm.getIdForm( ), PARAMETER_ID_RULE,
                    _appointmentForm.getIdReservationRule( ) );
        }

        // Same grid: the time slots customised one by one and the specific slots of the assigned weeks are kept
        boolean bSameGrid = ReservationRuleService.hasSameGrid( appointmentFormStored, _appointmentForm );
        for ( WeekDefinition week : listWeekDefinition )
        {
            if ( week.getEndingDateOfApply( ).isBefore( dateNow ) )
            {
                continue;
            }
            LocalDate startingDate = week.getDateOfApply( ).isBefore( dateNow ) ? dateNow : week.getDateOfApply( );
            listSlotsImpacted.addAll( SlotService.findSlotsByIdFormAndDateRange( _appointmentForm.getIdForm( ), startingDate.atStartOfDay( ),
                    week.getEndingDateOfApply( ).atTime( LocalTime.MAX ) ) );
            listSlotsImpactedWithAppointment.addAll( SlotService.findSlotWithAppointmentByDateRange( _appointmentForm.getIdForm( ),
                    startingDate.atStartOfDay( ), week.getEndingDateOfApply( ).atTime( LocalTime.MAX ) ) );
        }
        if ( bSameGrid )
        {
            listSlotsImpacted.removeIf( Slot::getIsSpecific );
            listSlotsImpactedWithAppointment.removeIf( Slot::getIsSpecific );
        }

        // if there are slots impacted
        if ( CollectionUtils.isNotEmpty( listSlotsImpacted ) )
        {
            // if there are appointments impacted
            if ( CollectionUtils.isNotEmpty( listSlotsImpactedWithAppointment ) )
            {

                if ( !bAlreadyApplied && !AppointmentUtilities.checkNoAppointmentsImpacted( listSlotsImpactedWithAppointment, _appointmentForm ) )
                {
                    addError( MESSAGE_ERROR_MODIFY_FORM_HAS_APPOINTMENTS_AFTER_DATE_OF_MODIFICATION, getLocale( ) );
                    return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, _appointmentForm.getIdForm( ), PARAMETER_ID_RULE,
                            _appointmentForm.getIdReservationRule( ) );
                }
                if ( bAlreadyApplied && !AppointmentUtilities.checkBookedSlotsOnGrid( listSlotsImpactedWithAppointment,
                        LocalTime.parse( FormService.buildAppointmentForm( _appointmentForm.getIdForm( ), _appointmentForm.getIdReservationRule( ) ).getTimeStart( ) ),
                        LocalTime.parse( _appointmentForm.getTimeStart( ) ), LocalTime.parse( _appointmentForm.getTimeEnd( ) ),
                        _appointmentForm.getDurationAppointments( ) ) )
                {
                    addError( I18nService.getLocalizedString( MESSAGE_ERROR_SLOT_OUT_OF_GRID, new Object [ ] {
                            _appointmentForm.getDurationAppointments( )
                    }, getLocale( ) ) );
                    return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, _appointmentForm.getIdForm( ), PARAMETER_ID_RULE,
                            _appointmentForm.getIdReservationRule( ) );
                }
                manageTheSlotsAndAppointmentsImpacted( listSlotsImpactedWithAppointment, listSlotsImpacted, Boolean.TRUE,
                        _appointmentForm.getMaxCapacityPerSlot( ), Boolean.FALSE, Boolean.FALSE );
            }
            else
            {
                // No check, delete all the slots
                SlotService.deleteListSlots( listSlotsImpacted );
            }
        }

        if ( listWeekDefinition.stream( ).anyMatch( week -> week.getDateOfApply( ).isBefore( dateNow ) ) )
        {
            ReservationRuleService.archivePastPeriods( _appointmentForm.getIdForm( ), _appointmentForm.getIdReservationRule( ), getLocale( ) );
        }
        ReservationRuleService.updateAdvancedParameters( _appointmentForm );

        logAdminAction( AccessLoggerConstants.EVENT_TYPE_MODIFY, "appointment.modifyTypicalWeek", Map.of( "id_form", _appointmentForm.getIdForm( ), "id_rule", _appointmentForm.getIdReservationRule( ) ) );
        addInfo( INFO_ADVANCED_PARAMETERS_UPDATED, getLocale( ) );
        return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, _appointmentForm.getIdForm( ), PARAMETER_ID_RULE,
                _appointmentForm.getIdReservationRule( ) );
    }

    /**
     * Find the starting time, the ending time and the number of places taken of the slots with appointments from today on the periods where the typical week is applied
     *
     * @param nIdForm
     *            the form id
     * @param listWeekDefinition
     *            the periods where the typical week is applied
     * @return the starting time (HH:mm), the ending time (HH:mm) and the number of places taken of each slot with appointments
     */
    private List<List<String>> findSlotsWithAppointmentFromToday( int nIdForm, List<WeekDefinition> listWeekDefinition )
    {
        LocalDate dateNow = LocalDate.now( );
        List<Slot> listSlot = new ArrayList<>( );
        for ( WeekDefinition week : listWeekDefinition )
        {
            if ( !week.getEndingDateOfApply( ).isBefore( dateNow ) )
            {
                LocalDate startingDate = week.getDateOfApply( ).isBefore( dateNow ) ? dateNow : week.getDateOfApply( );
                listSlot.addAll( SlotService.findSlotWithAppointmentByDateRange( nIdForm, startingDate.atStartOfDay( ),
                        week.getEndingDateOfApply( ).atTime( LocalTime.MAX ) ) );
            }
        }
        DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern( "HH:mm" );
        return listSlot.stream( ).filter( slot -> slot.getNbPlacesTaken( ) > 0 )
                .map( slot -> Arrays.asList( slot.getStartingDateTime( ).format( timeFormatter ), slot.getEndingDateTime( ).format( timeFormatter ),
                        String.valueOf( slot.getNbPlacesTaken( ) ) ) )
                .collect( Collectors.toList( ) );
    }

    /**
     * Build the appointment form from the database with only the advanced parameters that can be modified on a typical week already applied in the past : the
     * starting time, the ending time and the capacity per slot
     *
     * @param appointmentForm
     *            the appointment form populated with the request
     * @return the appointment form from the database with the modifiable advanced parameters of the request
     */
    private AppointmentFormDTO keepOnlyEditableAdvancedParameters( AppointmentFormDTO appointmentForm )
    {
        AppointmentFormDTO appointmentFormInDb = FormService.buildAppointmentForm( appointmentForm.getIdForm( ), appointmentForm.getIdReservationRule( ) );
        appointmentFormInDb.setTimeStart( appointmentForm.getTimeStart( ) );
        appointmentFormInDb.setTimeEnd( appointmentForm.getTimeEnd( ) );
        appointmentFormInDb.setMaxCapacityPerSlot( appointmentForm.getMaxCapacityPerSlot( ) );
        return appointmentFormInDb;
    }

    /**
     * Modify global param of thr typical week
     * 
     * @param request
     *            the request
     * @return the page
     * @throws AccessDeniedException
     */
    @Action( value = ACTION_MODIFY_GLOBAL_PARAM, securityTokenAction = SECURITY_TOKEN_ACTION )
    public String doModifyGlobalParameters( HttpServletRequest request ) throws AccessDeniedException
    {
        checkFormPermission( request, String.valueOf( _appointmentForm.getIdForm( ) ), AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        int nIdFormChecked = _appointmentForm.getIdForm( );
        int nIdRuleChecked = _appointmentForm.getIdReservationRule( );
        if ( nIdRuleChecked != 0 )
        {
            checkRuleOfForm( nIdRuleChecked, nIdFormChecked );
        }
        ReservationRule reservationRule = new ReservationRule( );
        reservationRule.setIdReservationRule( nIdRuleChecked );
        populate( _appointmentForm, request );
        // the form and the rule written are the ones checked, whatever the identifiers posted (id_form, id_reservation_rule...)
        _appointmentForm.setIdForm( nIdFormChecked );
        _appointmentForm.setIdReservationRule( nIdRuleChecked );
        ReservationRuleService.fillInReservationRule( reservationRule, _appointmentForm, _appointmentForm.getIdForm( ) );

        if ( !validateReservationRuleBean( _appointmentForm, VALIDATION_ATTRIBUTES_PREFIX ) || !checkMultiSlotFormTypeBookablePlaces( _appointmentForm )
                || !checkSlotCapacityAndPeoplePerAppointment( _appointmentForm ) )
        {
            return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, _appointmentForm.getIdForm( ), PARAMETER_ID_RULE,
                    _appointmentForm.getIdReservationRule( ) );
        }

        ReservationRuleHome.update( reservationRule );
        addInfo( INFO_GLOBAL_PARAMETERS_UPDATED, getLocale( ) );
        return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, _appointmentForm.getIdForm( ), PARAMETER_ID_RULE,
                _appointmentForm.getIdReservationRule( ) );
    }

    /**
     * Manages the removal form of a appointment whose identifier is in the HTTP request
     * 
     * @param request
     *            The HTTP request
     * @return the HTML code to confirm
     */
    @Action( value = ACTION_CONFIRM_REMOVE_PARAMETER, securityTokenAction = SECURITY_TOKEN_ACTION )
    public String getConfirmRemoveParameter( HttpServletRequest request )
    {
        UrlItem url = new UrlItem( getActionUrl( ACTION_REMOVE_PARAMETER ) );
        url.addParameter( PARAMETER_ID_RULE, request.getParameter( PARAMETER_ID_RULE ) );
        url.addParameter( PARAMETER_ID_FORM, request.getParameter( PARAMETER_ID_FORM ) );

        String strMessageUrl = AdminMessageService.getMessageUrl( request, MESSAGE_CONFIRM_REMOVE_WEEK_DEFINITION, url.getUrl( ),
                AdminMessage.TYPE_CONFIRMATION );
        return redirect( request, strMessageUrl );
    }

    /**
     * Handles the removal form of a week rul
     * 
     * @param request
     *            The HTTP request
     * @throws AccessDeniedException
     *             If the user is not authorized to access this feature
     */
    @Action( value = ACTION_REMOVE_PARAMETER, securityTokenAction = SECURITY_TOKEN_ACTION )
    public String doRemoveParameter( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        int nIdReservationRule = Integer.parseInt( request.getParameter( PARAMETER_ID_RULE ) );
        checkFormPermission( request, strIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        checkRuleOfForm( nIdReservationRule, Integer.parseInt( strIdForm ) );
        List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findByReservationRule( nIdReservationRule );
        if ( CollectionUtils.isNotEmpty( listWeekDefinition ) )
        {

            return redirect( request, AdminMessageService.getMessageUrl( request, MESSAGE_ERROR_RULE_ASSIGNED, AdminMessage.TYPE_STOP ) );
        }

        checkFormPermission( request, strIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        if ( AppointmentUtilities.weekIsOpenInFO( _appointmentForm, listWeekDefinition, getLocale( ) ) )
        {

            return redirect( request, AdminMessageService.getMessageUrl( request, ERROR_MESSAGE_WEEK_IS_OPEN_FO, AdminMessage.TYPE_STOP ) );

        }
        ReservationRuleService.removeReservationRule( nIdReservationRule );
        addInfo( INFO_PARAMETER_REMOVED, getLocale( ) );
        return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, Integer.parseInt( strIdForm ) );
    }

    /**
     * Copy typical week
     * 
     * @param request
     *            the request
     * @return Html Page
     * @throws AccessDeniedException
     */
    @Action( value = ACTION_DO_COPY_WEEK, securityTokenAction = SECURITY_TOKEN_ACTION )
    public String doCopyWeek( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        int nIdForm = Integer.parseInt( strIdForm );
        int nIdReservationRule = Integer.parseInt( request.getParameter( PARAMETER_ID_RULE ) );

        checkFormPermission( request, strIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        checkRuleOfForm( nIdReservationRule, nIdForm );
        if ( ReservationRuleService.copyReservationRule( nIdReservationRule ) == 0 )
        {
            addError( MESSAGE_ERROR_WEEK_NOT_COPIED, getLocale( ) );
        }
        return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, nIdForm, PARAMETER_ID_RULE, nIdReservationRule );

    }

    /**
     * Get the view to modify a time slot
     * 
     * @param request
     *            the request
     * @return the page
     */
    @View( value = VIEW_MODIFY_TIME_SLOT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public String getViewModifyTimeSlot( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        checkFormPermission( request, strIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        int nIdTimeSlot = Integer.parseInt( request.getParameter( PARAMETER_ID_TIME_SLOT ) );
        checkTimeSlotOfForm( nIdTimeSlot, NumberUtils.toInt( request.getParameter( PARAMETER_ID_RULE ), -1 ), NumberUtils.toInt( strIdForm, -1 ) );
        if ( ( _timeSlot == null ) || ( nIdTimeSlot != _timeSlot.getIdTimeSlot( ) ) )
        {
            _timeSlot = TimeSlotService.findTimeSlotById( nIdTimeSlot );
        }
        addInfo( MESSAGE_WARNING_CHANGES_APPLY_TO_ALL, getLocale( ) );
        _models.put( PARAMETER_ID_FORM, request.getParameter( PARAMETER_ID_FORM ) );
        _models.put( MARK_ID_RULE, request.getParameter( PARAMETER_ID_RULE ) );
        _models.put( MARK_TIME_SLOT, _timeSlot );
        return getPage( MESSAGE_MODIFY_TIME_SLOT_PAGE_TITLE, TEMPLATE_MODIFY_TIME_SLOT, _models );
    }

    /**
     * Do modify a time slot
     * 
     * @param request
     *            the request
     * @return to the page of the typical week
     * @throws AccessDeniedException
     */
    @Action( value = ACTION_DO_MODIFY_TIME_SLOT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public String doModifyTimeSlot( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        int nIdForm = Integer.parseInt( strIdForm );
        String strIdReservationRule = request.getParameter( PARAMETER_ID_RULE );
        int nIdReservationRule = Integer.parseInt( strIdReservationRule );
        checkFormPermission( request, strIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        String strIdTimeSlot = request.getParameter( PARAMETER_ID_TIME_SLOT );
        int nIdTimeSlot = Integer.parseInt( strIdTimeSlot );
        checkTimeSlotOfForm( nIdTimeSlot, nIdReservationRule, nIdForm );
        TimeSlot oldTimeSlot = TimeSlotService.findTimeSlotById( nIdTimeSlot );

        if ( _timeSlot == null || nIdTimeSlot != _timeSlot.getIdTimeSlot( ) )
        {
            _timeSlot = oldTimeSlot;
        }
        boolean bIsOpen = Boolean.parseBoolean( request.getParameter( PARAMETER_IS_OPEN ) );
        boolean bOpeningHasChanged = false;
        int nMaxCapacity = Integer.parseInt( request.getParameter( PARAMETER_MAX_CAPACITY ) );
        LocalTime endingTime = LocalTime.parse( request.getParameter( PARAMETER_ENDING_TIME ) );
        boolean bShiftSlot = Boolean.parseBoolean( request.getParameter( PARAMETER_SHIFT_SLOT ) );
        boolean bEndingTimeHasChanged = false;
        boolean bMaxCapacityHasChanged = false;
        LocalDate dateNow = LocalDate.now( );
        List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findByReservationRule( nIdReservationRule );

        if ( listWeekDefinition.stream( ).anyMatch( week -> week.getDateOfApply( ).isBefore( dateNow ) ) )
        {

            addError( MESSAGE_ERROR_MODIFICATION_WEEK_ASSIGNED_IN_PAST, getLocale( ) );
            return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, nIdForm, PARAMETER_ID_RULE, nIdReservationRule );
        }
        if ( AppointmentUtilities.weekIsOpenInFO( _appointmentForm, listWeekDefinition, getLocale( ) ) )
        {

            addError( ERROR_MESSAGE_WEEK_IS_OPEN_FO, getLocale( ) );
            return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, nIdForm, PARAMETER_ID_RULE, nIdReservationRule );

        }
        if ( bIsOpen != _timeSlot.getIsOpen( ) )
        {
            _timeSlot.setIsOpen( bIsOpen );
            bOpeningHasChanged = true;
        }
        if ( nMaxCapacity != oldTimeSlot.getMaxCapacity( ) )
        {
            _timeSlot.setMaxCapacity( nMaxCapacity );
            bMaxCapacityHasChanged = true;
        }
        LocalTime previousEndingTime = oldTimeSlot.getEndingTime( );
        if ( !endingTime.equals( previousEndingTime ) )
        {
            _timeSlot.setEndingTime( endingTime );
            if ( !checkEndingTimeOfTimeSlot( endingTime, _timeSlot ) )
            {
                Map<String, String> additionalParameters = new HashMap<>( );
                additionalParameters.put( PARAMETER_ID_FORM, strIdForm );
                additionalParameters.put( PARAMETER_ID_RULE, strIdReservationRule );
                return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, additionalParameters );
            }
            bEndingTimeHasChanged = true;
        }
        List<Slot> listSlotsImpacted = new ArrayList<>( );
        List<Slot> listSlotsImpactedByDate = new ArrayList<>( );

        for ( WeekDefinition week : listWeekDefinition )
        {

            listSlotsImpacted.addAll( AppointmentUtilities.findSlotsImpactedByThisTimeSlot( _timeSlot, nIdForm, week.getIdWeekDefinition( ), bShiftSlot ) );
            listSlotsImpactedByDate.addAll( SlotService.findSlotWithAppointmentByDateRange( nIdForm, week.getDateOfApply( ).atStartOfDay( ),
                    week.getEndingDateOfApply( ).atTime( LocalTime.MAX ) ) );

        }

        // If there are slots impacted
        if ( CollectionUtils.isNotEmpty( listSlotsImpacted ) )
        {
            List<Integer> listIdSlotsImpacted = listSlotsImpacted.stream( ).map( Slot::getIdSlot ).collect( Collectors.toList( ) );
            List<Slot> listSlotsImpactedWithAppointment = listSlotsImpactedByDate.stream( ).filter( slot -> listIdSlotsImpacted.contains( slot.getIdSlot( ) ) )
                    .collect( Collectors.toList( ) );
            // if there are appointments impacted
            if ( CollectionUtils.isNotEmpty( listSlotsImpactedWithAppointment ) )
            {
                // If the ending time of the time slot has changed or if the max
                // capacity has decreased
                if ( bEndingTimeHasChanged || nMaxCapacity < oldTimeSlot.getMaxCapacity( ) )
                {
                    // Error, the time slot can't be changed
                    addError( MESSAGE_ERROR_APPOINTMENT_ON_SLOT, getLocale( ) );
                    addError( listSlotsImpactedWithAppointment.size( ) + " slot impacté(s)" );
                    Map<String, String> additionalParameters = new HashMap<>( );
                    additionalParameters.put( PARAMETER_ID_FORM, strIdForm );
                    additionalParameters.put( PARAMETER_ID_RULE, strIdReservationRule );
                    return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, additionalParameters );
                }
                // Get the slot whith appointment (the appointments that are not
                // cancelled)
                List<Slot> listSlotsWithAppointmentNotCancelled = listSlotsImpactedWithAppointment.stream( ).filter( slot -> slot.getNbPlacesTaken( ) > 0 )
                        .collect( Collectors.toList( ) );
                if ( bOpeningHasChanged && CollectionUtils.isNotEmpty( listSlotsWithAppointmentNotCancelled ) )
                {
                    addInfo( MESSAGE_INFO_VALIDATED_APPOINTMENTS_IMPACTED, getLocale( ) );
                }
                manageTheSlotsAndAppointmentsImpacted( listSlotsImpactedWithAppointment, listSlotsImpacted, bMaxCapacityHasChanged, nMaxCapacity,
                        bOpeningHasChanged, bIsOpen );
            }
            else
            {
                // no need to check appointments, delete all the slots
                SlotService.deleteListSlots( listSlotsImpacted );
            }
        }
        TimeSlotService.updateTimeSlot( _timeSlot, bEndingTimeHasChanged, previousEndingTime, bShiftSlot );

        logAdminAction( AccessLoggerConstants.EVENT_TYPE_MODIFY, "appointment.modifyTimeSlot", Map.of( "id_form", nIdForm, "id_time_slot", _timeSlot.getIdTimeSlot( ) ) );
        addInfo( MESSAGE_INFO_SLOT_UPDATED, getLocale( ) );
        return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, nIdForm, PARAMETER_ID_RULE, nIdReservationRule );
    }

    /**
     * Do modify a time slot
     * 
     * @param request
     *            the request
     * @return to the page of the typical week
     * @throws AccessDeniedException
     */
    @Action( value = ACTION_DO_MODIFY_LIST_TIME_SLOT, securityTokenAction = SECURITY_TOKEN_ACTION )
    public String doModifyListTimeSlot( HttpServletRequest request ) throws AccessDeniedException
    {
        String strIdForm = request.getParameter( PARAMETER_ID_FORM );
        String strCap = request.getParameter( PARAMETER_CAPACITY_MOD );
        int nIdForm = Integer.parseInt( strIdForm );
        String strIdReservationRule = request.getParameter( PARAMETER_ID_RULE );
        int nIdReservationRule = Integer.parseInt( strIdReservationRule );
        int nVarMaxCapacity = 0;
        int nMaxCapacity = -1;
        checkFormPermission( request, strIdForm, AppointmentResourceIdService.PERMISSION_MODIFY_ADVANCED_SETTING_FORM );
        String strJson = request.getParameter( PARAMETER_TIME_SLOT_DATA );
        if ( strJson != null )
        {
            // Unescape potentially double-encoded HTML entities from SafeRequestFilter
            String strPrevious;
            do
            {
                strPrevious = strJson;
                strJson = org.apache.commons.text.StringEscapeUtils.unescapeHtml4( strJson );
            }
            while ( !strJson.equals( strPrevious ) );
        }
        LOGGER.debug( "Time slots received: {} characters", StringUtils.length( strJson ) );
        ObjectMapper mapper = new ObjectMapper( );
        mapper.registerModule( new JavaTimeModule( ) );
        mapper.configure( DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false );

        List<TimeSlot> listTimeSlot = new ArrayList<>( );
        List<TimeSlot> listTimeSlotJson = new ArrayList<>( );

        try
        {

            listTimeSlotJson = mapper.readValue( strJson, new TypeReference<List<TimeSlot>>( )
            {
            } );

        }
        catch( IOException e )
        {

            LOGGER.warn( "The time slots received for the form {} cannot be read: {}", nIdForm, e.getClass( ).getSimpleName( ) );
            addError( MESSAGE_ERROR_PARSING_JSON, getLocale( ) );
            return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, nIdForm, PARAMETER_ID_RULE, nIdReservationRule );

        }
        boolean bStateHasChanged = false;
        boolean bIsOpen = false;
        String strIsOpen = request.getParameter( PARAMETER_IS_OPEN );

        if ( strIsOpen.equalsIgnoreCase( "true" ) || strIsOpen.equalsIgnoreCase( "false" ) )
        {

            bStateHasChanged = true;
            bIsOpen = Boolean.parseBoolean( strIsOpen );
        }
        boolean bMaxCapacityIsLower = false;
        LocalDate dateNow = LocalDate.now( );

        if ( strCap.equals( VAR_CAP ) )
        {

            nVarMaxCapacity = Integer.parseInt( request.getParameter( PARAMETER_MAX_CAPACITY ) );

        }
        else
            if ( strCap.equals( NEW_CAP ) )
            {

                nMaxCapacity = Integer.parseInt( request.getParameter( PARAMETER_MAX_CAPACITY ) );

            }

        List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findByReservationRule( nIdReservationRule );

        if ( listWeekDefinition.stream( ).anyMatch( week -> week.getDateOfApply( ).isBefore( dateNow ) ) )
        {

            addError( MESSAGE_ERROR_MODIFICATION_WEEK_ASSIGNED_IN_PAST, getLocale( ) );
            return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, nIdForm, PARAMETER_ID_RULE, nIdReservationRule );
        }
        if ( AppointmentUtilities.weekIsOpenInFO( _appointmentForm, listWeekDefinition, getLocale( ) ) )
        {

            addError( ERROR_MESSAGE_WEEK_IS_OPEN_FO, getLocale( ) );
            return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, nIdForm, PARAMETER_ID_RULE, nIdReservationRule );

        }
        checkRuleOfForm( nIdReservationRule, nIdForm );
        for ( TimeSlot time : listTimeSlotJson )
        {
            checkTimeSlotOfForm( time.getIdTimeSlot( ), nIdReservationRule, nIdForm );
        }
        for ( TimeSlot time : listTimeSlotJson )
        {

            TimeSlot timeSlot = TimeSlotService.findTimeSlotById( time.getIdTimeSlot( ) );
            if ( bStateHasChanged && bIsOpen != timeSlot.getIsOpen( ) )
            {
                timeSlot.setIsOpen( bIsOpen );
            }
            if ( nMaxCapacity >= 0 && nMaxCapacity != timeSlot.getMaxCapacity( ) )
            {
                // Compare with the capacity before it is replaced
                if ( nMaxCapacity < timeSlot.getMaxCapacity( ) )
                {

                    bMaxCapacityIsLower = true;
                }
                timeSlot.setMaxCapacity( nMaxCapacity );
            }
            else
            {
                if ( timeSlot.getMaxCapacity( ) + nVarMaxCapacity > 0 )
                {

                    timeSlot.setMaxCapacity( timeSlot.getMaxCapacity( ) + nVarMaxCapacity );

                }
                else
                {

                    timeSlot.setMaxCapacity( 0 );
                }
                if ( nVarMaxCapacity < 0 )
                {

                    bMaxCapacityIsLower = true;
                }
            }
            listTimeSlot.add( timeSlot );
        }

        List<Slot> listSlotsImpacted = new ArrayList<>( );
        List<Slot> listSlotsImpactedByDate = new ArrayList<>( );

        for ( WeekDefinition week : listWeekDefinition )
        {
            for ( TimeSlot timeSlot : listTimeSlot )
            {
                listSlotsImpacted.addAll( AppointmentUtilities.findSlotsImpactedByThisTimeSlot( timeSlot, nIdForm, week.getIdWeekDefinition( ), false ) );
            }
            listSlotsImpactedByDate.addAll( SlotService.findSlotWithAppointmentByDateRange( nIdForm, week.getDateOfApply( ).atStartOfDay( ),
                    week.getEndingDateOfApply( ).atTime( LocalTime.MAX ) ) );
        }

        // If there are slots impacted
        if ( CollectionUtils.isNotEmpty( listSlotsImpacted ) )
        {
            List<Integer> listIdSlotsImpacted = listSlotsImpacted.stream( ).map( Slot::getIdSlot ).collect( Collectors.toList( ) );
            List<Slot> listSlotsImpactedWithAppointment = listSlotsImpactedByDate.stream( ).filter( slot -> listIdSlotsImpacted.contains( slot.getIdSlot( ) ) )
                    .collect( Collectors.toList( ) );

            // if there are appointments impacted
            if ( CollectionUtils.isNotEmpty( listSlotsImpactedWithAppointment ) )
            {
                // if the max capacity has decreased
                if ( bMaxCapacityIsLower )
                {
                    // Error, the time slot can't be changed
                    addError( MESSAGE_ERROR_APPOINTMENT_ON_SLOT, getLocale( ) );
                    addError( listSlotsImpactedWithAppointment.size( ) + " slot impacté(s)" );
                    Map<String, String> additionalParameters = new HashMap<>( );
                    additionalParameters.put( PARAMETER_ID_FORM, strIdForm );
                    additionalParameters.put( PARAMETER_ID_RULE, strIdReservationRule );
                    return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, additionalParameters );
                }

                manageTheSlotsAndAppointmentsImpacted( listSlotsImpactedWithAppointment, listSlotsImpacted, nMaxCapacity, nVarMaxCapacity, bIsOpen,
                        bStateHasChanged );
            }
            else
            {
                // no need to check appointments, delete all the slots
                SlotService.deleteListSlots( listSlotsImpacted );
            }
        }

        TimeSlotService.updateListTimeSlot( listTimeSlot );
        if ( CollectionUtils.isNotEmpty( listTimeSlot ) && CollectionUtils.isNotEmpty( listWeekDefinition ) )
        {

            AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( WeekDefinitionEvent.class, new TypeQualifier( EventAction.UPDATE ) ), new WeekDefinitionEvent( nIdForm, listWeekDefinition ) );
        }

        addInfo( MESSAGE_INFO_SLOT_UPDATED, getLocale( ) );
        return redirect( request, VIEW_MANAGE_TYPICAL_WEEK, PARAMETER_ID_FORM, nIdForm, PARAMETER_ID_RULE, nIdReservationRule );
    }

    /**
     * Check the ending time of a time slot
     * 
     * @param endingTime
     *            the new ending time
     * @param timeSlot
     *            the time slot
     * @return false if there is an error
     */
    private boolean checkEndingTimeOfTimeSlot( LocalTime endingTime, TimeSlot timeSlot )
    {
        boolean bReturn = true;
        WorkingDay workingDay = WorkingDayService.findWorkingDayById( timeSlot.getIdWorkingDay( ) );
        if ( endingTime.isAfter( WorkingDayService.getMaxEndingTimeOfAWorkingDay( workingDay ) ) )
        {
            bReturn = false;
            addError( MESSAGE_SLOT_CAN_NOT_END_AFTER_DAY_OR_FORM, getLocale( ) );
        }
        if ( endingTime.isBefore( timeSlot.getStartingTime( ) ) || endingTime.equals( timeSlot.getStartingTime( ) ) )
        {
            bReturn = false;
            addError( MESSAGE_ERROR_TIME_END_BEFORE_TIME_START, getLocale( ) );
        }
        return bReturn;
    }

    /**
     * Update the slots with appointments impacted by a modification of a typical week or a modification of a timeSlot Delete the slots with no appointments
     * 
     * @param listAppointmentsImpacted
     *            the appointments impacted
     * @param listSlotsImpacted
     *            the slots impacted
     * @param bMaxCapacityHasChanged
     *            True if the capacity has changed
     * @param nMaxCapacity
     *            the max capacity
     * @param bOpeningHasChanged
     *            true if the opening has changed
     * @param bIsOpen
     *            the new boolean opening value
     */
    private void manageTheSlotsAndAppointmentsImpacted( List<Slot> listSlotsImpactedWithAppointments, List<Slot> listSlotsImpacted,
            boolean bMaxCapacityHasChanged, int nMaxCapacity, boolean bOpeningHasChanged, boolean bIsOpen )
    {
        // Need to delete the slots that are impacted but with no
        // appointments
        List<Integer> listIdSlotsImpactedWithAppointments = listSlotsImpactedWithAppointments.stream( ).map( Slot::getIdSlot ).collect( Collectors.toList( ) );
        List<Slot> listslotImpactedWithoutAppointments = listSlotsImpacted.stream( )
                .filter( p -> !listIdSlotsImpactedWithAppointments.contains( p.getIdSlot( ) ) ).collect( Collectors.toList( ) );

        SlotService.deleteListSlots( listslotImpactedWithoutAppointments );
        for ( Slot slotImpacted : listSlotsImpactedWithAppointments )
        {
            slotImpacted = updateRemainingPlaces( slotImpacted, bMaxCapacityHasChanged, nMaxCapacity, bOpeningHasChanged, bIsOpen );
            SlotSafeService.updateSlot( slotImpacted );
        }
    }

    /**
     * Update the slots with appointments impacted by a modification of a typical week or a modification of a timeSlot Delete the slots with no appointments
     * 
     * @param listAppointmentsImpacted
     *            the appointments impacted
     * @param listSlotsImpacted
     *            the slots impacted
     * @param nMaxCapacity
     *            the max capacity
     * @param bIsOpen
     *            the new boolean opening value
     */
    private void manageTheSlotsAndAppointmentsImpacted( List<Slot> listSlotsImpactedWithAppointments, List<Slot> listSlotsImpacted, int nMaxCapacity,
            int nVarMaxCapacity, boolean bIsOpen, boolean bStateHasChanged )
    {
        boolean bOpeningHasChanged = false;
        boolean binfoOpeningHasChanged = false;
        boolean bMaxCapacityHasChanged = false;
        // Need to delete the slots that are impacted but with no
        // appointments
        List<Integer> listIdSlotsImpactedWithAppointments = listSlotsImpactedWithAppointments.stream( ).map( Slot::getIdSlot ).collect( Collectors.toList( ) );
        List<Slot> listslotImpactedWithoutAppointments = listSlotsImpacted.stream( )
                .filter( p -> !listIdSlotsImpactedWithAppointments.contains( p.getIdSlot( ) ) ).collect( Collectors.toList( ) );

        SlotService.deleteListSlots( listslotImpactedWithoutAppointments );
        for ( Slot slotImpacted : listSlotsImpactedWithAppointments )
        {
            bOpeningHasChanged = false;
            bMaxCapacityHasChanged = false;

            // The new capacity of this slot: the variation applies to the capacity of each slot
            int nNewMaxCapacity = nMaxCapacity;
            if ( ( nMaxCapacity != -1 && slotImpacted.getMaxCapacity( ) != nMaxCapacity ) )
            {

                bMaxCapacityHasChanged = true;
            }
            else
                if ( nVarMaxCapacity != 0 )
                {

                    nNewMaxCapacity = ( slotImpacted.getMaxCapacity( ) + nVarMaxCapacity ) >= 0 ? ( slotImpacted.getMaxCapacity( ) + nVarMaxCapacity ) : 0;
                    bMaxCapacityHasChanged = true;

                }
            if ( bStateHasChanged && slotImpacted.getIsOpen( ) != bIsOpen )
            {

                bOpeningHasChanged = true;
                binfoOpeningHasChanged = true;
            }
            slotImpacted = updateRemainingPlaces( slotImpacted, bMaxCapacityHasChanged, nNewMaxCapacity, bOpeningHasChanged, bIsOpen );
            SlotSafeService.updateSlot( slotImpacted );
        }
        // Get the slot whith appointment (the appointments that are not
        // cancelled)
        List<Slot> listSlotsWithAppointmentNotCancelled = listSlotsImpactedWithAppointments.stream( ).filter( slot -> slot.getNbPlacesTaken( ) > 0 )
                .collect( Collectors.toList( ) );
        if ( binfoOpeningHasChanged && CollectionUtils.isNotEmpty( listSlotsWithAppointmentNotCancelled ) )
        {
            addInfo( MESSAGE_INFO_VALIDATED_APPOINTMENTS_IMPACTED, getLocale( ) );
        }
    }

    /**
     * Update the capacity of the slot
     * 
     * @param slot
     *            the slot to update
     * @param bMaxCapacityHasChanged
     *            True if the capacity has changed
     * @param nMaxCapacity
     *            the max capacity
     * @param bOpeningHasChanged
     *            true if the opening has changed
     * @param bIsOpen
     *            the new boolean opening value Return the slot updated
     */
    private static Slot updateRemainingPlaces( Slot slot, boolean bMaxCapacityHasChanged, int nNewNbMaxCapacity, boolean bOpeningHasChanged, boolean bIsOpen )
    {
        slot = SlotHome.findByPrimaryKey( slot.getIdSlot( ) );
        // If the max capacity has been modified
        if ( bMaxCapacityHasChanged )
        {
            int nOldBnMaxCapacity = slot.getMaxCapacity( );
            nNewNbMaxCapacity = ( nNewNbMaxCapacity >= 0 ) ? nNewNbMaxCapacity : 0;
            // Need to add the diff between the old value and the new value
            // to the remaining places (if the new is higher)
            if ( nNewNbMaxCapacity > nOldBnMaxCapacity )
            {
                int nValueToAdd = nNewNbMaxCapacity - nOldBnMaxCapacity;
                slot.setNbPotentialRemainingPlaces( slot.getNbPotentialRemainingPlaces( ) + nValueToAdd );
                slot.setNbRemainingPlaces( slot.getNbRemainingPlaces( ) + nValueToAdd );
            }
            else
            {
                // the new value is lower than the previous capacity
                // !!!! If there are appointments on this slot and if the
                // slot is already full, the slot will be surbooked !!!!
                int nValueToSubstract = nOldBnMaxCapacity - nNewNbMaxCapacity;
                slot.setNbPotentialRemainingPlaces( slot.getNbPotentialRemainingPlaces( ) - nValueToSubstract );
                slot.setNbRemainingPlaces( slot.getNbRemainingPlaces( ) - nValueToSubstract );
            }
            slot.setMaxCapacity( nNewNbMaxCapacity );
        }
        if ( bOpeningHasChanged )
        {
            slot.setIsOpen( bIsOpen );
        }
        slot.setIsSpecific( false );

        return slot;
    }

    /**
     * Checks that a reservation rule belongs to the form whose permissions were checked
     *
     * @param nIdReservationRule
     *            the rule id, as posted
     * @param nIdForm
     *            the form checked
     * @throws AccessDeniedException
     *             if the rule does not exist or belongs to another form
     */
    static void checkRuleOfForm( int nIdReservationRule, int nIdForm ) throws AccessDeniedException
    {
        ReservationRule rule = ReservationRuleHome.findByPrimaryKey( nIdReservationRule );

        if ( rule == null || rule.getIdForm( ) != nIdForm )
        {
            throw new AccessDeniedException( "Reservation rule " + nIdReservationRule + " is not a rule of the form " + nIdForm );
        }
    }

    /**
     * Checks that a time slot of a typical week belongs to the given rule of the form whose permissions were checked
     *
     * @param nIdTimeSlot
     *            the time slot id, as posted
     * @param nIdReservationRule
     *            the rule id, as posted
     * @param nIdForm
     *            the form checked
     * @throws AccessDeniedException
     *             if the time slot, its working day or its rule does not belong to the form
     */
    static void checkTimeSlotOfForm( int nIdTimeSlot, int nIdReservationRule, int nIdForm ) throws AccessDeniedException
    {
        checkRuleOfForm( nIdReservationRule, nIdForm );
        TimeSlot timeSlot = TimeSlotHome.findByPrimaryKey( nIdTimeSlot );
        WorkingDay workingDay = ( timeSlot != null ) ? WorkingDayHome.findByPrimaryKey( timeSlot.getIdWorkingDay( ) ) : null;

        if ( workingDay == null || workingDay.getIdReservationRule( ) != nIdReservationRule )
        {
            throw new AccessDeniedException( "Time slot " + nIdTimeSlot + " is not a time slot of the rule " + nIdReservationRule );
        }
    }
}
