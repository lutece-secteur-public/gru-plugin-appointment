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
package fr.paris.lutece.plugins.appointment.business.appointment;

import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHome;
import fr.paris.lutece.plugins.appointment.business.user.User;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentFilterDTO;
import fr.paris.lutece.portal.service.plugin.Plugin;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import fr.paris.lutece.util.sql.DAOUtil;
import jakarta.enterprise.context.ApplicationScoped;
import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * This class provides Data Access methods for Appointment objects
 *
 * @author Laurent Payen
 *
 */
@ApplicationScoped
public class AppointmentDAO implements IAppointmentDAO
{
    private static final Logger LOGGER = LogManager.getLogger( );

    private static final String SQL_QUERY_INSERT = "INSERT INTO appointment_appointment (reference, nb_places, is_cancelled, id_action_cancelled, id_action_reported, notification, id_admin_user, admin_access_code_create, id_user, date_appointment_create, is_surbooked) VALUES ( ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_QUERY_UPDATE = "UPDATE appointment_appointment SET reference = ?, nb_places = ?, is_cancelled = ?, id_action_cancelled = ?, id_action_reported = ?, notification = ?, id_admin_user = ?, admin_access_code_create = ?, id_user = ?, date_appointment_create = ? WHERE id_appointment = ?";
    private static final String SQL_QUERY_UPDATE_NOTIFICATION = "UPDATE appointment_appointment SET notification = ? WHERE id_appointment = ? AND notification = ? AND is_cancelled = ?";
    private static final String SQL_QUERY_RESET_NOTIFICATION = "UPDATE appointment_appointment SET notification = ? WHERE id_appointment = ?";
    private static final String SQL_QUERY_UPDATE_CANCEL_AND_REPORT_ACTIONS = "UPDATE appointment_appointment SET id_action_cancelled = ?, id_action_reported = ? WHERE id_appointment = ?";
    private static final String SQL_QUERY_UPDATE_CANCEL_ACTION = "UPDATE appointment_appointment SET id_action_cancelled = ? WHERE id_appointment = ? AND ( id_action_cancelled IS NULL OR id_action_cancelled <> ? )";
    private static final String SQL_QUERY_UPDATE_ADMIN_USER = "UPDATE appointment_appointment SET id_admin_user = ? WHERE id_appointment = ? AND ( id_admin_user IS NULL OR id_admin_user <> ? )";
    private static final String SQL_QUERY_DELETE = "DELETE FROM appointment_appointment WHERE id_appointment = ?";
    private static final String SQL_QUERY_SELECT_COLUMNS = "SELECT appointment.id_appointment, appointment.reference, appointment.nb_places, appointment.is_cancelled, appointment.id_action_cancelled, appointment.id_action_reported, appointment.notification, appointment.id_admin_user, appointment.admin_access_code_create, appointment.id_user, appointment.date_appointment_create ";
    private static final String SQL_QUERY_SELECT = SQL_QUERY_SELECT_COLUMNS + "FROM appointment_appointment appointment WHERE id_appointment = ?";
    private static final String SQL_QUERY_SELECT_BY_ID_USER = SQL_QUERY_SELECT_COLUMNS + "FROM appointment_appointment appointment WHERE id_user = ?";
    private static final String SQL_QUERY_SELECT_BY_GUID_USER = SQL_QUERY_SELECT_COLUMNS
            + "FROM appointment_appointment appointment join appointment_user usr on (usr.id_user = appointment.id_user and usr.guid = ?)";
    private static final String SQL_QUERY_SELECT_BY_ID_SLOT = SQL_QUERY_SELECT_COLUMNS
            + ",appt_slot.nb_places FROM appointment_appointment appointment INNER JOIN appointment_appointment_slot appt_slot on ( appt_slot.id_appointment = appointment.id_appointment and appt_slot.id_slot= ? )";
    private static final String SQL_QUERY_SELECT_BY_REFERENCE = SQL_QUERY_SELECT_COLUMNS + "FROM appointment_appointment appointment WHERE reference = ?";

    private static final String SQL_QUERY_SELECT_DISTINCT_COLUMNS = "SELECT DISTINCT appointment.id_appointment, appointment.reference, appointment.nb_places, appointment.is_cancelled, appointment.id_action_cancelled, appointment.id_action_reported, appointment.notification, appointment.id_admin_user, appointment.admin_access_code_create, appointment.id_user, appointment.date_appointment_create FROM appointment_appointment appointment";
    private static final String SQL_QUERY_SELECT_BY_ID_FORM = SQL_QUERY_SELECT_DISTINCT_COLUMNS
            + " INNER JOIN appointment_appointment_slot appt_slot on(appt_slot.id_appointment = appointment.id_appointment) INNER JOIN appointment_slot slot ON (appt_slot.id_slot = slot.id_slot) WHERE slot.id_form = ?";
    private static final String SQL_QUERY_SELECT_BY_FILTER = "SELECT "
            + " app.id_appointment, app.reference, app.nb_places, app.is_cancelled, app.id_action_cancelled, app.id_action_reported, app.notification, app.id_admin_user, app.admin_access_code_create, app.id_user, app.date_appointment_create, "
            + " usr.id_user, usr.guid, usr.first_name, usr.last_name, usr.email, usr.phone_number, "
            + " slot.id_slot, slot.starting_date_time, slot.ending_date_time, slot.is_open, slot.is_specific, slot.max_capacity, slot.nb_remaining_places, slot.nb_remaining_places, slot.nb_places_taken, slot.id_form "
            + " FROM appointment_appointment app " + "INNER JOIN appointment_user usr ON app.id_user = usr.id_user "
            + " INNER JOIN appointment_appointment_slot app_slot ON app.id_appointment = app_slot.id_appointment"
            + " INNER JOIN appointment_slot slot ON app_slot.id_slot = slot.id_slot WHERE id_form != 0";
    private static final String SQL_QUERY_SELECT_IDS_BY_FILTER = "SELECT "
            + " app.id_appointment"
            + " FROM appointment_appointment app " + "INNER JOIN appointment_user usr ON app.id_user = usr.id_user "
            + " INNER JOIN appointment_appointment_slot app_slot ON app.id_appointment = app_slot.id_appointment"
            + " INNER JOIN appointment_slot slot ON app_slot.id_slot = slot.id_slot WHERE id_form != 0";

    private static final String SQL_QUERY_INSERT_APPT_SLT = "INSERT INTO appointment_appointment_slot (id_appointment, id_slot, nb_places) VALUES ( ?, ?, ?)";
    private static final String SQL_QUERY_DELETE_APPT_SLT = "DELETE FROM appointment_appointment_slot WHERE id_appointment = ?";
    private static final String SQL_QUERY_SELECT_APPT_SLT = "SELECT id_appointment, id_slot, nb_places FROM appointment_appointment_slot where id_appointment = ?";

    private static final String SQL_QUERY_SELECT_BY_LIST_ID_SLOT = SQL_QUERY_SELECT_COLUMNS
            + ",appt_slot.nb_places FROM appointment_appointment appointment INNER JOIN appointment_appointment_slot appt_slot on ( appt_slot.id_appointment = appointment.id_appointment ) where appt_slot.id_slot IN(";

    private static final String SQL_QUERY_SELECT_BY_EMAIL_AND_CATEGORY = " Select app.id_appointment, app.reference, app.nb_places, app.is_cancelled, app.id_action_cancelled, app.id_action_reported, app.notification, app.id_admin_user, app.admin_access_code_create, app.id_user, app.date_appointment_create,  "
            + "usr.id_user, usr.guid, usr.first_name, usr.last_name, usr.email, usr.phone_number, "
            + "slot.id_slot, slot.starting_date_time, slot.ending_date_time, slot.is_open, slot.is_specific, slot.max_capacity, slot.nb_remaining_places, slot.nb_remaining_places, slot.nb_places_taken, slot.id_form "
            + "from appointment_appointment app JOIN appointment_appointment_slot appSlot ON app.id_appointment = appSlot.id_appointment "
            + "JOIN appointment_user usr ON usr.id_user = app.id_user and usr.email = ? " + "JOIN appointment_slot slot ON slot.id_slot = appSlot.id_slot "
            + "JOIN appointment_form form ON form.id_form = slot.id_form "
            + "JOIN appointment_category cat on cat.id_category = form.id_category and cat.id_category = ? ";

    private static final String SQL_QUERY_SELECT_ID = "SELECT id_appointment FROM appointment_appointment ";
    private static final String SQL_FILTER_FIRST_NAME = "UPPER(usr.first_name) LIKE ?";
    private static final String SQL_FILTER_LAST_NAME = "UPPER(usr.last_name) LIKE ?";
    private static final String SQL_FILTER_EMAIL = "UPPER(usr.email) LIKE ?";
    private static final String SQL_FILTER_EMAIL_EXACT = "UPPER(usr.email) = ?";
    private static final String SQL_FILTER_PHONE_NUMBER = "UPPER(usr.phone_number) LIKE ?";
    private static final String SQL_FILTER_ID_FORM = "slot.id_form = ?";
    private static final String SQL_FILTER_GUID = "usr.guid = ?";
    private static final String SQL_FILTER_STATUS = "app.is_cancelled = ?";
    private static final String SQL_QUERY_COUNT_UPCOMING_BY_ID_ADMIN_USER = "SELECT COUNT(DISTINCT app.id_appointment) FROM appointment_appointment app"
            + " INNER JOIN appointment_appointment_slot app_slot ON app.id_appointment = app_slot.id_appointment"
            + " INNER JOIN appointment_slot slot ON app_slot.id_slot = slot.id_slot"
            + " WHERE app.id_admin_user = ? AND app.is_cancelled = 0 AND slot.ending_date_time >= ?";
    private static final String SQL_FILTER_DATE_APPOINTMENT_MIN = "slot.starting_date_time >= ?";
    private static final String SQL_FILTER_DATE_APPOINTMENT_MAX = "slot.starting_date_time < ?";
    private static final String SQL_FILTER_ID_LIST_START = "app.id_appointment IN ( ";
    private static final String SQL_FILTER_ID_LIST_END = " ) ";

    private static final String SQL_SORT_USER_LAST_NAME = "usr.last_name";
    private static final String SQL_SORT_USER_FIRST_NAME = "usr.first_name";
    private static final String SQL_SORT_USER_EMAIL = "usr.email";
    private static final String SQL_SORT_USER_PHONE_NUMBER = "usr.phone_number";
    private static final String SQL_SORT_APP_NB_PLACES = "app.nb_places";
    private static final String SQL_SORT_SLOT_STARTING_DATE_TIME = "slot.starting_date_time";
    private static final String SQL_SORT_APP_ID_ADMIN_USER = "app.id_admin_user";
    private static final String SQL_SORT_APP_IS_CANCELLED = "app.is_cancelled";
    private static final String SQL_SORT_APP_DATE_CREATE = "app.date_appointment_create";
    private static final String SQL_SORT_ASC = " ASC ";
    private static final String SQL_SORT_DESC = " DESC ";

    private static final String CONSTANT_AND = " AND ";
    private static final String CONSTANT_PERCENT = "%";
    private static final String CONSTANT_ORDER_BY = " ORDER BY ";
    // One row per appointment: an appointment spans one or several slots. The sort column is aggregated (first slot
    // ascending, last slot descending), a column that is not selected being refused with DISTINCT by PostgreSQL, HSQLDB
    // and MySQL (ONLY_FULL_GROUP_BY); the id breaks the ties
    private static final String SQL_GROUP_BY_ID_APPOINTMENT = " GROUP BY app.id_appointment";
    private static final String SQL_SORT_MIN = " MIN( ";
    private static final String SQL_SORT_MAX = " MAX( ";
    private static final String SQL_SORT_AGGREGATE_END = " )";
    private static final String SQL_SORT_THEN_BY_ID_APPOINTMENT = ", app.id_appointment";

    private static final String LAST_NAME = "last_name";
    private static final String FIRST_NAME = "first_name";
    private static final String EMAIL = "email";
    private static final String PHONE_NUMBER = "phone_number";
    private static final String NB_BOOKED_SEATS = "nbBookedSeats";
    private static final String DATE_APPOINTMENT = "date_appointment";
    private static final String ADMIN = "admin";
    private static final String STATUS = "status";
    private static final String DATE_APPOINTMENT_TAKEN = "date_appointment_taken";


    @Override
    public void insert( Appointment appointment, Plugin plugin )
    {
        appointment.setDateAppointmentTaken( LocalDateTime.now( ) );

        try ( DAOUtil daoUtil = buildDaoUtil( SQL_QUERY_INSERT, appointment, plugin, true ) )
        {
            daoUtil.executeUpdate( );
            if ( daoUtil.nextGeneratedKey( ) )
            {
                appointment.setIdAppointment( daoUtil.getGeneratedKeyInt( 1 ) );
            }

        }
        for ( AppointmentSlot apptSlot : appointment.getListAppointmentSlot( ) )
        {

            apptSlot.setIdAppointment( appointment.getIdAppointment( ) );
            insertAppointmentSlot( apptSlot, plugin );
        }
    }

    private List<AppointmentSlot> selectAppointmentSlot( int nIdAppointment, Plugin plugin )
    {
        List<AppointmentSlot> listAppointmentSlot = new ArrayList<>( );
        AppointmentSlot appointmentSlot = null;
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SELECT_APPT_SLT, plugin ) )
        {
            daoUtil.setInt( 1, nIdAppointment );
            daoUtil.executeQuery( );
            while ( daoUtil.next( ) )
            {
                appointmentSlot = new AppointmentSlot( );
                appointmentSlot.setIdAppointment( daoUtil.getInt( 1 ) );
                appointmentSlot.setIdSlot( daoUtil.getInt( 2 ) );
                appointmentSlot.setNbPlaces( daoUtil.getInt( 3 ) );

                listAppointmentSlot.add( appointmentSlot );
            }
        }
        return listAppointmentSlot;
    }

    private void insertAppointmentSlot( AppointmentSlot apptSlot, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_INSERT_APPT_SLT, plugin ) )
        {
            daoUtil.setInt( 1, apptSlot.getIdAppointment( ) );
            daoUtil.setInt( 2, apptSlot.getIdSlot( ) );
            daoUtil.setInt( 3, apptSlot.getNbPlaces( ) );

            daoUtil.executeUpdate( );
        }
    }

    private void deleteAppointmentSlot( int nIdAppointment, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_DELETE_APPT_SLT, plugin ) )
        {
            daoUtil.setInt( 1, nIdAppointment );
            daoUtil.executeUpdate( );
        }
    }

    @Override
    public void update( Appointment appointment, Plugin plugin )
    {
        try ( DAOUtil daoUtil = buildDaoUtil( SQL_QUERY_UPDATE, appointment, plugin, false ) )
        {
            daoUtil.executeUpdate( );
        }
    }

    @Override
    public void updateAppointmentDate( Appointment appointment, Plugin plugin )
    {

        if ( appointment.getListAppointmentSlot( ) != null && !appointment.getListAppointmentSlot( ).isEmpty( ) )
        {
            deleteAppointmentSlot( appointment.getIdAppointment( ), plugin );
            for ( AppointmentSlot apptSlot : appointment.getListAppointmentSlot( ) )
            {
                insertAppointmentSlot( apptSlot, plugin );
            }
        }
    }

    @Override
    public int updateNotification( int nIdAppointment, int nOldNotification, int nNewNotification, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_UPDATE_NOTIFICATION, plugin ) )
        {
            daoUtil.setInt( 1, nNewNotification );
            daoUtil.setInt( 2, nIdAppointment );
            daoUtil.setInt( 3, nOldNotification );
            daoUtil.setBoolean( 4, false );
            daoUtil.executeUpdate( );
            return daoUtil.getReturnedRowCount( );
        }
    }

    @Override
    public void resetNotification( int nIdAppointment, Plugin plugin )
    {
        executeUpdate( SQL_QUERY_RESET_NOTIFICATION, plugin, 0, nIdAppointment );
    }

    @Override
    public void updateCancelAndReportActions( int nIdAppointment, int nIdActionCancelled, int nIdActionReported, Plugin plugin )
    {
        executeUpdate( SQL_QUERY_UPDATE_CANCEL_AND_REPORT_ACTIONS, plugin, nIdActionCancelled, nIdActionReported, nIdAppointment );
    }

    @Override
    public int updateCancelAction( int nIdAppointment, int nIdActionCancelled, Plugin plugin )
    {
        return executeUpdate( SQL_QUERY_UPDATE_CANCEL_ACTION, plugin, nIdActionCancelled, nIdAppointment, nIdActionCancelled );
    }

    @Override
    public int updateAdminUser( int nIdAppointment, int nIdAdminUser, Plugin plugin )
    {
        return executeUpdate( SQL_QUERY_UPDATE_ADMIN_USER, plugin, nIdAdminUser, nIdAppointment, nIdAdminUser );
    }

    /**
     * Execute an update whose parameters are all integers
     * 
     * @param strQuery
     *            the query
     * @param plugin
     *            the plugin
     * @param values
     *            the values of the parameters, in their order
     * @return the number of rows updated
     */
    private static int executeUpdate( String strQuery, Plugin plugin, int... values )
    {
        try ( DAOUtil daoUtil = new DAOUtil( strQuery, plugin ) )
        {
            for ( int i = 0; i < values.length; i++ )
            {
                daoUtil.setInt( i + 1, values [i] );
            }
            daoUtil.executeUpdate( );
            return daoUtil.getReturnedRowCount( );
        }
    }

    @Override
    public void delete( int nIdAppointment, Plugin plugin )
    {
        deleteAppointmentSlot( nIdAppointment, plugin );
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_DELETE, plugin ) )
        {
            daoUtil.setInt( 1, nIdAppointment );
            daoUtil.executeUpdate( );
        }
    }

    @Override
    public Appointment select( int nIdAppointment, Plugin plugin )
    {
        Appointment appointment = null;
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SELECT, plugin ) )
        {
            daoUtil.setInt( 1, nIdAppointment );
            daoUtil.executeQuery( );
            if ( daoUtil.next( ) )
            {
                appointment = buildAppointment( daoUtil );
            }
        }
        if ( appointment != null )
        {

            appointment.setListAppointmentSlot( selectAppointmentSlot( nIdAppointment, plugin ) );
        }
        return appointment;
    }

    @Override
    public List<Appointment> findByIdUser( int nIdUser, Plugin plugin )
    {
        List<Appointment> listAppointment = new ArrayList<>( );
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SELECT_BY_ID_USER, plugin ) )
        {
            daoUtil.setInt( 1, nIdUser );
            daoUtil.executeQuery( );
            while ( daoUtil.next( ) )
            {
                Appointment appt = buildAppointment( daoUtil );
                appt.setListAppointmentSlot( selectAppointmentSlot( appt.getIdAppointment( ), plugin ) );

                listAppointment.add( appt );
            }
        }
        return listAppointment;
    }

    @Override
    public List<Appointment> findByGuidUser( String strGuidUser, Plugin plugin )
    {
        List<Appointment> listAppointment = new ArrayList<>( );
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SELECT_BY_GUID_USER, plugin ) )
        {
            daoUtil.setString( 1, strGuidUser );
            daoUtil.executeQuery( );
            while ( daoUtil.next( ) )
            {
                Appointment appt = buildAppointment( daoUtil );
                appt.setListAppointmentSlot( selectAppointmentSlot( appt.getIdAppointment( ), plugin ) );

                listAppointment.add( appt );
            }
        }
        return listAppointment;
    }

    @Override
    public List<Appointment> findByIdSlot( int nIdSlot, Plugin plugin )
    {
        List<Appointment> listAppointment = new ArrayList<>( );
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SELECT_BY_ID_SLOT, plugin ) )
        {
            daoUtil.setInt( 1, nIdSlot );
            daoUtil.executeQuery( );
            while ( daoUtil.next( ) )
            {
                Appointment appointment = buildAppointment( daoUtil );
                appointment.setListAppointmentSlot( selectAppointmentSlot( appointment.getIdAppointment( ), plugin ) );
                listAppointment.add( appointment );
            }
        }
        return listAppointment;
    }

    @Override
    public List<Appointment> findByListIdSlot( List<Integer> listIdSlot, Plugin plugin )
    {
        List<Appointment> list = new ArrayList<>( );

        if ( CollectionUtils.isEmpty( listIdSlot ) )
        {

            return list;
        }
        String query = SQL_QUERY_SELECT_BY_LIST_ID_SLOT + listIdSlot.stream( ).distinct( ).map( i -> "?" ).collect( Collectors.joining( "," ) ) + " )";

        try ( DAOUtil daoUtil = new DAOUtil( query, plugin ) )
        {
            for ( int i = 0; i < listIdSlot.size( ); i++ )
            {
                daoUtil.setInt( i + 1, listIdSlot.get( i ) );
            }
            daoUtil.executeQuery( );

            while ( daoUtil.next( ) )
            {
                Appointment appointment = buildAppointment( daoUtil );
                if ( list.stream( ).noneMatch( appt -> appt.getIdAppointment( ) == appointment.getIdAppointment( ) ) )
                {

                    appointment.setListAppointmentSlot( selectAppointmentSlot( appointment.getIdAppointment( ), plugin ) );
                    list.add( appointment );
                }
            }
        }
        return list;
    }

    @Override
    public Appointment findByReference( String strReference, Plugin plugin )
    {
        Appointment appointment = null;
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SELECT_BY_REFERENCE, plugin ) )
        {
            daoUtil.setString( 1, strReference );
            daoUtil.executeQuery( );
            if ( daoUtil.next( ) )
            {
                appointment = buildAppointment( daoUtil );
                appointment.setListAppointmentSlot( selectAppointmentSlot( appointment.getIdAppointment( ), plugin ) );
            }
        }
        return appointment;
    }

    @Override
    public List<Appointment> findByFilter( AppointmentFilterDTO appointmentFilter, Plugin plugin )
    {
        Map<Integer, Appointment> mapAppointment = new HashMap<>( );
        boolean isFirst = true;
        try ( DAOUtil daoUtil = new DAOUtil( getSqlQueryFromFilter( appointmentFilter, SQL_QUERY_SELECT_BY_FILTER ), plugin ) )
        {
            addFilterParametersToDAOUtil( appointmentFilter, daoUtil );
            daoUtil.executeQuery( );

            while ( daoUtil.next( ) )
            {
                Appointment appt = buildAppointment( daoUtil );

                Slot slot = builSlot( daoUtil, 18 );
                User user = buildUser( daoUtil, 12 );

                if ( isFirst || daoUtil.isLast( ) )
                {

                    appt.setSlot( SlotHome.findByIdAppointment( appt.getIdAppointment( ) ) );

                }
                else
                {

                    appt.addSlot( slot );
                }
                appt.setUser( user );

                Appointment apptAdded = mapAppointment.get( appt.getIdAppointment( ) );
                if ( apptAdded == null )
                {
                    mapAppointment.put( appt.getIdAppointment( ), appt );
                }
                else
                {
                    apptAdded.addSlot( slot );
                }

                isFirst = false;
            }

        }
        return new ArrayList<>( mapAppointment.values( ) );
    }

    @Override
    public List<Integer> findIdsByFilter( AppointmentFilterDTO appointmentFilter, Plugin plugin )
    {
        List<Integer> list = new ArrayList<>( );

        String sqlQueryFromFilter = getSqlQueryFromFilter(appointmentFilter, SQL_QUERY_SELECT_IDS_BY_FILTER);
        String sqlQuery = getOrderQuery( appointmentFilter, sqlQueryFromFilter );
        try (DAOUtil daoUtil = new DAOUtil(sqlQuery, plugin ) )
        {
            addFilterParametersToDAOUtil( appointmentFilter, daoUtil );
            daoUtil.executeQuery( );


                while ( daoUtil.next( ) )
                {
                    list.add( daoUtil.getInt( 1 ) );
                }


        }
        return list;
    }

    @Override
    public List<Appointment> findByCategoryAndMail( int nIdCategory, String mail, Plugin plugin )
    {
        Map<Integer, Appointment> mapAppointment = new HashMap<>( );
        boolean isFirst = true;
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SELECT_BY_EMAIL_AND_CATEGORY, plugin ) )
        {
            daoUtil.setString( 1, mail );
            daoUtil.setInt( 2, nIdCategory );
            daoUtil.executeQuery( );

            while ( daoUtil.next( ) )
            {
                Appointment appt = buildAppointment( daoUtil );

                Slot slot = builSlot( daoUtil, 18 );
                User user = buildUser( daoUtil, 12 );

                if ( isFirst || daoUtil.isLast( ) )
                {

                    appt.setSlot( SlotHome.findByIdAppointment( appt.getIdAppointment( ) ) );

                }
                else
                {

                    appt.addSlot( slot );
                }
                appt.setUser( user );

                Appointment apptAdded = mapAppointment.get( appt.getIdAppointment( ) );
                if ( apptAdded == null )
                {
                    mapAppointment.put( appt.getIdAppointment( ), appt );
                }
                else
                {
                    apptAdded.addSlot( slot );
                }

                isFirst = false;
            }

        }
        return new ArrayList<>( mapAppointment.values( ) );
    }

    /**
     * Add all the filters to the daoUtil
     *
     * @param appointmentFilter
     *            the filter
     * @param daoUtil
     *            the daoutil
     */
    /**
     * Parse an hour of the period of a filter (HH:mm, or HH:mm:ss)
     * 
     * @param strTime
     *            the hour
     * @return the hour, or null if it is empty or malformed
     */
    private static LocalTime parseTimeOfSearch( String strTime )
    {
        if ( StringUtils.isBlank( strTime ) )
        {
            return null;
        }
        try
        {
            return LocalTime.parse( strTime.trim( ) );
        }
        catch( DateTimeParseException e )
        {
            LOGGER.debug( "Malformed hour ignored in the appointment filter" );
            return null;
        }
    }

    private void addFilterParametersToDAOUtil( AppointmentFilterDTO appointmentFilter, DAOUtil daoUtil )
    {
        int nIndex = 0;
        if ( appointmentFilter.getIdForm( ) != 0 )
        {
            daoUtil.setInt( ++nIndex, appointmentFilter.getIdForm( ) );
        }
        if ( appointmentFilter.getFirstName( ) != null )
        {
            daoUtil.setString( ++nIndex, CONSTANT_PERCENT + appointmentFilter.getFirstName( ).toUpperCase( ) + CONSTANT_PERCENT );
        }
        if ( appointmentFilter.getLastName( ) != null )
        {
            daoUtil.setString( ++nIndex, CONSTANT_PERCENT + appointmentFilter.getLastName( ).toUpperCase( ) + CONSTANT_PERCENT );
        }
        if ( appointmentFilter.getEmail( ) != null )
        {
            if ( appointmentFilter.isExactEmail( ) )
            {
                daoUtil.setString( ++nIndex, appointmentFilter.getEmail( ).toUpperCase( ) );
            }
            else
            {
                daoUtil.setString( ++nIndex, CONSTANT_PERCENT + appointmentFilter.getEmail( ).toUpperCase( ) + CONSTANT_PERCENT );
            }
        }
        if ( StringUtils.isNotEmpty( appointmentFilter.getPhoneNumber( ) ) )
        {
            daoUtil.setString( ++nIndex, CONSTANT_PERCENT + appointmentFilter.getPhoneNumber( ).toUpperCase( ) + CONSTANT_PERCENT );
        }
        if ( appointmentFilter.getGuid( ) != null )
        {
            daoUtil.setString( ++nIndex, appointmentFilter.getGuid( ) );
        }
        if ( appointmentFilter.getStatus( ) != -1 )
        {
            daoUtil.setInt( ++nIndex, appointmentFilter.getStatus( ) );
        }
        if ( appointmentFilter.getStartingDateOfSearch( ) != null )
        {
            Timestamp startingTimestamp;
            // A malformed hour (kept in the session filter of the back office) is ignored
            LocalTime startingTime = parseTimeOfSearch( appointmentFilter.getStartingTimeOfSearch( ) );
            if ( startingTime != null )
            {
                startingTimestamp = Timestamp.valueOf( appointmentFilter.getStartingDateOfSearch( ).toLocalDate( ).atTime( startingTime ) );
            }
            else
            {
                startingTimestamp = Timestamp.valueOf( appointmentFilter.getStartingDateOfSearch( ).toLocalDate( ).atStartOfDay( ) );
            }
            daoUtil.setTimestamp( ++nIndex, startingTimestamp );
        }
        if ( appointmentFilter.getEndingDateOfSearch( ) != null )
        {
            Timestamp endingTimestamp;
            LocalTime endingTime = parseTimeOfSearch( appointmentFilter.getEndingTimeOfSearch( ) );
            if ( endingTime != null )
            {
                endingTimestamp = Timestamp.valueOf( appointmentFilter.getEndingDateOfSearch( ).toLocalDate( ).atTime( endingTime ) );
            }
            else
            {
                endingTimestamp = Timestamp.valueOf( appointmentFilter.getEndingDateOfSearch( ).toLocalDate( ).atTime( LocalTime.MAX ) );
            }
            daoUtil.setTimestamp( ++nIndex, endingTimestamp );
        }
        List<Integer> listId = appointmentFilter.getListIdAppointment( );
        for ( Integer id : listId )
        {
            daoUtil.setInt( ++nIndex, id );
        }
    }

    /**
     * Build the sql query with the elements of the filter
     *
     * @param appointmentFilter
     *            the filter
     * @return the query
     */
    private String getSqlQueryFromFilter( AppointmentFilterDTO appointmentFilter, String strQuery )
    {
        StringBuilder sbSql = new StringBuilder( strQuery );

        if ( appointmentFilter.getIdForm( ) != 0 )
        {
            sbSql.append( CONSTANT_AND );
            sbSql.append( SQL_FILTER_ID_FORM );
        }
        if ( appointmentFilter.getFirstName( ) != null )
        {
            sbSql.append( CONSTANT_AND );
            sbSql.append( SQL_FILTER_FIRST_NAME );
        }
        if ( appointmentFilter.getLastName( ) != null )
        {
            sbSql.append( CONSTANT_AND );
            sbSql.append( SQL_FILTER_LAST_NAME );
        }
        if ( appointmentFilter.getEmail( ) != null )
        {
            sbSql.append( CONSTANT_AND );
            sbSql.append( appointmentFilter.isExactEmail( ) ? SQL_FILTER_EMAIL_EXACT : SQL_FILTER_EMAIL );
        }
        if ( StringUtils.isNotEmpty( appointmentFilter.getPhoneNumber( ) ) )
        {
            sbSql.append( CONSTANT_AND );
            sbSql.append( SQL_FILTER_PHONE_NUMBER );
        }
        if ( appointmentFilter.getGuid( ) != null )
        {
            sbSql.append( CONSTANT_AND );
            sbSql.append( SQL_FILTER_GUID );
        }
        if ( appointmentFilter.getStatus( ) != -1 )
        {
            sbSql.append( CONSTANT_AND );
            sbSql.append( SQL_FILTER_STATUS );
        }
        if ( appointmentFilter.getStartingDateOfSearch( ) != null )
        {
            sbSql.append( CONSTANT_AND );
            sbSql.append( SQL_FILTER_DATE_APPOINTMENT_MIN );
        }
        if ( appointmentFilter.getEndingDateOfSearch( ) != null )
        {
            sbSql.append( CONSTANT_AND );
            sbSql.append( SQL_FILTER_DATE_APPOINTMENT_MAX );
        }
        List<Integer> listId = appointmentFilter.getListIdAppointment( );
        if ( CollectionUtils.isNotEmpty( listId ) )
        {
            sbSql.append( CONSTANT_AND );
            sbSql.append( SQL_FILTER_ID_LIST_START );
            sbSql.append( listId.stream( ).map( s -> "?" ).collect( Collectors.joining( "," ) ) );
            sbSql.append( SQL_FILTER_ID_LIST_END );
        }

        return sbSql.toString( );
    }

    private String getOrderQuery( AppointmentFilterDTO appointmentFilter, String strQuery )
    {
        StringBuilder sbSql = new StringBuilder( strQuery );

        sbSql.append( SQL_GROUP_BY_ID_APPOINTMENT );
        sbSql.append( CONSTANT_ORDER_BY );
        sbSql.append( appointmentFilter.isOrderAsc( ) ? SQL_SORT_MIN : SQL_SORT_MAX );

        if ( appointmentFilter.getOrderBy( ) == null )
        {
            appointmentFilter.setOrderBy( DATE_APPOINTMENT );
        }

        switch( appointmentFilter.getOrderBy( ) )
        {
            case LAST_NAME:
                sbSql.append( SQL_SORT_USER_LAST_NAME );
                break;
            case FIRST_NAME:
                sbSql.append( SQL_SORT_USER_FIRST_NAME );
                break;
            case EMAIL:
                sbSql.append( SQL_SORT_USER_EMAIL );
                break;
            case PHONE_NUMBER:
                sbSql.append( SQL_SORT_USER_PHONE_NUMBER );
                break;
            case NB_BOOKED_SEATS:
                sbSql.append( SQL_SORT_APP_NB_PLACES );
                break;
            case DATE_APPOINTMENT:
                sbSql.append( SQL_SORT_SLOT_STARTING_DATE_TIME );
                break;
            case ADMIN:
                sbSql.append( SQL_SORT_APP_ID_ADMIN_USER );
                break;
            case STATUS:
                sbSql.append( SQL_SORT_APP_IS_CANCELLED );
                break;
            case DATE_APPOINTMENT_TAKEN:
                sbSql.append( SQL_SORT_APP_DATE_CREATE );
                break;
            default:
                sbSql.append( SQL_SORT_SLOT_STARTING_DATE_TIME );
        }
        sbSql.append( SQL_SORT_AGGREGATE_END );
        if ( appointmentFilter.isOrderAsc( ) )
        {
            sbSql.append( SQL_SORT_ASC );
        }
        else
        {
            sbSql.append( SQL_SORT_DESC );
        }
        sbSql.append( SQL_SORT_THEN_BY_ID_APPOINTMENT );
        return sbSql.toString( );
    }

    @Override
    public List<Appointment> findByIdForm( int nIdForm, Plugin plugin )
    {
        List<Appointment> listAppointment = new ArrayList<>( );
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SELECT_BY_ID_FORM, plugin ) )
        {
            daoUtil.setInt( 1, nIdForm );
            daoUtil.executeQuery( );
            while ( daoUtil.next( ) )
            {
                listAppointment.add( buildAppointment( daoUtil ) );
            }
        }
        return listAppointment;
    }

    @Override
    public int countUpcomingByIdAdminUser( int nIdAdminUser, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_COUNT_UPCOMING_BY_ID_ADMIN_USER, plugin ) )
        {
            daoUtil.setInt( 1, nIdAdminUser );
            daoUtil.setTimestamp( 2, Timestamp.valueOf( LocalDateTime.now( ) ) );
            daoUtil.executeQuery( );

            return daoUtil.next( ) ? daoUtil.getInt( 1 ) : 0;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Integer> selectAllAppointmentId( Plugin plugin )
    {
        List<Integer> list = new ArrayList<>( );
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SELECT_ID, plugin ) )
        {
            daoUtil.executeQuery( );

            while ( daoUtil.next( ) )
            {
                list.add( daoUtil.getInt( 1 ) );
            }
        }
        return list;
    }

    /**
     * Build an Appointment business object from the resultset
     *
     * @param daoUtil
     *            the prepare statement util object
     * @return a new Appointment business object with all its attributes assigned
     */
    private Appointment buildAppointment( DAOUtil daoUtil )
    {
        int nIndex = 1;
        Appointment appointment = new Appointment( );
        appointment.setIdAppointment( daoUtil.getInt( nIndex++ ) );
        appointment.setReference( daoUtil.getString( nIndex++ ) );
        appointment.setNbPlaces( daoUtil.getInt( nIndex++ ) );
        appointment.setIsCancelled( daoUtil.getBoolean( nIndex++ ) );
        appointment.setIdActionCancelled( daoUtil.getInt( nIndex++ ) );
        appointment.setIdActionReported( daoUtil.getInt( nIndex++ ) );
        appointment.setNotification( daoUtil.getInt( nIndex++ ) );
        appointment.setIdAdminUser( daoUtil.getInt( nIndex++ ) );
        appointment.setAdminUserCreate( daoUtil.getString( nIndex++ ) );
        appointment.setIdUser( daoUtil.getInt( nIndex++ ) );
        appointment.setAppointmentTakenSqlDate( daoUtil.getTimestamp( nIndex ) );
        return appointment;
    }

    /**
     * Build an Slot business object from the resultset. The queries of this DAO read the remaining places as potential remaining places
     * (the places held on the slot are not counted): SlotHome gives the potential remaining places of a slot.
     *
     * @param daoUtil
     *            the prepare statement util object
     * @return a new Slot business object with all its attributes assigned
     */
    private Slot builSlot( DAOUtil daoUtil, int nIndex )
    {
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
     * Build a User business object from the resultset
     *
     * @param daoUtil
     *            the prepare statement util object
     * @return a new User with all its attributes assigned
     */
    private User buildUser( DAOUtil daoUtil, int nIndex )
    {

        User user = new User( );
        user.setIdUser( daoUtil.getInt( nIndex++ ) );
        user.setGuid( daoUtil.getString( nIndex++ ) );
        user.setFirstName( daoUtil.getString( nIndex++ ) );
        user.setLastName( daoUtil.getString( nIndex++ ) );
        user.setEmail( daoUtil.getString( nIndex++ ) );
        user.setPhoneNumber( daoUtil.getString( nIndex ) );
        return user;
    }

    /**
     * Build a daoUtil object with the query and all the attributes of the Appointment
     *
     * @param suery
     *            the query
     * @param appointment
     *            the Appointment
     * @param plugin
     *            the plugin
     * @param isInsert
     *            true if it is an insert query (in this case, need to set the id). If false, it is an update, in this case, there is a where parameter id to
     *            set
     * @return a new daoUtil with all its values assigned
     */
    private DAOUtil buildDaoUtil( String query, Appointment appointment, Plugin plugin, boolean isInsert )
    {
        int nIndex = 1;
        DAOUtil daoUtil = null;
        if ( isInsert )
        {
            daoUtil = new DAOUtil( query, Statement.RETURN_GENERATED_KEYS, plugin );
        }
        else
        {
            daoUtil = new DAOUtil( query, plugin );
        }
        daoUtil.setString( nIndex++, appointment.getReference( ) );
        daoUtil.setInt( nIndex++, appointment.getNbPlaces( ) );
        daoUtil.setBoolean( nIndex++, appointment.getIsCancelled( ) );
        daoUtil.setInt( nIndex++, appointment.getIdActionCancelled( ) );
        daoUtil.setInt( nIndex++, appointment.getIdActionReported( ) );
        daoUtil.setInt( nIndex++, appointment.getNotification( ) );
        daoUtil.setInt( nIndex++, appointment.getIdAdminUser( ) );
        daoUtil.setString( nIndex++, appointment.getAdminUserCreate( ) );
        daoUtil.setInt( nIndex++, appointment.getIdUser( ) );
        daoUtil.setTimestamp( nIndex++, appointment.getAppointmentTakenSqlDate( ) );

        if ( isInsert )
        {
            daoUtil.setBoolean( nIndex++, appointment.getIsSurbooked( ) );
        }

        if ( !isInsert )
        {
            daoUtil.setInt( nIndex, appointment.getIdAppointment( ) );
        }
        return daoUtil;
    }
}
