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

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.LongFunction;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.collections.CollectionUtils;
import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentHome;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentSlot;
import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.business.planning.TimeSlot;
import fr.paris.lutece.plugins.appointment.business.planning.WeekDefinition;
import fr.paris.lutece.plugins.appointment.business.planning.WorkingDay;
import fr.paris.lutece.plugins.appointment.business.rule.ReservationRule;
import fr.paris.lutece.plugins.appointment.business.slot.Period;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHold;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHoldHome;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHome;
import fr.paris.lutece.plugins.appointment.business.user.User;
import fr.paris.lutece.plugins.appointment.exception.AppointmentSavedException;
import fr.paris.lutece.plugins.appointment.exception.SlotFullException;
import fr.paris.lutece.plugins.appointment.service.AppointmentUtilities.HoldResult;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentEvents;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentDateChangedEvent;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentEvent;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentWorkflowActionEvent;
import fr.paris.lutece.plugins.appointment.service.event.SlotEvent;
import fr.paris.lutece.portal.service.util.RepeatedErrorLog;
import fr.paris.lutece.portal.service.event.EventAction;
import fr.paris.lutece.portal.service.event.Type.TypeQualifier;
import fr.paris.lutece.plugins.appointment.service.event.SlotEndingTimeChangedEvent;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.genericattributes.business.Response;
import fr.paris.lutece.plugins.genericattributes.business.ResponseHome;
import fr.paris.lutece.plugins.workflowcore.exception.ResourceWorkflowLockedException;
import fr.paris.lutece.portal.business.user.AdminUser;
import fr.paris.lutece.portal.service.admin.AdminUserService;
import fr.paris.lutece.portal.service.plugin.Plugin;
import fr.paris.lutece.portal.service.util.AppException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import fr.paris.lutece.portal.service.util.AppPropertiesService;
import fr.paris.lutece.portal.service.workflow.WorkflowService;
import fr.paris.lutece.portal.web.l10n.LocaleService;
import fr.paris.lutece.util.sql.TransactionManager;
import fr.paris.lutece.plugins.workflowcore.business.resource.ResourceWorkflow;
import fr.paris.lutece.plugins.workflowcore.business.workflow.Workflow;
import fr.paris.lutece.plugins.workflowcore.service.resource.IResourceWorkflowService;
import fr.paris.lutece.plugins.workflowcore.service.resource.ResourceWorkflowService;
import fr.paris.lutece.plugins.workflowcore.service.workflow.IWorkflowService;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.literal.NamedLiteral;
import jakarta.enterprise.inject.spi.CDI;

/**
 * Operations on the places of the slots, safe on several instances sharing one database.
 * <p>
 * Every operation on the counters of slots follows one protocol: a transaction (READ COMMITTED, {@link TransactionManager}), a lock of
 * the rows of all the slots it touches in the order of their ids ({@code SELECT ... ORDER BY id_slot FOR UPDATE}), then guarded relative
 * updates (a booking is refused when its update changes no row), then the commit. A transaction refused by the database (SQLState class
 * 40: deadlock, serialization failure) is tried once more when it is not nested in a transaction of the caller.
 * </p>
 * <p>
 * The places held while a booking form is filled in are rows of appointment_slot_hold, written under the lock of their slot and counted
 * by the potential remaining places of the slot until they expire. Their instants are epoch milliseconds of the JVM.
 * </p>
 * <p>
 * The workflow of a new appointment, and the events, run after the commit: no other system sees an appointment that is not saved. When
 * the workflow fails, the appointment is kept and the error is logged; a missing workflow resource is created in the initial state,
 * without running its reflexive actions again.
 * </p>
 */
public final class SlotSafeService
{
    private static final Logger LOGGER = LogManager.getLogger( );
    private static final RepeatedErrorLog REPLAYS = new RepeatedErrorLog( LOGGER );
    private static final String SQL_STATE_CLASS_TRANSACTION_ROLLBACK = "40";
    private static final String SQL_STATE_COMPLETION_UNKNOWN = "40003";
    private static final int DEFAULT_HOLD_MINUTES = 1;
    private static final long MILLIS_PER_MINUTE = 60_000L;

    /**
     * Private constructor - this class does not need to be instantiated
     */
    private SlotSafeService( )
    {
    }

    /**
     * Run a work in a transaction, under the locks of slots taken in the order of their ids: the protocol of every change of the counters
     * of slots, open to the modules (desks). The work receives the instant of the transaction (epoch milliseconds) and uses the guarded
     * updates of SlotHome; to give up, it throws an exception (SlotFullException when a guard failed): the transaction is rolled back and
     * the exception thrown again. A transaction refused by the database (SQLState class 40) is tried once more when it is not nested in a
     * transaction of the caller. The events are the caller's, after this method returns.
     *
     * @param <T>
     *            the type of the result
     * @param collIdSlot
     *            the ids of the slots to lock: every slot whose counters the work changes
     * @param work
     *            the work
     * @return the result of the work
     */
    public static <T> T runUnderSlotLocks( Collection<Integer> collIdSlot, LongFunction<T> work )
    {
        Plugin plugin = AppointmentPlugin.getPlugin( );
        boolean bNested = TransactionManager.getCurrentTransaction( plugin ) != null;
        List<Integer> listIdSlot = new ArrayList<>( new TreeSet<>( collIdSlot ) );
        listIdSlot.removeIf( nIdSlot -> nIdSlot == null || nIdSlot <= 0 );
        int nAttempt = 1;
        while ( true )
        {
            TransactionManager.beginTransaction( plugin );
            try
            {
                SlotHome.lockSlots( listIdSlot );
                T result = work.apply( System.currentTimeMillis( ) );
                TransactionManager.commitTransaction( plugin );
                return result;
            }
            catch( RuntimeException e )
            {
                TransactionManager.rollBack( plugin );
                if ( nAttempt == 1 && !bNested && isTransactionRollback( e ) )
                {
                    REPLAYS.warnWithoutException( "replay", "A transaction on slots is refused by the database (several requests on the same slots), it is tried once more: "
                            + RepeatedErrorLog.describe( e ) );
                    LOGGER.debug( "Transaction tried once more on the slots {}", listIdSlot );
                    nAttempt++;
                }
                else
                {
                    throw e;
                }
            }
        }
    }

    /**
     * Tell whether an exception comes from a transaction rolled back by the database (SQLState class 40: deadlock, serialization failure). When the
     * database does not know whether the transaction is done (40003), this is not the case: doing it again could book twice
     *
     * @param e
     *            the exception
     * @return true if so
     */
    static boolean isTransactionRollback( Throwable e )
    {
        for ( Throwable cause = e; cause != null; cause = ( cause.getCause( ) == cause ) ? null : cause.getCause( ) )
        {
            if ( cause instanceof SQLException )
            {
                String strSqlState = ( (SQLException) cause ).getSQLState( );
                if ( strSqlState != null && strSqlState.startsWith( SQL_STATE_CLASS_TRANSACTION_ROLLBACK ) && !SQL_STATE_COMPLETION_UNKNOWN.equals( strSqlState ) )
                {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Lock the rows of slots until the end of the current transaction, in the order of their ids. To be called in a transaction of the caller
     * that then changes the counters of these slots, before any other lock.
     *
     * @param collIdSlot
     *            the ids of the slots
     */
    public static void lockSlots( Collection<Integer> collIdSlot )
    {
        List<Integer> listIdSlot = new ArrayList<>( new TreeSet<>( collIdSlot ) );
        listIdSlot.removeIf( nIdSlot -> nIdSlot == null || nIdSlot <= 0 );
        SlotHome.lockSlots( listIdSlot );
    }

    /**
     * Create slot. When the slot has been created at the same time by another request (unique index on the form and the starting date
     * time), the slot created is returned.
     * 
     * @param slot
     *            the slot to create
     * @return slot the slot created
     */
    public static Slot createSlot( Slot slot )
    {
        HashMap<LocalDateTime, Slot> slotInDbMap = SlotService.buildMapSlotsByIdFormAndDateRangeWithDateForKey( slot.getIdForm( ), slot.getStartingDateTime( ),
                slot.getEndingDateTime( ) );
        if ( !slotInDbMap.isEmpty( ) )
        {
            return slotInDbMap.get( slot.getStartingDateTime( ) );
        }
        try
        {
            SlotHome.create( slot );
        }
        catch( AppException e )
        {
            // In a transaction of the caller, the failed statement may have aborted the transaction (PostgreSQL): nothing to recover
            Slot slotCreated = ( TransactionManager.getCurrentTransaction( AppointmentPlugin.getPlugin( ) ) == null )
                    ? SlotService.buildMapSlotsByIdFormAndDateRangeWithDateForKey( slot.getIdForm( ), slot.getStartingDateTime( ), slot.getEndingDateTime( ) )
                            .get( slot.getStartingDateTime( ) )
                    : null;
            if ( slotCreated == null )
            {
                throw e;
            }
            LOGGER.debug( "Slot of the form {} starting at {} created by another request", slot.getIdForm( ), slot.getStartingDateTime( ) );
            return slotCreated;
        }
        AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( SlotEvent.class, new TypeQualifier( EventAction.CREATE ) ), new SlotEvent( slot.getIdSlot( ) ) );
        return slot;
    }

    /**
     * 
     * Increment max capacity
     * 
     * @param nIdForm
     *            the Id form
     * @param nIncrementingValue
     *            the incrementing value
     * @param startindDateTime
     *            the starting date Time
     * @param endingDateTime
     *            the ending Date time
     * @param lace
     *            the lace
     */
    public static void incrementMaxCapacity( int nIdForm, int nIncrementingValue, LocalDateTime startindDateTime, LocalDateTime endingDateTime, boolean lace )
    {
        int index = 0;
        List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findListWeekDefinition( nIdForm );
        Map<WeekDefinition, ReservationRule> mapReservationRule = ReservationRuleService.findAllReservationRule( nIdForm, listWeekDefinition );
        List<Slot> listSlot = SlotService.buildListSlot( nIdForm, mapReservationRule, startindDateTime.toLocalDate( ), endingDateTime.toLocalDate( ) );
        listSlot = listSlot.stream( )
                .filter( slt -> slt.getEndingDateTime( ).isBefore( endingDateTime ) && slt.getEndingDateTime( ).isAfter( startindDateTime ) )
                .collect( Collectors.toList( ) );
        int nSkipped = 0;
        for ( Slot slot : listSlot )
        {
            if ( ( !lace || index % 2 == 0 ) && !incrementMaxCapacity( nIncrementingValue, slot ) )
            {
                nSkipped++;
            }
            index++;
        }
        if ( nSkipped > 0 )
        {
            LOGGER.warn( "The capacity of {} slot(s) of the form {} is not changed: they could not be created", nSkipped, nIdForm );
        }
    }

    /**
     * Incrementing max capacity, without guard (the slot may be overbooked)
     * 
     * @param nIncrementingValue
     *            the incrementing value
     * @param slot
     *            the slot
     * @return false if the slot does not exist and could not be created: nothing is changed
     */
    private static boolean incrementMaxCapacity( int nIncrementingValue, Slot slot )
    {
        Slot editSlot = ( slot.getIdSlot( ) == 0 ) ? createSlot( slot ) : slot;
        if ( editSlot == null )
        {
            return false;
        }
        int nIdSlot = editSlot.getIdSlot( );
        runUnderSlotLocks( Collections.singletonList( nIdSlot ), lNow -> {
            SlotHome.adjustCapacity( nIdSlot, nIncrementingValue, -1, 0, lNow );
            updateIsSpecific( nIdSlot );
            return null;
        } );
        fireSlotUpdated( nIdSlot );
        return true;
    }

    /**
     * Change the capacity of a slot by a delta, guarded: a capacity raised stays at most the ceiling, a capacity lowered keeps the places
     * booked and the places held (the slot must have as many free places as the places closed).
     *
     * @param nIdSlot
     *            the id of the slot
     * @param nDelta
     *            the delta
     * @param nCeiling
     *            the capacity the slot must not exceed when it is raised, negative for none
     * @return true if the capacity is changed, false if a guard failed
     */
    public static boolean adjustCapacity( int nIdSlot, int nDelta, int nCeiling )
    {
        return adjustCapacity( Collections.singletonList( nIdSlot ), nDelta, nCeiling );
    }

    /**
     * Change the capacity of slots by a delta, all or none, see {@link #adjustCapacity(int, int, int)}
     *
     * @param collIdSlot
     *            the ids of the slots
     * @param nDelta
     *            the delta
     * @param nCeiling
     *            the capacity the slots must not exceed when it is raised, negative for none
     * @return true if the capacity of every slot is changed, false (and nothing is changed) if a guard failed on one of them
     */
    public static boolean adjustCapacity( Collection<Integer> collIdSlot, int nDelta, int nCeiling )
    {
        Set<Integer> setIdSlot = new TreeSet<>( collIdSlot );
        if ( nDelta == 0 || setIdSlot.isEmpty( ) )
        {
            return true;
        }
        try
        {
            runUnderSlotLocks( setIdSlot, lNow -> {
                for ( Integer nIdSlot : setIdSlot )
                {
                    if ( !SlotHome.adjustCapacity( nIdSlot, nDelta, ( nDelta > 0 ) ? nCeiling : -1, ( nDelta < 0 ) ? -nDelta : 0, lNow ) )
                    {
                        throw new SlotFullException( "Capacity of the slot " + nIdSlot + " not changed by " + nDelta );
                    }
                    updateIsSpecific( nIdSlot );
                }
                return null;
            } );
        }
        catch( SlotFullException e )
        {
            LOGGER.debug( e.getMessage( ) );
            return false;
        }
        setIdSlot.forEach( SlotSafeService::fireSlotUpdated );
        return true;
    }

    /**
     * Update the specific flag of a slot after a change of its capacity
     *
     * @param nIdSlot
     *            the id of the slot
     */
    private static void updateIsSpecific( int nIdSlot )
    {
        Slot slot = SlotHome.findByPrimaryKey( nIdSlot );
        if ( slot != null )
        {
            boolean bIsSpecific = SlotService.isSpecificSlot( slot );
            if ( bIsSpecific != slot.getIsSpecific( ) )
            {
                slot.setIsSpecific( bIsSpecific );
                SlotHome.update( slot );
            }
        }
    }

    /**
     * Release the places of an appointment cancelled, deleted or moved out of a slot. The places taken decrease, the remaining places are
     * computed from the capacity of the slot (an overbooked slot stays overbooked).
     *
     * @param nIdSlot
     *            the id of the slot
     * @param nbPlaces
     *            the number of places
     * @return false if the slot does not exist
     */
    public static boolean releasePlaces( int nIdSlot, int nbPlaces )
    {
        return runUnderSlotLocks( Collections.singletonList( nIdSlot ), lNow -> SlotHome.releasePlaces( nIdSlot, nbPlaces ) );
    }

    /**
     * Tells that the places of an appointment are not counted on its slot. One line for each case: nothing else repairs the number of places
     *
     * @param nIdSlot
     *            the id of the slot
     * @param nIdAppointment
     *            the id of the appointment
     */
    static void warnPlacesNotUpdated( int nIdSlot, int nIdAppointment )
    {
        LOGGER.warn( "The places of the slot {} are not updated for the appointment {}: the slot does not exist", nIdSlot, nIdAppointment );
    }

    /**
     * Book places on a slot outside of a new appointment (a cancelled appointment reactivated)
     *
     * @param nIdSlot
     *            the id of the slot
     * @param nbPlaces
     *            the number of places
     * @param bOverbookingAllowed
     *            true to book even when the slot has no free place
     * @return true if the places are booked
     */
    public static boolean bookPlaces( int nIdSlot, int nbPlaces, boolean bOverbookingAllowed )
    {
        return runUnderSlotLocks( Collections.singletonList( nIdSlot ), lNow -> SlotHome.bookPlaces( nIdSlot, nbPlaces, bOverbookingAllowed, null, lNow ) );
    }

    /**
     * Hold the places of the slots of an appointment for a token while its form is filled in, under the locks of the slots. Each slot holds
     * its potential remaining places (remaining places minus the places held by the others), at most the max people per appointment; the
     * number of places offered to the appointment is updated as before the holds were stored in the database.
     *
     * @param appointmentDTO
     *            the appointment, with its slots; its max potential booked seats are updated
     * @param nMaxPeoplePerAppointment
     *            the max people per appointment
     * @param strToken
     *            the token of the session
     * @param strUserKey
     *            the key of the signed-in user, null for an anonymous visitor
     * @param strClientIp
     *            the address of the client
     * @param nMaxPlacesPerIp
     *            the cap of the places held by the anonymous visitors of the address, 0 for no cap
     * @param bReplace
     *            true to give back first every place held by the token and by the user (one appointment at a time), false to give back only
     *            the places the token holds on these slots
     * @return HELD, FULL when a slot has no potential remaining place (nothing held), NOT_HELD when the cap of the address is reached
     *         (nothing held)
     */
    public static HoldResult holdPlaces( AppointmentDTO appointmentDTO, int nMaxPeoplePerAppointment, String strToken, String strUserKey,
            String strClientIp, int nMaxPlacesPerIp, boolean bReplace )
    {
        List<Integer> listIdSlot = appointmentDTO.getSlot( ).stream( ).map( Slot::getIdSlot ).collect( Collectors.toList( ) );
        long lHoldMillis = AppPropertiesService.getPropertyInt( AppointmentUtilities.PROPERTY_DEFAULT_EXPIRED_TIME_EDIT_APPOINTMENT, DEFAULT_HOLD_MINUTES )
                * MILLIS_PER_MINUTE;
        return runUnderSlotLocks( listIdSlot, lNow -> {
            if ( bReplace )
            {
                SlotHoldHome.deleteByToken( strToken );
                if ( strUserKey != null )
                {
                    SlotHoldHome.deleteByUserKey( strUserKey );
                }
            }
            else
            {
                listIdSlot.forEach( nIdSlot -> SlotHoldHome.deleteByTokenAndIdSlot( strToken, nIdSlot ) );
            }
            int nOfferedSeats = appointmentDTO.getNbMaxPotentialBookedSeats( );
            for ( Integer nIdSlot : listIdSlot )
            {
                Slot slot = SlotHome.findByPrimaryKey( nIdSlot );
                if ( slot == null || slot.getNbPotentialRemainingPlaces( ) <= 0 )
                {
                    listIdSlot.forEach( nId -> SlotHoldHome.deleteByTokenAndIdSlot( strToken, nId ) );
                    appointmentDTO.setNbMaxPotentialBookedSeats( 0 );
                    return HoldResult.FULL;
                }
                int nbPlaces = Math.min( slot.getNbPotentialRemainingPlaces( ), nMaxPeoplePerAppointment );
                SlotHold slotHold = new SlotHold( );
                slotHold.setIdSlot( nIdSlot );
                slotHold.setNbPlaces( nbPlaces );
                slotHold.setToken( strToken );
                slotHold.setUserKey( strUserKey );
                slotHold.setClientIp( strClientIp );
                slotHold.setExpiresAt( lNow + lHoldMillis );
                SlotHoldHome.create( slotHold );
                nOfferedSeats = Math.min( nbPlaces + nOfferedSeats, nMaxPeoplePerAppointment );
            }
            if ( strUserKey == null && nMaxPlacesPerIp > 0 && SlotHoldHome.sumActivePlacesOfAnonymousClientIp( strClientIp, lNow ) > nMaxPlacesPerIp )
            {
                listIdSlot.forEach( nId -> SlotHoldHome.deleteByTokenAndIdSlot( strToken, nId ) );
                return HoldResult.NOT_HELD;
            }
            appointmentDTO.setNbMaxPotentialBookedSeats( nOfferedSeats );
            return HoldResult.HELD;
        } );
    }

    /**
     * Give back the places held by a token on slots
     *
     * @param strToken
     *            the token
     * @param collIdSlot
     *            the ids of the slots, null for all the slots
     */
    public static void releaseHold( String strToken, Collection<Integer> collIdSlot )
    {
        if ( strToken == null )
        {
            return;
        }
        if ( collIdSlot == null )
        {
            SlotHoldHome.deleteByToken( strToken );
        }
        else
        {
            collIdSlot.forEach( nIdSlot -> SlotHoldHome.deleteByTokenAndIdSlot( strToken, nIdSlot ) );
        }
    }

    /**
     * Delete the holds expired: idempotent, it may run on every instance
     *
     * @return the number of holds deleted
     */
    public static int purgeExpiredHolds( )
    {
        return SlotHoldHome.deleteExpired( System.currentTimeMillis( ) );
    }

    /**
     * Save an appointment: a new one, or the new slots of an appointment moved. The slots (former and new ones) are locked in the order of
     * their ids, the former places released and the new ones booked by guarded updates, the user, the appointment and its responses
     * saved and the places held by the session on the slots given back, in one transaction. The workflow runs after the commit, then the
     * events are fired.
     *
     * @param appointmentDTO
     *            the appointment
     * @param request
     *            the request, null outside of a request
     * @return the id of the appointment
     * @throws SlotFullException
     *             when a slot has not the places (nothing is saved)
     */
    public static int saveAppointment( AppointmentDTO appointmentDTO, HttpServletRequest request )
    {
        if ( appointmentDTO.getIsSaved( ) )
        {
            throw new AppointmentSavedException( "Appointment is already saved " );
        }
        boolean isReport = appointmentDTO.getIdAppointment( ) != 0;
        Locale locale = ( request != null ) ? LocaleService.getContextUserLocale( request ) : null;
        String strToken = ( request != null ) ? AppointmentUtilities.getHoldToken( request ) : null;
        Appointment oldAppointment = isReport ? AppointmentService.findAppointmentById( appointmentDTO.getIdAppointment( ) ) : null;
        if ( oldAppointment != null && oldAppointment.getIsCancelled( ) )
        {
            throw new SlotFullException( "The appointment " + appointmentDTO.getIdAppointment( ) + " is cancelled, it is not postponed" );
        }
        Set<Integer> setIdSlot = new LinkedHashSet<>( );
        appointmentDTO.getSlot( ).forEach( slot -> setIdSlot.add( slot.getIdSlot( ) ) );
        if ( oldAppointment != null )
        {
            oldAppointment.getListAppointmentSlot( ).forEach( apptSlot -> setIdSlot.add( apptSlot.getIdSlot( ) ) );
        }

        Appointment appointment;
        try
        {
            appointment = runUnderSlotLocks( setIdSlot, lNow -> saveAppointmentUnderLocks( appointmentDTO, request, strToken, lNow ) );
        }
        catch( SlotFullException e )
        {
            LOGGER.debug( "Appointment of the form {} not saved: {}", appointmentDTO.getIdForm( ), e.getMessage( ) );
            throw e;
        }
        appointmentDTO.setIdAppointment( appointment.getIdAppointment( ) );
        appointmentDTO.setIsSaved( true );
        appointmentDTO.setReference( appointment.getReference( ) );

        // After the commit: the workflow sees a saved appointment; when it fails, the appointment is kept
        try
        {
            processeActionWorkflow( appointment, request, locale, appointmentDTO.getIdForm( ), isReport );
        }
        catch( Exception e )
        {
            handleWorkflowFailure( appointment, appointmentDTO.getIdForm( ), isReport, e );
        }
        notifyListner( appointment, setIdSlot, isReport, locale );
        return appointment.getIdAppointment( );
    }

    /**
     * Handle the failure of the workflow run after the commit of an appointment: the appointment is kept (decision of 16/12/2026). When
     * the appointment has no workflow resource (the reflexive actions of the initial state failed, so getState rolled back the initial
     * state), the resource is created in the initial state, without running these actions again: the appointment stays visible to the
     * state filters, the daemons of the workflow and the indexers, and its actions stay available. One ERROR tells what is left to do by
     * hand; the fallback itself failing only logs a second ERROR.
     *
     * @param appointment
     *            the appointment saved
     * @param nIdForm
     *            the id of the form
     * @param bReport
     *            true for a postponement
     * @param cause
     *            the failure of the workflow
     */
    static void handleWorkflowFailure( Appointment appointment, int nIdForm, boolean bReport, Exception cause )
    {
        Form form = null;
        String strStateCreated = null;
        try
        {
            form = FormService.findFormLightByPrimaryKey( nIdForm );
            if ( form != null && form.getIdWorkflow( ) > 0 )
            {
                strStateCreated = createInitialResourceWorkflow( appointment.getIdAppointment( ), form.getIdForm( ), form.getIdWorkflow( ) );
            }
        }
        catch( Exception e )
        {
            LOGGER.error( "Initial workflow state of the appointment {} (form {}) not created after the failure of its workflow: {}",
                    appointment.getIdAppointment( ), nIdForm, RepeatedErrorLog.describe( e ), RepeatedErrorLog.withoutMessages( e ) );
        }
        int nIdWorkflow = ( form != null ) ? form.getIdWorkflow( ) : 0;
        if ( bReport )
        {
            LOGGER.error( "Workflow of the postponement of the appointment {} (form {}, workflow {}) failed after its saving: the "
                    + "postponement is kept, the postponement action is to be done by hand{}. Cause: {}", appointment.getIdAppointment( ),
                    nIdForm, nIdWorkflow,
                    ( strStateCreated != null ) ? "; the workflow resource was missing and is set to the initial state " + strStateCreated : "",
                    RepeatedErrorLog.describe( cause ), RepeatedErrorLog.withoutMessages( cause ) );
        }
        else
        {
            LOGGER.error( "Workflow of the appointment {} (form {}, workflow {}) failed after its saving: the appointment is kept, "
                    + "its workflow state is {}; the reflexive actions of the initial state were not run, to be done by hand. Cause: {}",
                    appointment.getIdAppointment( ), nIdForm, nIdWorkflow,
                    ( strStateCreated != null ) ? "set to the initial state " + strStateCreated : "the one already recorded (or none)",
                    RepeatedErrorLog.describe( cause ), RepeatedErrorLog.withoutMessages( cause ) );
        }
    }

    /**
     * Create the workflow resource of an appointment in the initial state of its workflow when it has none, in a transaction of its own,
     * without running the reflexive actions. The resource is read again just before its creation: an action processed meanwhile (which
     * creates it) is kept.
     *
     * @param nIdAppointment
     *            the id of the appointment
     * @param nIdForm
     *            the id of the form (external parent of the resource)
     * @param nIdWorkflow
     *            the id of the workflow
     * @return the name of the initial state created, null when nothing is created (resource already there, no initial state, workflow
     *         services not available)
     */
    static String createInitialResourceWorkflow( int nIdAppointment, int nIdForm, int nIdWorkflow )
    {
        Instance<IWorkflowService> workflowService = CDI.current( ).select( IWorkflowService.class,
                NamedLiteral.of( fr.paris.lutece.plugins.workflowcore.service.workflow.WorkflowService.BEAN_SERVICE ) );
        Instance<IResourceWorkflowService> resourceWorkflowService = CDI.current( ).select( IResourceWorkflowService.class,
                NamedLiteral.of( ResourceWorkflowService.BEAN_SERVICE ) );
        if ( !workflowService.isResolvable( ) || !resourceWorkflowService.isResolvable( ) )
        {
            return null;
        }
        TransactionManager.beginTransaction( null );
        try
        {
            String strState = null;
            if ( resourceWorkflowService.get( ).findByPrimaryKey( nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE, nIdWorkflow ) == null )
            {
                Workflow workflow = workflowService.get( ).findByPrimaryKey( nIdWorkflow );
                ResourceWorkflow resourceWorkflow = ( workflow != null )
                        ? workflowService.get( ).getInitialResourceWorkflow( nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE, workflow, nIdForm )
                        : null;
                if ( resourceWorkflow != null )
                {
                    resourceWorkflowService.get( ).create( resourceWorkflow );
                    strState = resourceWorkflow.getState( ).getName( ) + " (id " + resourceWorkflow.getState( ).getId( ) + ")";
                }
            }
            TransactionManager.commitTransaction( null );
            return strState;
        }
        catch( RuntimeException e )
        {
            TransactionManager.rollBack( null );
            throw e;
        }
    }

    /**
     * The transaction of {@link #saveAppointment(AppointmentDTO, HttpServletRequest)}, run under the locks of the slots
     *
     * @param appointmentDTO
     *            the appointment
     * @param request
     *            the request, null outside of a request
     * @param strToken
     *            the token of the session, whose holds are not counted and are given back, null for none
     * @param lNow
     *            the instant, in epoch milliseconds
     * @return the appointment saved
     */
    private static Appointment saveAppointmentUnderLocks( AppointmentDTO appointmentDTO, HttpServletRequest request, String strToken, long lNow )
    {
        boolean isReport = appointmentDTO.getIdAppointment( ) != 0;
        boolean bOverbookingAllowed = appointmentDTO.getOverbookingAllowed( );
        // Built again on each attempt: the appointment slots receive the id of the appointment created
        AppointmentService.buildListAppointmentSlot( appointmentDTO );
        appointmentDTO.setIsSurbooked( false );
        User user = appointmentDTO.getUser( );
        LocalDateTime oldStart = null;
        LocalDateTime newStart = null;
        if ( isReport )
        {
            // Read again under the locks: a concurrent cancellation or move is seen
            Appointment oldAppointment = AppointmentService.findAppointmentById( appointmentDTO.getIdAppointment( ) );
            if ( oldAppointment.getIsCancelled( ) )
            {
                throw new SlotFullException( "The appointment " + appointmentDTO.getIdAppointment( ) + " is cancelled, it is not postponed" );
            }
            for ( AppointmentSlot appointmentSlot : oldAppointment.getListAppointmentSlot( ) )
            {
                Slot slt = SlotService.findSlotById( appointmentSlot.getIdSlot( ) );
                if ( slt != null )
                {
                    oldStart = first( oldStart, slt.getStartingDateTime( ) );
                    oldAppointment.addSlot( slt );
                    SlotHome.releasePlaces( appointmentSlot.getIdSlot( ), appointmentSlot.getNbPlaces( ) );
                }
                else
                {
                    warnPlacesNotUpdated( appointmentSlot.getIdSlot( ), oldAppointment.getIdAppointment( ) );
                }
            }
            // The former appointment is given to the tasks of the workflow of the postponement
            if ( request != null )
            {
                request.setAttribute( AppointmentUtilities.OLD_APPOINTMENT_DTO, AppointmentUtilities.buildAppointmentDTO( oldAppointment ) );
            }
        }
        int nbSumRemainingPlaces = 0;
        for ( AppointmentSlot appSlot : appointmentDTO.getListAppointmentSlot( ) )
        {
            Slot slt = SlotService.findSlotById( appSlot.getIdSlot( ) );
            if ( slt == null || slt.getEndingDateTime( ).isBefore( LocalDateTime.now( ) ) )
            {
                throw new SlotFullException( "ERROR SLOT FULL, ID SLOT: " + appSlot.getIdSlot( ) );
            }
            newStart = first( newStart, slt.getStartingDateTime( ) );
            nbSumRemainingPlaces += slt.getNbRemainingPlaces( );
            if ( !SlotHome.bookPlaces( appSlot.getIdSlot( ), appSlot.getNbPlaces( ), bOverbookingAllowed, strToken, lNow ) )
            {
                throw new SlotFullException( "ERROR SLOT FULL, ID SLOT: " + appSlot.getIdSlot( ) );
            }
            if ( slt.getNbPlacesTaken( ) + appSlot.getNbPlaces( ) > slt.getMaxCapacity( ) )
            {
                appointmentDTO.setIsSurbooked( true );
            }
        }
        // this test is for form with the possibility of taking several appointments on the same slot
        if ( appointmentDTO.getNbBookedSeats( ) > nbSumRemainingPlaces && !bOverbookingAllowed )
        {
            throw new SlotFullException( "ERROR SLOT FULL" );
        }
        if ( !isReport )
        {
            user = UserService.saveUser( appointmentDTO );
        }
        Appointment appointment = AppointmentService.buildAndCreateAppointment( appointmentDTO, user );
        if ( isReport && !Objects.equals( oldStart, newStart ) )
        {
            // The last reminder was sent for the former date: the reminders of the new one are sent
            AppointmentHome.resetNotification( appointment.getIdAppointment( ) );
            appointment.setNotification( 0 );
        }
        if ( !isReport && CollectionUtils.isNotEmpty( appointmentDTO.getListResponse( ) ) )
        {
            for ( Response response : appointmentDTO.getListResponse( ) )
            {
                ResponseHome.create( response );
                AppointmentResponseService.insertAppointmentResponse( appointment.getIdAppointment( ), response.getIdResponse( ) );
            }
        }
        if ( strToken != null )
        {
            appointmentDTO.getListAppointmentSlot( ).forEach( apptSlot -> SlotHoldHome.deleteByTokenAndIdSlot( strToken, apptSlot.getIdSlot( ) ) );
        }
        appointmentDTO.setUser( user );
        return appointment;
    }

    /**
     * Give the first of two dates
     * 
     * @param first
     *            a date, null for none
     * @param second
     *            another date
     * @return the first of them
     */
    private static LocalDateTime first( LocalDateTime first, LocalDateTime second )
    {
        return first == null || second.isBefore( first ) ? second : first;
    }

    /**
     * notify Appointment/Slot Listner
     * 
     * @param appointment
     *            the appointment
     * @param listSlotUpdated
     *            the list slot updated to notify
     * @param isReport,
     *            true if it is a postponement of appointment
     * @param locale
     *            the locale
     */
    private static void notifyListner( Appointment appointment, Set<Integer> listSlotUpdated, boolean isReport, Locale locale )
    {

        for ( int idSlot : listSlotUpdated )
        {
            fireSlotUpdated( idSlot );
        }
        if ( isReport )
        {
            List<Integer> listIdSlot = appointment.getListAppointmentSlot( ).stream( ).map( AppointmentSlot::getIdSlot ).collect( Collectors.toList( ) );
            AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( AppointmentDateChangedEvent.class ), new AppointmentDateChangedEvent( appointment.getIdAppointment( ), listIdSlot, locale ) );
            if ( appointment.getIdActionReported( ) != 0 )
            {
                AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( AppointmentWorkflowActionEvent.class ), new AppointmentWorkflowActionEvent( appointment.getIdAppointment( ), appointment.getIdActionReported( ) ) );
            }

        }
        else
        {
            AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( AppointmentEvent.class, new TypeQualifier( EventAction.CREATE ) ), new AppointmentEvent( appointment.getIdAppointment( ) ) );
        }
    }

    /**
     * Fire the event of a slot updated
     *
     * @param nIdSlot
     *            the id of the slot
     */
    private static void fireSlotUpdated( int nIdSlot )
    {
        AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( SlotEvent.class, new TypeQualifier( EventAction.UPDATE ) ), new SlotEvent( nIdSlot ) );
    }

    /**
     * Process Action workflow
     * 
     * @param appointment
     *            the appointment
     * @param request
     *            the request
     * @param locale
     *            the locale
     * @param nIdFom
     *            the id appointment form
     * @param isReport
     *            true if it is a postponement of appointment
     */
    private static void processeActionWorkflow( Appointment appointment, HttpServletRequest request, Locale locale, int nIdFom, boolean isReport )
    {

        Form form = FormService.findFormLightByPrimaryKey( nIdFom );
        if ( form.getIdWorkflow( ) > 0 )
        {
            WorkflowService workflowService = CDI.current( ).select( WorkflowService.class ).get( );
            workflowService.getState( appointment.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE, form.getIdWorkflow( ),
                    form.getIdForm( ), locale );

            if ( isReport && appointment.getIdActionReported( ) != 0 )
            {
                AdminUser adminUser = ( request != null ) ? AdminUserService.getAdminUser( request ) : null;
                try
                {
                    workflowService.doProcessAction( appointment.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE,
                            appointment.getIdActionReported( ), form.getIdForm( ), request, locale, adminUser == null, adminUser );
                }
                catch( AppException e )
                {
                    if ( !( e.getCause( ) instanceof ResourceWorkflowLockedException ) )
                    {
                        throw e;
                    }

                    // Another action is in progress on the appointment: the postponement is saved, the action is not processed twice
                    LOGGER.warn( "Appointment {} (form {}, workflow {}): the postponement is saved, its workflow action {} was not run because another action was in "
                            + "progress on the appointment: check its state, the action is to be done by hand if needed", appointment.getIdAppointment( ),
                            form.getIdForm( ), form.getIdWorkflow( ), appointment.getIdActionReported( ) );
                }

            }
        }
    }

    /**
     * Update a slot in database and possibly all the slots after (if the ending hour has changed, all the next slots are impacted in case of the user decide to
     * shift the next slots)
     * 
     * @param slot
     *            the slot to update
     * @param bEndingTimeHasChanged
     *            true if the ending time has changed
     * @param previousEndingTime
     *            the previous ending time
     * @param bShifSlot
     *            true if the user has decided to shift the next slots
     */
    public static void updateSlot( Slot slot, boolean bEndingTimeHasChanged, LocalTime previousEndingTime, boolean bShifSlot )
    {

        slot.setIsSpecific( SlotService.isSpecificSlot( slot ) );
        if ( bEndingTimeHasChanged )
        {
            // If we don't want to shift the next slots
            if ( !bShifSlot )
            {
                updateSlotWithoutShift( slot );
            }
            else
            {
                // We want to shift the next slots at the end of the current
                // slot
                updateSlotWithShift( slot, previousEndingTime );
            }
            AppointmentEvents.fireAfterCommit( CDI.current( ).getBeanManager( ).getEvent( ).select( SlotEndingTimeChangedEvent.class ), new SlotEndingTimeChangedEvent( slot.getIdSlot( ), slot.getIdForm( ), slot.getEndingDateTime( ) ) );
        }
        else
        {
            // The ending time of the slot has not changed
            // If it's an update of an existing slot
            if ( slot.getIdSlot( ) != 0 )
            {
                updateRemainingPlaces( slot );
            }
            saveSlot( slot );
        }

    }

    /**
     * Update the current slot and don't shift the next slots
     * 
     * @param slot
     *            the current slot
     */
    private static void updateSlotWithoutShift( Slot slot )
    {
        List<Slot> listSlotToCreate = new ArrayList<>( );
        // Need to get all the slots that start before the new end of this slot, also the one that ends after it: the new end would overlap it
        List<Slot> listSlotToDelete = SlotService
                .findSlotsByIdFormAndDateRange( slot.getIdForm( ), slot.getStartingDateTime( ).plusMinutes( 1 ), slot.getDate( ).atTime( LocalTime.MAX ) )
                .stream( ).filter( slotToDelete -> slotToDelete.getStartingDateTime( ).isBefore( slot.getEndingDateTime( ) ) )
                .collect( Collectors.toList( ) );
        SlotService.deleteListSlots( listSlotToDelete );
        // Get the list of slot after the modified slot
        HashMap<LocalDateTime, Slot> mapNextSlot = SlotService.buildMapSlotsByIdFormAndDateRangeWithDateForKey( slot.getIdForm( ), slot.getEndingDateTime( ),
                slot.getDate( ).atTime( LocalTime.MAX ) );
        List<LocalDateTime> listStartingDateTimeNextSlot = new ArrayList<>( mapNextSlot.keySet( ) );
        // Get the next date time slot
        LocalDateTime nextStartingDateTime = null;
        if ( CollectionUtils.isNotEmpty( listStartingDateTimeNextSlot ) )
        {
            nextStartingDateTime = Utilities.getClosestDateTimeInFuture( listStartingDateTimeNextSlot, slot.getEndingDateTime( ) );
        }
        else
        {
            LocalDate dateOfSlot = slot.getDate( );
            ReservationRule reservationRule = ReservationRuleService.findReservationRuleByIdFormAndClosestToDateOfApply( slot.getIdForm( ), dateOfSlot );
            WorkingDay workingDay = WorkingDayService.getWorkingDayOfDayOfWeek( reservationRule.getListWorkingDay( ), dateOfSlot.getDayOfWeek( ) );
            // No slot after this one.
            // Need to compute between the end of this slot and the next
            // time slot
            if ( workingDay != null )
            {
                List<TimeSlot> nextTimeSlots = TimeSlotService.getNextTimeSlotsInAListOfTimeSlotAfterALocalTime( workingDay.getListTimeSlot( ),
                        slot.getEndingTime( ) );
                if ( CollectionUtils.isNotEmpty( nextTimeSlots ) )
                {
                    Optional<TimeSlot> optTimeSlot = nextTimeSlots.stream( ).min( ( t1, t2 ) -> t1.getStartingTime( ).compareTo( t2.getStartingTime( ) ) );
                    if ( optTimeSlot.isPresent( ) )
                    {
                        nextStartingDateTime = optTimeSlot.get( ).getStartingTime( ).atDate( dateOfSlot );
                    }
                }
            }
            else
            {
                // This is not a working day
                // Generated the new slots at the end of the modified
                // slot
                listSlotToCreate.addAll( generateListSlotToCreateAfterATime( slot.getEndingDateTime( ), slot.getIdForm( ) ) );
            }
        }
        // Need to create a slot between these two dateTime
        if ( nextStartingDateTime != null && !slot.getEndingDateTime( ).isEqual( nextStartingDateTime ) )
        {
            Slot slotToCreate = SlotService.buildSlot( slot.getIdForm( ), new Period( slot.getEndingDateTime( ), nextStartingDateTime ), slot.getMaxCapacity( ),
                    slot.getMaxCapacity( ), slot.getMaxCapacity( ), 0, Boolean.FALSE, Boolean.TRUE );
            listSlotToCreate.add( slotToCreate );
        }
        // If it's an update of an existing slot
        if ( slot.getIdSlot( ) != 0 )
        {
            updateRemainingPlaces( slot );
        }
        saveSlot( slot );
        createListSlot( listSlotToCreate );
    }

    /**
     * update the current slot and shift the next slots at the end of the current slot
     * 
     * @param slot
     *            the current slot
     * @param previousEndingTime
     *            the previous ending time of the current slot
     */
    private static void updateSlotWithShift( Slot slot, LocalTime previousEndingTime )
    {
        // We want to shift all the next slots
        LocalDate dateOfSlot = slot.getDate( );
        List<WeekDefinition> listWeekDefinition = WeekDefinitionService.findListWeekDefinition( slot.getIdForm( ) );
        Map<WeekDefinition, ReservationRule> mapReservationRule = ReservationRuleService.findAllReservationRule( slot.getIdForm( ), listWeekDefinition );

        // Build or get all the slots of the day
        List<Slot> listAllSlotsOfThisDayToBuildOrInDb = SlotService.buildListSlot( slot.getIdForm( ), mapReservationRule, dateOfSlot, dateOfSlot );
        // Remove the current slot and all the slot before it
        listAllSlotsOfThisDayToBuildOrInDb = listAllSlotsOfThisDayToBuildOrInDb.stream( )
                .filter( slotToKeep -> slotToKeep.getStartingDateTime( ).isAfter( slot.getStartingDateTime( ) ) ).collect( Collectors.toList( ) );
        // Need to delete all the slots until the new end of this slot
        List<Slot> listSlotToDelete = listAllSlotsOfThisDayToBuildOrInDb.stream( )
                .filter( slotToDelete -> slotToDelete.getStartingDateTime( ).isAfter( slot.getStartingDateTime( ) )
                        && !slotToDelete.getEndingDateTime( ).isAfter( slot.getEndingDateTime( ) ) && slotToDelete.getIdSlot( ) != 0 )
                .collect( Collectors.toList( ) );
        SlotService.deleteListSlots( listSlotToDelete );
        listAllSlotsOfThisDayToBuildOrInDb.removeAll( listSlotToDelete );
        // Need to find all the existing slots
        List<Slot> listExistingSlots = listAllSlotsOfThisDayToBuildOrInDb.stream( ).filter( existingSlot -> existingSlot.getIdSlot( ) != 0 )
                .collect( Collectors.toList( ) );
        // Remove them from the list of slot to build
        listAllSlotsOfThisDayToBuildOrInDb.removeAll( listExistingSlots );
        // Save this list
        createListSlot( listAllSlotsOfThisDayToBuildOrInDb );
        List<Slot> listSlotToShift = new ArrayList<>( );
        listSlotToShift.addAll( listExistingSlots );
        listSlotToShift.addAll( listAllSlotsOfThisDayToBuildOrInDb );
        // Need to order the list of slot to shift according to the shift
        // if the new ending time is before the previous ending time,
        // the list has to be ordered in chronological order ascending
        // and the first slot to shift is the closest to the current
        // slot
        // (because we have an integrity constraint for the slot, it
        // can't have the same starting or ending time as another slot
        listSlotToShift = listSlotToShift.stream( ).sorted( ( slot1, slot2 ) -> slot1.getStartingDateTime( ).compareTo( slot2.getStartingDateTime( ) ) )
                .collect( Collectors.toList( ) );
        boolean bNewEndingTimeIsAfterThePreviousTime = false;
        // Need to know the ending time of the day
        LocalDateTime endingDateTimeOfTheDay = null;
        ReservationRule reservationRule = ReservationRuleService.findReservationRuleByIdFormAndClosestToDateOfApply( slot.getIdForm( ), dateOfSlot );
        WorkingDay workingDay = WorkingDayService.getWorkingDayOfDayOfWeek( reservationRule.getListWorkingDay( ), dateOfSlot.getDayOfWeek( ) );
        LocalTime endingTimeOfTheDay;
        if ( workingDay != null )
        {
            endingTimeOfTheDay = WorkingDayService.getMaxEndingTimeOfAWorkingDay( workingDay );
        }
        else
        {
            endingTimeOfTheDay = WorkingDayService.getMaxEndingTimeOfAListOfWorkingDay( reservationRule.getListWorkingDay( ) );
        }
        endingDateTimeOfTheDay = endingTimeOfTheDay.atDate( dateOfSlot );
        long timeToAdd = 0;
        long timeToSubstract = 0;
        if ( previousEndingTime.isBefore( slot.getEndingTime( ) ) )
        {
            bNewEndingTimeIsAfterThePreviousTime = true;
            // Need to find the next available slot, to know how to
            // add to the starting time of the next slot to match
            // with the new end of the current slot
            if ( CollectionUtils.isNotEmpty( listSlotToShift ) )
            {
                Slot nextSlot = listSlotToShift.stream( ).min( ( s1, s2 ) -> s1.getStartingDateTime( ).compareTo( s2.getStartingDateTime( ) ) ).orElse( slot );
                if ( slot.getEndingDateTime( ).isAfter( nextSlot.getStartingDateTime( ) ) )
                {
                    timeToAdd = nextSlot.getStartingDateTime( ).until( slot.getEndingDateTime( ), ChronoUnit.MINUTES );
                }
                else
                {
                    timeToAdd = slot.getEndingDateTime( ).until( nextSlot.getStartingDateTime( ), ChronoUnit.MINUTES );
                }
                Collections.reverse( listSlotToShift );
            }
            else
            {
                timeToAdd = previousEndingTime.until( slot.getEndingTime( ), ChronoUnit.MINUTES );
            }
        }
        else
        {
            timeToSubstract = slot.getEndingTime( ).until( previousEndingTime, ChronoUnit.MINUTES );
        }
        // If it's an update of an existing slot
        if ( slot.getIdSlot( ) != 0 )
        {
            updateRemainingPlaces( slot );
        }
        saveSlot( slot );
        // Need to set the new starting and ending time of all the slots
        // to shift and update them
        for ( Slot slotToShift : listSlotToShift )
        {
            // If the new ending time is after the previous time
            if ( bNewEndingTimeIsAfterThePreviousTime )
            {
                // If the starting time + the time to add is before the
                // ending time of the day
                if ( slotToShift.getStartingDateTime( ).plus( timeToAdd, ChronoUnit.MINUTES ).isBefore( endingDateTimeOfTheDay ) )
                {
                    slotToShift.setStartingDateTime( slotToShift.getStartingDateTime( ).plus( timeToAdd, ChronoUnit.MINUTES ) );
                    // if the ending time is after the ending time of
                    // the day, we set the new ending time to the ending
                    // time of the day
                    if ( slotToShift.getEndingDateTime( ).plus( timeToAdd, ChronoUnit.MINUTES ).isAfter( endingDateTimeOfTheDay ) )
                    {
                        slotToShift.setEndingDateTime( endingDateTimeOfTheDay );
                    }
                    else
                    {
                        slotToShift.setEndingDateTime( slotToShift.getEndingDateTime( ).plus( timeToAdd, ChronoUnit.MINUTES ) );
                    }
                    slotToShift.setIsSpecific( SlotService.isSpecificSlot( slotToShift ) );
                    saveSlot( slotToShift );
                }
                else
                {
                    // Delete this slot (the slot can not be after the
                    // ending time of the day)
                    SlotService.deleteSlot( slotToShift );
                }
            }
            else
            {
                // The new ending time is before the previous ending
                // time
                slotToShift.setStartingDateTime( slotToShift.getStartingDateTime( ).minus( timeToSubstract, ChronoUnit.MINUTES ) );
                slotToShift.setEndingDateTime( slotToShift.getEndingDateTime( ).minus( timeToSubstract, ChronoUnit.MINUTES ) );
                slotToShift.setIsSpecific( SlotService.isSpecificSlot( slotToShift ) );
                saveSlot( slotToShift );
            }
        }
        if ( !bNewEndingTimeIsAfterThePreviousTime )
        {
            // If the slots have been shift earlier,
            // there is no slot(s) between the last slot created
            // and the ending time of the day, need to create it(them)
            List<Slot> listSlotsToAdd = generateListSlotToCreateAfterATime( endingDateTimeOfTheDay.minusMinutes( timeToSubstract ), slot.getIdForm( ) );
            createListSlot( listSlotsToAdd );
        }

    }

    /**
     * Generate the list of slot to create after a slot (taking into account the week definition and the rules to apply)
     * 
     * @param slot
     *            the slot
     * @return the list of next slots
     */
    private static List<Slot> generateListSlotToCreateAfterATime( LocalDateTime dateTimeToStartCreation, int nIdForm )
    {
        List<Slot> listSlotToCreate = new ArrayList<>( );
        LocalDate dateOfCreation = dateTimeToStartCreation.toLocalDate( );
        ReservationRule reservationRule = ReservationRuleService.findReservationRuleByIdFormAndClosestToDateOfApply( nIdForm, dateOfCreation );
        int nMaxCapacity = reservationRule.getMaxCapacityPerSlot( );

        WorkingDay workingDay = WorkingDayService.getWorkingDayOfDayOfWeek( reservationRule.getListWorkingDay( ), dateOfCreation.getDayOfWeek( ) );
        LocalTime endingTimeOfTheDay = null;
        List<TimeSlot> listTimeSlot = new ArrayList<>( );
        int nDurationSlot = reservationRule.getDurationAppointments( );
        if ( workingDay != null )
        {
            endingTimeOfTheDay = WorkingDayService.getMaxEndingTimeOfAWorkingDay( workingDay );
            listTimeSlot = TimeSlotService.findListTimeSlotByWorkingDay( workingDay.getIdWorkingDay( ) );
        }
        else
        {
            endingTimeOfTheDay = WorkingDayService.getMaxEndingTimeOfAListOfWorkingDay( reservationRule.getListWorkingDay( ) );
        }
        LocalDateTime endingDateTimeOfTheDay = endingTimeOfTheDay.atDate( dateOfCreation );
        LocalDateTime startingDateTime = dateTimeToStartCreation;
        LocalDateTime endingDateTime = startingDateTime.plusMinutes( nDurationSlot );
        while ( !endingDateTime.isAfter( endingDateTimeOfTheDay ) )
        {
            Slot slotToCreate = SlotService.buildSlot( nIdForm, new Period( startingDateTime, endingDateTime ), nMaxCapacity, nMaxCapacity, nMaxCapacity, 0,
                    Boolean.FALSE, Boolean.TRUE );
            slotToCreate.setIsSpecific( SlotService.isSpecificSlot( slotToCreate, workingDay, listTimeSlot, nMaxCapacity ) );
            startingDateTime = endingDateTime;
            endingDateTime = startingDateTime.plusMinutes( nDurationSlot );
            listSlotToCreate.add( slotToCreate );
        }
        if ( startingDateTime.isBefore( endingDateTimeOfTheDay ) && endingDateTime.isAfter( endingDateTimeOfTheDay ) )
        {
            Slot slotToCreate = SlotService.buildSlot( nIdForm, new Period( startingDateTime, endingDateTimeOfTheDay ), nMaxCapacity, nMaxCapacity,
                    nMaxCapacity, 0, Boolean.FALSE, Boolean.TRUE );
            slotToCreate.setIsSpecific( SlotService.isSpecificSlot( slotToCreate, workingDay, listTimeSlot, nMaxCapacity ) );
            listSlotToCreate.add( slotToCreate );
        }
        return listSlotToCreate;
    }

    /**
     * Compute the places of a slot whose capacity is changed, from the slot in the database: the in-memory values only, the database is
     * changed by the update of the slot, relative to its own values
     * 
     * @param slot
     *            the slot to update
     */
    public static void updateRemainingPlaces( Slot slot )
    {
        Slot oldSlot = SlotHome.findByPrimaryKey( slot.getIdSlot( ) );
        if ( oldSlot == null )
        {
            return;
        }
        int nDelta = slot.getMaxCapacity( ) - oldSlot.getMaxCapacity( );
        slot.setNbRemainingPlaces( oldSlot.getNbRemainingPlaces( ) + nDelta );
        slot.setNbPotentialRemainingPlaces( oldSlot.getNbPotentialRemainingPlaces( ) + nDelta );
        slot.setNbPlacestaken( oldSlot.getNbPlacesTaken( ) );
    }

    /**
     * Save a slot in database
     * 
     * @param slot
     *            the slot to save
     * @return the slot saved
     */
    public static Slot saveSlot( Slot slot )
    {
        Slot slotSaved = null;
        if ( slot.getIdSlot( ) == 0 )
        {
            slotSaved = createSlot( slot );
        }
        else
        {
            slotSaved = updateSlot( slot );
        }
        return slotSaved;
    }

    /**
     * Update a slot: its dates, opening, specific flag and capacity, under its lock. The places taken are not written; the remaining places
     * change with the capacity.
     * 
     * @param slot
     *            the slot updated
     * @return the slot
     */
    public static Slot updateSlot( Slot slot )
    {
        runUnderSlotLocks( Collections.singletonList( slot.getIdSlot( ) ), lNow -> SlotHome.update( slot ) );
        fireSlotUpdated( slot.getIdSlot( ) );
        return slot;
    }

    /**
     * Create in database the slots given
     * 
     * @param listSlotToCreate
     *            the list of slots to create in database
     */
    private static void createListSlot( List<Slot> listSlotToCreate )
    {
        if ( CollectionUtils.isNotEmpty( listSlotToCreate ) )
        {
            for ( Slot slotTemp : listSlotToCreate )
            {
                createSlot( slotTemp );
            }
        }
    }
}
