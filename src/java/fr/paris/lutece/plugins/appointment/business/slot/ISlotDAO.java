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
package fr.paris.lutece.plugins.appointment.business.slot;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import fr.paris.lutece.portal.service.plugin.Plugin;

/**
 * Slot DAO Interface
 * 
 * @author Laurent Payen
 *
 */
public interface ISlotDAO
{
    /**
     * Insert a new record in the table
     * 
     * @param slot
     *            instance of the Slot object to insert
     * @param plugin
     *            the plugin
     */
    void insert( Slot slot, Plugin plugin );

    /**
     * Update the record in the table: dates, opening, specific flag and capacity. The places taken are not written; the remaining places
     * change by the difference between the capacity given and the capacity in the table, in the same statement.
     * 
     * @param slot
     *            the reference of the Slot
     * @param plugin
     *            the plugin
     */
    void update( Slot slot, Plugin plugin );

    /**
     * Delete a appointment from the table
     * 
     * @param nIdSlot
     *            identifier of the Slot to delete
     * @param plugin
     *            the plugin
     */
    void delete( int nIdSlot, Plugin plugin );

    /**
     * Delete a appointment from the table
     * 
     * @param nIdForm
     *            identifier of the form
     * @param plugin
     *            the plugin
     */
    public void deleteByIdForm( int nIdForm, Plugin plugin );

    /**
     * Load the data from the table
     * 
     * @param nIdSlot
     *            the identifier of the Slot
     * @param plugin
     *            the plugin
     * @return the instance of the Slot
     */
    Slot select( int nIdSlot, Plugin plugin );

    /**
     * Returns all the slot for the date range
     * 
     * @param nIdForm
     *            the Form Id
     * @param startingDateTime
     *            the starting date
     * @param endingDateTime
     *            the ending date
     * @param plugin
     *            the plugin
     * @return a list of slots whose dates are included in the given period
     */
    List<Slot> findByIdFormAndDateRange( int nIdForm, LocalDateTime startingDateTime, LocalDateTime endingDateTime, Plugin plugin );

    /**
     * Returns all the slot containing an appointment for the date range
     * 
     * @param nIdForm
     *            the Form Id
     * @param startingDateTime
     *            the starting date
     * @param endingDateTime
     *            the ending date
     * @param plugin
     *            the plugin
     * @return a list of slots whose dates are included in the given period and is containing an appointment
     */
    List<Slot> findSlotWithAppointmentByDateRange( int nIdForm, LocalDateTime startingDateTime, LocalDateTime endingDateTime, Plugin plugin );

    /**
     * Returns all the specific slot for the form
     * 
     * @param nIdForm
     *            the Form Id
     * @param plugin
     *            the plugin
     * @return a list of specific slots
     */
    List<Slot> findIsSpecificByIdForm( int nIdForm, Plugin plugin );

    /**
     * Returns all the slots of a form
     * 
     * @param nIdForm
     *            the form id
     * @param plugin
     *            the plugin
     * @return a list of all the slots of the form
     */
    List<Slot> findByIdForm( int nIdForm, Plugin plugin );

    /**
     * Returns all the open slots for the given date range
     * 
     * @param nIdForm
     *            the Form Id
     * @param startingDateTime
     *            the starting date
     * @param endingDateTime
     *            the ending date
     * @param plugin
     *            the plugin
     * @return a list of open slots whose dates are included in the given period
     */
    List<Slot> findOpenSlotsByIdFormAndDateRange( int nIdForm, LocalDateTime startingDateTime, LocalDateTime endingDateTime, Plugin plugin );

    /**
     * Returns all the open slots
     * 
     * @param nIdForm
     *            the Form Id
     * @param plugin
     *            the plugin
     * @return a list of open slots
     */
    List<Slot> findOpenSlotsByIdForm( int nIdForm, Plugin plugin );

    /**
     * Return the slot with the max date
     * 
     * @param nIdForm
     *            the form id
     * @param plugin
     *            the plugin
     * @return the slot
     */
    Slot findSlotWithMaxDate( int nIdForm, Plugin plugin );

    /**
     * Returns all the slots of a form
     * 
     * @param nIdAppointment
     *            the appointment id
     * @param plugin
     *            the plugin
     * @return a list of all the slots of the form
     */
    List<Slot> findByIdAppointment( int nIdAppointment, Plugin plugin );

    /**
     * Book places on a slot: the remaining places decrease, the places taken increase. Unless the overbooking is allowed, the update is
     * guarded: the remaining places minus the places held by the other tokens must cover the booking.
     *
     * @param nIdSlot
     *            the id of the slot
     * @param nbPlaces
     *            the number of places
     * @param bOverbookingAllowed
     *            true to book without guard
     * @param strToken
     *            the token whose holds are not counted (the session that books), null for none
     * @param lNow
     *            the instant after which a hold still counts, in epoch milliseconds
     * @param plugin
     *            the plugin
     * @return 1 if the places are booked, 0 if the guard failed
     */
    int bookPlaces( int nIdSlot, int nbPlaces, boolean bOverbookingAllowed, String strToken, long lNow, Plugin plugin );

    /**
     * Release places of a slot (appointment cancelled, deleted or moved): the places taken decrease and the remaining places are computed
     * from the capacity
     *
     * @param nIdSlot
     *            the id of the slot
     * @param nbPlaces
     *            the number of places
     * @param plugin
     *            the plugin
     * @return the number of rows updated
     */
    int releasePlaces( int nIdSlot, int nbPlaces, Plugin plugin );

    /**
     * Change the capacity of a slot by a delta, the remaining places with it
     *
     * @param nIdSlot
     *            the id of the slot
     * @param nDelta
     *            the delta
     * @param nCeiling
     *            the capacity the slot must not exceed, negative for none
     * @param nMinFreePlaces
     *            the free places (remaining places minus the places held) the slot must have, 0 for no guard
     * @param lNow
     *            the instant after which a hold still counts, in epoch milliseconds
     * @param plugin
     *            the plugin
     * @return 1 if the capacity is changed, 0 if a guard failed
     */
    int adjustCapacity( int nIdSlot, int nDelta, int nCeiling, int nMinFreePlaces, long lNow, Plugin plugin );

    /**
     * Lock rows of slots until the end of the current transaction, in the order of their ids
     *
     * @param listIdSlot
     *            the ids of the slots, sorted
     * @param plugin
     *            the plugin
     */
    void lockSlots( List<Integer> listIdSlot, Plugin plugin );

    /**
     * Return the specific slot dates from the form
     * 
     * @param nIdForm
     *            the id Form
     * @param plugin
     *            the plugin
     * @return list of date
     */
    List<LocalDate> findSpecificSlotDates( int nIdForm, Plugin plugin );

}
