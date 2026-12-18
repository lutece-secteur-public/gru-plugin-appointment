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

import fr.paris.lutece.portal.service.plugin.Plugin;

/**
 * DAO of the places held on the slots ({@link SlotHold}). The instants are epoch milliseconds computed by the JVM and passed as
 * parameters: the clock of the database is never read.
 */
public interface ISlotHoldDAO
{
    /**
     * Insert a hold
     *
     * @param slotHold
     *            the hold
     * @param plugin
     *            the plugin
     */
    void insert( SlotHold slotHold, Plugin plugin );

    /**
     * Delete the holds of a token
     *
     * @param strToken
     *            the token
     * @param plugin
     *            the plugin
     */
    void deleteByToken( String strToken, Plugin plugin );

    /**
     * Delete the hold of a token on a slot
     *
     * @param strToken
     *            the token
     * @param nIdSlot
     *            the id of the slot
     * @param plugin
     *            the plugin
     */
    void deleteByTokenAndIdSlot( String strToken, int nIdSlot, Plugin plugin );

    /**
     * Delete the holds of a signed-in user, whatever their session
     *
     * @param strUserKey
     *            the key of the user
     * @param plugin
     *            the plugin
     */
    void deleteByUserKey( String strUserKey, Plugin plugin );

    /**
     * Delete the holds of a slot
     *
     * @param nIdSlot
     *            the id of the slot
     * @param plugin
     *            the plugin
     */
    void deleteByIdSlot( int nIdSlot, Plugin plugin );

    /**
     * Delete the holds of the slots of a form
     *
     * @param nIdForm
     *            the id of the form
     * @param plugin
     *            the plugin
     */
    void deleteByIdForm( int nIdForm, Plugin plugin );

    /**
     * Delete the holds expired before an instant
     *
     * @param lNow
     *            the instant, in epoch milliseconds
     * @param plugin
     *            the plugin
     * @return the number of holds deleted
     */
    int deleteExpired( long lNow, Plugin plugin );

    /**
     * Tell whether a token holds places on a slot at an instant
     *
     * @param nIdSlot
     *            the id of the slot
     * @param strToken
     *            the token
     * @param lNow
     *            the instant, in epoch milliseconds
     * @param plugin
     *            the plugin
     * @return true if the token holds places on the slot
     */
    boolean hasActiveHold( int nIdSlot, String strToken, long lNow, Plugin plugin );

    /**
     * Find the hold of a token on a slot at an instant
     *
     * @param nIdSlot
     *            the id of the slot
     * @param strToken
     *            the token
     * @param lNow
     *            the instant, in epoch milliseconds
     * @param plugin
     *            the plugin
     * @return the id of the hold, 0 if the token holds no place on the slot
     */
    int selectActiveHoldId( int nIdSlot, String strToken, long lNow, Plugin plugin );

    /**
     * Delete a hold of a token: nothing is deleted when the hold is gone or belongs to another token
     *
     * @param nIdSlotHold
     *            the id of the hold
     * @param strToken
     *            the token
     * @param plugin
     *            the plugin
     */
    void deleteByIdAndToken( int nIdSlotHold, String strToken, Plugin plugin );

    /**
     * Count the places held at an instant by the anonymous visitors of a client address
     *
     * @param strClientIp
     *            the address
     * @param lNow
     *            the instant, in epoch milliseconds
     * @param plugin
     *            the plugin
     * @return the number of places
     */
    int sumActivePlacesOfAnonymousClientIp( String strClientIp, long lNow, Plugin plugin );

    /**
     * Count, slot by slot, the places held by a token at an instant
     *
     * @param strToken
     *            the token
     * @param lNow
     *            the instant, in epoch milliseconds
     * @param plugin
     *            the plugin
     * @return the number of places held by the token, by id of slot
     */
    Map<Integer, Integer> selectActivePlacesByToken( String strToken, long lNow, Plugin plugin );
}
