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

import java.io.Serializable;

/**
 * Places of a slot held in the database while a booking form is filled in. The places stay counted as taken by the potential remaining
 * places of the slot until the hold is given back, turned into an appointment, or expired (expires_at, epoch milliseconds of the JVM clock).
 */
public class SlotHold implements Serializable
{
    private static final long serialVersionUID = 1L;

    private int _nIdSlotHold;
    private int _nIdSlot;
    private int _nNbPlaces;
    private String _strToken;
    private String _strUserKey;
    private String _strClientIp;
    private long _lExpiresAt;

    /**
     * @return the id of the hold
     */
    public int getIdSlotHold( )
    {
        return _nIdSlotHold;
    }

    /**
     * @param nIdSlotHold
     *            the id of the hold
     */
    public void setIdSlotHold( int nIdSlotHold )
    {
        _nIdSlotHold = nIdSlotHold;
    }

    /**
     * @return the id of the slot
     */
    public int getIdSlot( )
    {
        return _nIdSlot;
    }

    /**
     * @param nIdSlot
     *            the id of the slot
     */
    public void setIdSlot( int nIdSlot )
    {
        _nIdSlot = nIdSlot;
    }

    /**
     * @return the number of places held
     */
    public int getNbPlaces( )
    {
        return _nNbPlaces;
    }

    /**
     * @param nNbPlaces
     *            the number of places held
     */
    public void setNbPlaces( int nNbPlaces )
    {
        _nNbPlaces = nNbPlaces;
    }

    /**
     * @return the token of the session that holds the places
     */
    public String getToken( )
    {
        return _strToken;
    }

    /**
     * @param strToken
     *            the token of the session that holds the places
     */
    public void setToken( String strToken )
    {
        _strToken = strToken;
    }

    /**
     * @return the key of the signed-in user who holds the places, null for an anonymous visitor
     */
    public String getUserKey( )
    {
        return _strUserKey;
    }

    /**
     * @param strUserKey
     *            the key of the signed-in user who holds the places, null for an anonymous visitor
     */
    public void setUserKey( String strUserKey )
    {
        _strUserKey = strUserKey;
    }

    /**
     * @return the address of the client
     */
    public String getClientIp( )
    {
        return _strClientIp;
    }

    /**
     * @param strClientIp
     *            the address of the client
     */
    public void setClientIp( String strClientIp )
    {
        _strClientIp = strClientIp;
    }

    /**
     * @return the end of the hold, in epoch milliseconds
     */
    public long getExpiresAt( )
    {
        return _lExpiresAt;
    }

    /**
     * @param lExpiresAt
     *            the end of the hold, in epoch milliseconds
     */
    public void setExpiresAt( long lExpiresAt )
    {
        _lExpiresAt = lExpiresAt;
    }
}
