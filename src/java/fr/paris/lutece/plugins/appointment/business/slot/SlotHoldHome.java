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

import java.util.Map;

import fr.paris.lutece.plugins.appointment.service.AppointmentPlugin;
import fr.paris.lutece.portal.service.plugin.Plugin;
import fr.paris.lutece.portal.service.plugin.PluginService;
import jakarta.enterprise.inject.spi.CDI;

/**
 * Home of the places held on the slots ({@link SlotHold}). The holds are written under the lock of their slot, see
 * {@code SlotSafeService.holdPlaces}.
 */
public final class SlotHoldHome
{
    private static ISlotHoldDAO _dao = CDI.current( ).select( ISlotHoldDAO.class ).get( );
    private static Plugin _plugin = PluginService.getPlugin( AppointmentPlugin.PLUGIN_NAME );

    /**
     * Private constructor
     */
    private SlotHoldHome( )
    {
    }

    /**
     * Create a hold
     *
     * @param slotHold
     *            the hold
     * @return the hold, with its id
     */
    public static SlotHold create( SlotHold slotHold )
    {
        _dao.insert( slotHold, _plugin );
        return slotHold;
    }

    /**
     * Delete the holds of a token
     *
     * @param strToken
     *            the token
     */
    public static void deleteByToken( String strToken )
    {
        _dao.deleteByToken( strToken, _plugin );
    }

    /**
     * Delete the hold of a token on a slot
     *
     * @param strToken
     *            the token
     * @param nIdSlot
     *            the id of the slot
     */
    public static void deleteByTokenAndIdSlot( String strToken, int nIdSlot )
    {
        _dao.deleteByTokenAndIdSlot( strToken, nIdSlot, _plugin );
    }

    /**
     * Delete the holds of a signed-in user, whatever their session
     *
     * @param strUserKey
     *            the key of the user
     */
    public static void deleteByUserKey( String strUserKey )
    {
        _dao.deleteByUserKey( strUserKey, _plugin );
    }

    /**
     * Delete the holds of a slot
     *
     * @param nIdSlot
     *            the id of the slot
     */
    public static void deleteByIdSlot( int nIdSlot )
    {
        _dao.deleteByIdSlot( nIdSlot, _plugin );
    }

    /**
     * Delete the holds of the slots of a form
     *
     * @param nIdForm
     *            the id of the form
     */
    public static void deleteByIdForm( int nIdForm )
    {
        _dao.deleteByIdForm( nIdForm, _plugin );
    }

    /**
     * Delete the holds expired before an instant
     *
     * @param lNow
     *            the instant, in epoch milliseconds
     * @return the number of holds deleted
     */
    public static int deleteExpired( long lNow )
    {
        return _dao.deleteExpired( lNow, _plugin );
    }

    /**
     * Tell whether a token holds places on a slot at an instant
     *
     * @param nIdSlot
     *            the id of the slot
     * @param strToken
     *            the token
     * @param lNow
     *            the instant, in epoch milliseconds
     * @return true if the token holds places on the slot
     */
    public static boolean hasActiveHold( int nIdSlot, String strToken, long lNow )
    {
        return _dao.hasActiveHold( nIdSlot, strToken, lNow, _plugin );
    }

    /**
     * Find the hold of a token on a slot at an instant
     *
     * @param nIdSlot
     *            the id of the slot
     * @param strToken
     *            the token
     * @param lNow
     *            the instant, in epoch milliseconds
     * @return the id of the hold, 0 if the token holds no place on the slot
     */
    public static int findActiveHoldId( int nIdSlot, String strToken, long lNow )
    {
        return _dao.selectActiveHoldId( nIdSlot, strToken, lNow, _plugin );
    }

    /**
     * Delete a hold of a token: nothing is deleted when the hold is gone (taken again, expired) or belongs to another token
     *
     * @param nIdSlotHold
     *            the id of the hold
     * @param strToken
     *            the token
     */
    public static void deleteByIdAndToken( int nIdSlotHold, String strToken )
    {
        _dao.deleteByIdAndToken( nIdSlotHold, strToken, _plugin );
    }

    /**
     * Count the places held at an instant by the anonymous visitors of a client address
     *
     * @param strClientIp
     *            the address
     * @param lNow
     *            the instant, in epoch milliseconds
     * @return the number of places
     */
    public static int sumActivePlacesOfAnonymousClientIp( String strClientIp, long lNow )
    {
        return _dao.sumActivePlacesOfAnonymousClientIp( strClientIp, lNow, _plugin );
    }

    /**
     * Count, slot by slot, the places held by a token at an instant
     *
     * @param strToken
     *            the token
     * @param lNow
     *            the instant, in epoch milliseconds
     * @return the number of places held by the token, by id of slot
     */
    public static Map<Integer, Integer> findActivePlacesByToken( String strToken, long lNow )
    {
        return _dao.selectActivePlacesByToken( strToken, lNow, _plugin );
    }
}
