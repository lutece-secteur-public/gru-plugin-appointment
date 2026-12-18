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
import java.util.HashMap;
import java.util.Map;

import fr.paris.lutece.portal.service.plugin.Plugin;
import fr.paris.lutece.util.sql.DAOUtil;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * DAO of the table appointment_slot_hold
 */
@ApplicationScoped
public class SlotHoldDAO implements ISlotHoldDAO
{
    private static final String SQL_QUERY_INSERT = "INSERT INTO appointment_slot_hold ( id_slot, nb_places, token, user_key, client_ip, expires_at ) VALUES ( ?, ?, ?, ?, ?, ? )";
    private static final String SQL_QUERY_DELETE_BY_TOKEN = "DELETE FROM appointment_slot_hold WHERE token = ?";
    private static final String SQL_QUERY_DELETE_BY_TOKEN_AND_ID_SLOT = "DELETE FROM appointment_slot_hold WHERE token = ? AND id_slot = ?";
    private static final String SQL_QUERY_DELETE_BY_USER_KEY = "DELETE FROM appointment_slot_hold WHERE user_key = ?";
    private static final String SQL_QUERY_DELETE_BY_ID_SLOT = "DELETE FROM appointment_slot_hold WHERE id_slot = ?";
    private static final String SQL_QUERY_DELETE_BY_ID_FORM = "DELETE FROM appointment_slot_hold WHERE id_slot IN ( SELECT id_slot FROM appointment_slot WHERE id_form = ? )";
    private static final String SQL_QUERY_DELETE_EXPIRED = "DELETE FROM appointment_slot_hold WHERE expires_at < ?";
    private static final String SQL_QUERY_DELETE_BY_ID_AND_TOKEN = "DELETE FROM appointment_slot_hold WHERE id = ? AND token = ?";
    private static final String SQL_QUERY_HAS_ACTIVE_HOLD = "SELECT id FROM appointment_slot_hold WHERE id_slot = ? AND token = ? AND expires_at > ?";
    private static final String SQL_QUERY_SUM_ANONYMOUS_CLIENT_IP = "SELECT COALESCE( SUM( nb_places ), 0 ) FROM appointment_slot_hold WHERE client_ip = ? AND user_key IS NULL AND expires_at > ?";
    private static final String SQL_QUERY_SUM_ACTIVE_PLACES_BY_TOKEN = "SELECT id_slot, SUM( nb_places ) FROM appointment_slot_hold WHERE token = ? AND expires_at > ? GROUP BY id_slot";

    @Override
    public void insert( SlotHold slotHold, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_INSERT, Statement.RETURN_GENERATED_KEYS, plugin ) )
        {
            int nIndex = 1;
            daoUtil.setInt( nIndex++, slotHold.getIdSlot( ) );
            daoUtil.setInt( nIndex++, slotHold.getNbPlaces( ) );
            daoUtil.setString( nIndex++, slotHold.getToken( ) );
            daoUtil.setString( nIndex++, slotHold.getUserKey( ) );
            daoUtil.setString( nIndex++, slotHold.getClientIp( ) );
            daoUtil.setLong( nIndex, slotHold.getExpiresAt( ) );
            daoUtil.executeUpdate( );
            if ( daoUtil.nextGeneratedKey( ) )
            {
                slotHold.setIdSlotHold( daoUtil.getGeneratedKeyInt( 1 ) );
            }
        }
    }

    @Override
    public void deleteByToken( String strToken, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_DELETE_BY_TOKEN, plugin ) )
        {
            daoUtil.setString( 1, strToken );
            daoUtil.executeUpdate( );
        }
    }

    @Override
    public void deleteByTokenAndIdSlot( String strToken, int nIdSlot, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_DELETE_BY_TOKEN_AND_ID_SLOT, plugin ) )
        {
            daoUtil.setString( 1, strToken );
            daoUtil.setInt( 2, nIdSlot );
            daoUtil.executeUpdate( );
        }
    }

    @Override
    public void deleteByUserKey( String strUserKey, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_DELETE_BY_USER_KEY, plugin ) )
        {
            daoUtil.setString( 1, strUserKey );
            daoUtil.executeUpdate( );
        }
    }

    @Override
    public void deleteByIdSlot( int nIdSlot, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_DELETE_BY_ID_SLOT, plugin ) )
        {
            daoUtil.setInt( 1, nIdSlot );
            daoUtil.executeUpdate( );
        }
    }

    @Override
    public void deleteByIdForm( int nIdForm, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_DELETE_BY_ID_FORM, plugin ) )
        {
            daoUtil.setInt( 1, nIdForm );
            daoUtil.executeUpdate( );
        }
    }

    @Override
    public int deleteExpired( long lNow, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_DELETE_EXPIRED, plugin ) )
        {
            daoUtil.setLong( 1, lNow );
            daoUtil.executeUpdate( );
            return daoUtil.getReturnedRowCount( );
        }
    }

    @Override
    public boolean hasActiveHold( int nIdSlot, String strToken, long lNow, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_HAS_ACTIVE_HOLD, plugin ) )
        {
            daoUtil.setInt( 1, nIdSlot );
            daoUtil.setString( 2, strToken );
            daoUtil.setLong( 3, lNow );
            daoUtil.executeQuery( );
            return daoUtil.next( );
        }
    }

    @Override
    public int selectActiveHoldId( int nIdSlot, String strToken, long lNow, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_HAS_ACTIVE_HOLD, plugin ) )
        {
            daoUtil.setInt( 1, nIdSlot );
            daoUtil.setString( 2, strToken );
            daoUtil.setLong( 3, lNow );
            daoUtil.executeQuery( );
            return daoUtil.next( ) ? daoUtil.getInt( 1 ) : 0;
        }
    }

    @Override
    public void deleteByIdAndToken( int nIdSlotHold, String strToken, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_DELETE_BY_ID_AND_TOKEN, plugin ) )
        {
            daoUtil.setInt( 1, nIdSlotHold );
            daoUtil.setString( 2, strToken );
            daoUtil.executeUpdate( );
        }
    }

    @Override
    public int sumActivePlacesOfAnonymousClientIp( String strClientIp, long lNow, Plugin plugin )
    {
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SUM_ANONYMOUS_CLIENT_IP, plugin ) )
        {
            daoUtil.setString( 1, strClientIp );
            daoUtil.setLong( 2, lNow );
            daoUtil.executeQuery( );
            return daoUtil.next( ) ? daoUtil.getInt( 1 ) : 0;
        }
    }

    @Override
    public Map<Integer, Integer> selectActivePlacesByToken( String strToken, long lNow, Plugin plugin )
    {
        Map<Integer, Integer> mapPlaces = new HashMap<>( );
        try ( DAOUtil daoUtil = new DAOUtil( SQL_QUERY_SUM_ACTIVE_PLACES_BY_TOKEN, plugin ) )
        {
            daoUtil.setString( 1, strToken );
            daoUtil.setLong( 2, lNow );
            daoUtil.executeQuery( );
            while ( daoUtil.next( ) )
            {
                mapPlaces.put( daoUtil.getInt( 1 ), daoUtil.getInt( 2 ) );
            }
        }
        return mapPlaces;
    }
}
