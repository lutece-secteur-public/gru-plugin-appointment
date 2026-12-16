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

import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import fr.paris.lutece.portal.service.plugin.Plugin;
import fr.paris.lutece.util.sql.DAOUtil;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * This class provides Data Access methods for Slot objects.
 * <p>
 * The potential remaining places of a slot are computed when the slot is read: its remaining places minus the places still held on it
 * (table appointment_slot_hold, holds whose end is after the instant passed as the first parameter of every select). The column
 * nb_potential_remaining_places is written at the creation of the slot only and is not read any more.
 * </p>
 * <p>
 * The counters of a slot (nb_remaining_places, nb_places_taken, max_capacity) are only changed by relative updates: a booking or a
 * release of places, a change of capacity. A guarded update returns the number of rows it changed, 0 when its guard failed. The caller
 * locks the slots first ({@link #lockSlots(List, Plugin)}) in a transaction, so that the guards read the holds committed by the others.
 * </p>
 */
@ApplicationScoped
public class SlotDAO implements ISlotDAO
{

    private static final String SQL_QUERY_INSERT = "INSERT INTO appointment_slot (starting_date_time, ending_date_time, is_open, is_specific, max_capacity, nb_remaining_places, nb_potential_remaining_places, nb_places_taken, id_form) VALUES ( ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    // nb_remaining_places first: MySQL evaluates the assignments from left to right, it must read the former max_capacity
    private static final String SQL_QUERY_UPDATE = "UPDATE appointment_slot SET nb_remaining_places = nb_remaining_places + ? - max_capacity, starting_date_time = ?, ending_date_time = ?, is_open = ?, is_specific = ?, max_capacity = ?, id_form = ? WHERE id_slot = ?";
    private static final String SQL_QUERY_BOOK_PLACES = "UPDATE appointment_slot SET nb_remaining_places = nb_remaining_places - ?, nb_places_taken = nb_places_taken + ? WHERE id_slot = ?";
    private static final String SQL_QUERY_GUARD_FREE_PLACES = " AND nb_remaining_places - COALESCE( ( SELECT SUM( sh.nb_places ) FROM appointment_slot_hold sh WHERE sh.id_slot = ? AND sh.expires_at > ? AND sh.token <> ? ), 0 ) >= ?";
    // nb_remaining_places first: MySQL evaluates the assignments from left to right, it must read the former nb_places_taken
    private static final String SQL_QUERY_RELEASE_PLACES = "UPDATE appointment_slot SET nb_remaining_places = max_capacity - nb_places_taken + ?, nb_places_taken = nb_places_taken - ? WHERE id_slot = ?";
    private static final String SQL_QUERY_ADJUST_CAPACITY = "UPDATE appointment_slot SET nb_remaining_places = nb_remaining_places + ?, max_capacity = max_capacity + ? WHERE id_slot = ?";
    private static final String SQL_QUERY_GUARD_CEILING = " AND max_capacity + ? <= ?";
    private static final String SQL_QUERY_LOCK_SLOTS = "SELECT id_slot FROM appointment_slot WHERE id_slot IN ( ";
    private static final String SQL_QUERY_LOCK_SLOTS_END = " ) ORDER BY id_slot FOR UPDATE";
    private static final String SQL_QUERY_DELETE = "DELETE FROM appointment_slot WHERE id_slot = ?";
    private static final String SQL_QUERY_DELETE_BY_ID_FORM = "DELETE FROM appointment_slot WHERE id_form = ?";
    private static final String SQL_QUERY_SELECT_COLUMNS = "SELECT slot.id_slot, slot.starting_date_time, slot.ending_date_time, slot.is_open, slot.is_specific, slot.max_capacity, slot.nb_remaining_places, slot.nb_remaining_places - COALESCE( slot_hold.nb_held, 0 ), slot.nb_places_taken, slot.id_form ";
    private static final String SQL_FROM_APPOINTMENT_SLOT = "FROM appointment_slot slot LEFT JOIN ( SELECT id_slot, SUM( nb_places ) AS nb_held FROM appointment_slot_hold WHERE expires_at > ? GROUP BY id_slot ) slot_hold ON slot_hold.id_slot = slot.id_slot ";
    private static final String SQL_SELECT_FROM = SQL_QUERY_SELECT_COLUMNS + SQL_FROM_APPOINTMENT_SLOT;
    private static final String SQL_QUERY_SELECT = SQL_SELECT_FROM + " WHERE slot.id_slot = ?";
    private static final String SQL_QUERY_SELECT_BY_ID_FORM = SQL_SELECT_FROM + " WHERE slot.id_form = ?";
    private static final String SQL_QUERY_SELECT_BY_ID_FORM_AND_IS_SPECIFIC = SQL_QUERY_SELECT_BY_ID_FORM + " AND slot.is_specific = 1";
    private static final String SQL_QUERY_SELECT_BY_ID_FORM_AND_DATE_RANGE = SQL_SELECT_FROM
            + " WHERE slot.id_form = ? AND slot.starting_date_time >= ? AND slot.ending_date_time <= ?";
    private static final String SQL_QUERY_SELECT_OPEN_SLOTS_BY_ID_FORM_AND_DATE_RANGE = SQL_SELECT_FROM
            + " WHERE slot.id_form = ? AND slot.starting_date_time >= ? AND slot.ending_date_time <= ? AND slot.is_open = 1";
    private static final String SQL_QUERY_SELECT_OPEN_SLOTS_BY_ID_FORM = SQL_SELECT_FROM + " WHERE slot.id_form = ? AND slot.is_open = 1";
    private static final String SQL_QUERY_SELECT_SLOT_WITH_MAX_DATE = SQL_SELECT_FROM + " WHERE slot.id_form = ? ORDER BY slot.starting_date_time DESC LIMIT 1";
    private static final String SQL_QUERY_SELECT_BY_ID_APPOINTMENT = SQL_SELECT_FROM
            + " INNER JOIN appointment_appointment_slot appt_slot ON (slot.id_slot = appt_slot.id_slot) "
            + " INNER JOIN appointment_appointment appt ON (appt_slot.id_appointment = appt.id_appointment ) WHERE appt.id_appointment = ?";
    private static final String SQL_QUERY_SELECT_SLOT_WITH_APPOINTMNT_BY_ID_FORM_AND_DATE_RANGE = SQL_SELECT_FROM
            + " WHERE slot.id_form = ? AND slot.starting_date_time >= ? AND slot.ending_date_time <= ? AND EXISTS ( SELECT appt_slot.id_slot FROM appointment_appointment_slot appt_slot WHERE appt_slot.id_slot = slot.id_slot )";
    private static final String SQL_QUERY_SELECT_SPECIFIC_DATE_SLOT = "SELECT distinct DATE( starting_date_time) as date_value from appointment_slot where is_specific = 1 and id_form = ? ";

    /**
     * {@inheritDoc}
     */
    @Override
    public void insert( Slot slot, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_INSERT, Statement.RETURN_GENERATED_KEYS, plugin ) )
        {
            int nIndex = 1;
            daoUtil.setTimestamp( nIndex++, slot.getStartingTimestampDate( ) );
            daoUtil.setTimestamp( nIndex++, slot.getEndingTimestampDate( ) );
            daoUtil.setBoolean( nIndex++, slot.getIsOpen( ) );
            daoUtil.setBoolean( nIndex++, slot.getIsSpecific( ) );
            daoUtil.setInt( nIndex++, slot.getMaxCapacity( ) );
            daoUtil.setInt( nIndex++, slot.getNbRemainingPlaces( ) );
            daoUtil.setInt( nIndex++, slot.getNbRemainingPlaces( ) );
            daoUtil.setInt( nIndex++, slot.getNbPlacesTaken( ) );
            daoUtil.setInt( nIndex, slot.getIdForm( ) );
            daoUtil.executeUpdate( );
            if ( daoUtil.nextGeneratedKey( ) )
            {
                slot.setIdSlot( daoUtil.getGeneratedKeyInt( 1 ) );
            }
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void update( Slot slot, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_UPDATE, plugin ) )
        {
            int nIndex = 1;
            daoUtil.setInt( nIndex++, slot.getMaxCapacity( ) );
            daoUtil.setTimestamp( nIndex++, slot.getStartingTimestampDate( ) );
            daoUtil.setTimestamp( nIndex++, slot.getEndingTimestampDate( ) );
            daoUtil.setBoolean( nIndex++, slot.getIsOpen( ) );
            daoUtil.setBoolean( nIndex++, slot.getIsSpecific( ) );
            daoUtil.setInt( nIndex++, slot.getMaxCapacity( ) );
            daoUtil.setInt( nIndex++, slot.getIdForm( ) );
            daoUtil.setInt( nIndex, slot.getIdSlot( ) );
            daoUtil.executeUpdate( );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int bookPlaces( int nIdSlot, int nbPlaces, boolean bOverbookingAllowed, String strToken, long lNow, Plugin plugin )
    {
        String strQuery = bOverbookingAllowed ? SQL_QUERY_BOOK_PLACES : ( SQL_QUERY_BOOK_PLACES + SQL_QUERY_GUARD_FREE_PLACES );
        try ( DAOUtil daoUtil = new DAOUtil( strQuery, plugin ) )
        {
            int nIndex = 1;
            daoUtil.setInt( nIndex++, nbPlaces );
            daoUtil.setInt( nIndex++, nbPlaces );
            daoUtil.setInt( nIndex++, nIdSlot );
            if ( !bOverbookingAllowed )
            {
                daoUtil.setInt( nIndex++, nIdSlot );
                daoUtil.setLong( nIndex++, lNow );
                daoUtil.setString( nIndex++, ( strToken != null ) ? strToken : "" );
                daoUtil.setInt( nIndex, nbPlaces );
            }
            daoUtil.executeUpdate( );
            return daoUtil.getReturnedRowCount( );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int releasePlaces( int nIdSlot, int nbPlaces, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_RELEASE_PLACES, plugin ) )
        {
            daoUtil.setInt( 1, nbPlaces );
            daoUtil.setInt( 2, nbPlaces );
            daoUtil.setInt( 3, nIdSlot );
            daoUtil.executeUpdate( );
            return daoUtil.getReturnedRowCount( );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int adjustCapacity( int nIdSlot, int nDelta, int nCeiling, int nMinFreePlaces, long lNow, Plugin plugin )
    {
        StringBuilder sbQuery = new StringBuilder( SQL_QUERY_ADJUST_CAPACITY );
        if ( nCeiling >= 0 )
        {
            sbQuery.append( SQL_QUERY_GUARD_CEILING );
        }
        if ( nMinFreePlaces > 0 )
        {
            sbQuery.append( SQL_QUERY_GUARD_FREE_PLACES );
        }
        try ( DAOUtil daoUtil = new DAOUtil( sbQuery.toString( ), plugin ) )
        {
            int nIndex = 1;
            daoUtil.setInt( nIndex++, nDelta );
            daoUtil.setInt( nIndex++, nDelta );
            daoUtil.setInt( nIndex++, nIdSlot );
            if ( nCeiling >= 0 )
            {
                daoUtil.setInt( nIndex++, nDelta );
                daoUtil.setInt( nIndex++, nCeiling );
            }
            if ( nMinFreePlaces > 0 )
            {
                daoUtil.setInt( nIndex++, nIdSlot );
                daoUtil.setLong( nIndex++, lNow );
                daoUtil.setString( nIndex++, "" );
                daoUtil.setInt( nIndex, nMinFreePlaces );
            }
            daoUtil.executeUpdate( );
            return daoUtil.getReturnedRowCount( );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void lockSlots( List<Integer> listIdSlot, Plugin plugin )
    {
        if ( listIdSlot.isEmpty( ) )
        {
            return;
        }
        String strQuery = SQL_QUERY_LOCK_SLOTS + String.join( ", ", Collections.nCopies( listIdSlot.size( ), "?" ) ) + SQL_QUERY_LOCK_SLOTS_END;
        try ( DAOUtil daoUtil = new DAOUtil( strQuery, plugin ) )
        {
            int nIndex = 1;
            for ( Integer nIdSlot : listIdSlot )
            {
                daoUtil.setInt( nIndex++, nIdSlot );
            }
            daoUtil.executeQuery( );
            while ( daoUtil.next( ) )
            {
                // the rows are locked by the execution of the query, until the end of the transaction
            }
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void delete( int nIdSlot, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_DELETE, plugin ) )
        {
            daoUtil.setInt( 1, nIdSlot );
            daoUtil.executeUpdate( );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void deleteByIdForm( int nIdForm, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_DELETE_BY_ID_FORM, plugin ) )
        {
            daoUtil.setInt( 1, nIdForm );
            daoUtil.executeUpdate( );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Slot select( int nIdSlot, Plugin plugin )
    {
        List<Slot> listSlot = selectSlots( SQL_QUERY_SELECT, plugin, nIdSlot );
        return listSlot.isEmpty( ) ? null : listSlot.get( 0 );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Slot> findByIdFormAndDateRange( int nIdForm, LocalDateTime startingDateTime, LocalDateTime endingDateTime, Plugin plugin )
    {
        return selectSlots( SQL_QUERY_SELECT_BY_ID_FORM_AND_DATE_RANGE, plugin, nIdForm, Timestamp.valueOf( startingDateTime ),
                Timestamp.valueOf( endingDateTime ) );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Slot> findSlotWithAppointmentByDateRange( int nIdForm, LocalDateTime startingDateTime, LocalDateTime endingDateTime, Plugin plugin )
    {
        return selectSlots( SQL_QUERY_SELECT_SLOT_WITH_APPOINTMNT_BY_ID_FORM_AND_DATE_RANGE, plugin, nIdForm, Timestamp.valueOf( startingDateTime ),
                Timestamp.valueOf( endingDateTime ) );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Slot> findIsSpecificByIdForm( int nIdForm, Plugin plugin )
    {
        return selectSlots( SQL_QUERY_SELECT_BY_ID_FORM_AND_IS_SPECIFIC, plugin, nIdForm );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Slot> findByIdForm( int nIdForm, Plugin plugin )
    {
        return selectSlots( SQL_QUERY_SELECT_BY_ID_FORM, plugin, nIdForm );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Slot> findOpenSlotsByIdFormAndDateRange( int nIdForm, LocalDateTime startingDateTime, LocalDateTime endingDateTime, Plugin plugin )
    {
        return selectSlots( SQL_QUERY_SELECT_OPEN_SLOTS_BY_ID_FORM_AND_DATE_RANGE, plugin, nIdForm, Timestamp.valueOf( startingDateTime ),
                Timestamp.valueOf( endingDateTime ) );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Slot> findOpenSlotsByIdForm( int nIdForm, Plugin plugin )
    {
        return selectSlots( SQL_QUERY_SELECT_OPEN_SLOTS_BY_ID_FORM, plugin, nIdForm );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Slot> findByIdAppointment( int nIdAppointment, Plugin plugin )
    {
        return selectSlots( SQL_QUERY_SELECT_BY_ID_APPOINTMENT, plugin, nIdAppointment );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Slot findSlotWithMaxDate( int nIdForm, Plugin plugin )
    {
        List<Slot> listSlot = selectSlots( SQL_QUERY_SELECT_SLOT_WITH_MAX_DATE, plugin, nIdForm );
        return listSlot.isEmpty( ) ? null : listSlot.get( 0 );
    }

    /**
     * Select slots: the first parameter of the query is the instant after which a hold still counts, the next ones are given
     *
     * @param strQuery
     *            the query
     * @param plugin
     *            the plugin
     * @param parameters
     *            the parameters of the query after the instant (Integer or Timestamp)
     * @return the slots
     */
    private List<Slot> selectSlots( String strQuery, Plugin plugin, Object... parameters )
    {
        List<Slot> listSlot = new ArrayList<>( );
        try ( DAOUtil daoUtil = new DAOUtil( strQuery, plugin ) )
        {
            int nIndex = 1;
            daoUtil.setLong( nIndex++, System.currentTimeMillis( ) );
            for ( Object parameter : parameters )
            {
                if ( parameter instanceof Timestamp )
                {
                    daoUtil.setTimestamp( nIndex++, (Timestamp) parameter );
                }
                else
                {
                    daoUtil.setInt( nIndex++, (Integer) parameter );
                }
            }
            daoUtil.executeQuery( );
            while ( daoUtil.next( ) )
            {
                listSlot.add( buildSlot( daoUtil ) );
            }
        }
        return listSlot;
    }

    /**
     * Build a Slot business object from the resultset
     *
     * @param daoUtil
     *            the prepare statement util object
     * @return a new Slot with all its attributes assigned
     */
    private Slot buildSlot( DAOUtil daoUtil )
    {
        int nIndex = 1;
        Slot slot = new Slot( );
        slot.setIdSlot( daoUtil.getInt( nIndex++ ) );
        slot.setStartingTimeStampDate( daoUtil.getTimestamp( nIndex++ ) );
        slot.setEndingTimeStampDate( daoUtil.getTimestamp( nIndex++ ) );
        slot.setIsOpen( daoUtil.getBoolean( nIndex++ ) );
        slot.setIsSpecific( daoUtil.getBoolean( nIndex++ ) );
        slot.setMaxCapacity( daoUtil.getInt( nIndex++ ) );
        slot.setNbRemainingPlaces( daoUtil.getInt( nIndex++ ) );
        slot.setNbPotentialRemainingPlaces( daoUtil.getInt( nIndex++ ) );
        slot.setNbPlacestaken( daoUtil.getInt( nIndex++ ) );
        slot.setIdForm( daoUtil.getInt( nIndex ) );

        return slot;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<LocalDate> findSpecificSlotDates( int nIdForm, Plugin plugin )
    {
        List<LocalDate> listDate = new ArrayList<>( );
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SELECT_SPECIFIC_DATE_SLOT, plugin ) )
        {
            daoUtil.setInt( 1, nIdForm );
            daoUtil.executeQuery( );
            while ( daoUtil.next( ) )
            {
                listDate.add( daoUtil.getDate( 1 ).toLocalDate( ) );
            }
        }
        return listDate;
    }
}
