/*
 * Copyright (c) 2002-2026, City of Paris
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
package fr.paris.lutece.plugins.appointment.service.lock;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;

import fr.paris.lutece.plugins.appointment.service.SlotSafeService;

/**
 * Places of slots held by the front office booking forms, indexed by their timer: who holds them (the signed-in user, or nobody for an
 * anonymous visitor) and from which client address. A signed-in user holds places on one appointment at a time, whatever the number of
 * their sessions; the places held by the anonymous visitors of one address may be capped. Like the timers and the potential remaining places
 * of the slots, this index lives in the memory of the instance.
 */
public final class SlotHoldRegistry
{
    private static final Map<Future<?>, Hold> _mapHolds = new ConcurrentHashMap<>( );

    /**
     * A hold: places of a slot held until the end of a timer
     */
    private static final class Hold
    {
        private final String _strUser;
        private final String _strIp;
        private final int _nIdSlot;
        private final int _nPlaces;

        private Hold( String strUser, String strIp, int nIdSlot, int nPlaces )
        {
            _strUser = strUser;
            _strIp = strIp;
            _nIdSlot = nIdSlot;
            _nPlaces = nPlaces;
        }
    }

    /**
     * Private constructor
     */
    private SlotHoldRegistry( )
    {
    }

    /**
     * Record the places held on a slot until the end of a timer
     *
     * @param timer
     *            the timer that gives the places back at its end
     * @param strUser
     *            the name of the signed-in user who holds them, null for an anonymous visitor
     * @param strIp
     *            the address of the client
     * @param nIdSlot
     *            the id of the slot
     * @param nPlaces
     *            the number of places held
     */
    public static void register( Future<?> timer, String strUser, String strIp, int nIdSlot, int nPlaces )
    {
        if ( timer != null )
        {
            prune( );
            _mapHolds.put( timer, new Hold( strUser, strIp, nIdSlot, nPlaces ) );
        }
    }

    /**
     * Forget a hold, given back or turned into a booking by its session
     *
     * @param timer
     *            the timer of the hold
     */
    public static void unregister( Future<?> timer )
    {
        if ( timer != null )
        {
            _mapHolds.remove( timer );
        }
    }

    /**
     * Give back at once the places a signed-in user still holds, from any of their sessions
     *
     * @param strUser
     *            the name of the user
     */
    public static void releaseUser( String strUser )
    {
        if ( strUser == null )
        {
            return;
        }
        for ( Map.Entry<Future<?>, Hold> entry : _mapHolds.entrySet( ) )
        {
            Hold hold = entry.getValue( );
            // cancel returns false when the timer has already given the places back, or the places have been booked
            if ( strUser.equals( hold._strUser ) && _mapHolds.remove( entry.getKey( ), hold ) && entry.getKey( ).cancel( false ) )
            {
                SlotSafeService.incrementPotentialRemainingPlaces( new SlotEditTask( hold._nIdSlot, hold._nPlaces ) );
            }
        }
    }

    /**
     * Count the places the anonymous visitors of a client address hold now
     *
     * @param strIp
     *            the address of the client
     * @return the number of places
     */
    public static int countPlacesHeldByAnonymousIp( String strIp )
    {
        prune( );
        return _mapHolds.values( ).stream( ).filter( hold -> hold._strUser == null && Objects.equals( strIp, hold._strIp ) )
                .mapToInt( hold -> hold._nPlaces ).sum( );
    }

    /**
     * Forget the holds whose timer is over (places given back or booked)
     */
    private static void prune( )
    {
        _mapHolds.keySet( ).removeIf( Future::isDone );
    }
}
