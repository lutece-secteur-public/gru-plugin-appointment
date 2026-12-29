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
package fr.paris.lutece.plugins.appointment.service.event;

import fr.paris.lutece.plugins.appointment.service.AppointmentPlugin;
import fr.paris.lutece.portal.service.event.AsyncEvents;
import fr.paris.lutece.util.sql.TransactionManager;
import jakarta.enterprise.event.Event;

/**
 * Sends the events of the plugin (appointments, slots, forms, typical weeks). Their observers read the data again in another thread.
 */
public final class AppointmentEvents
{
    /**
     * Private constructor
     */
    private AppointmentEvents( )
    {
    }

    /**
     * Fires an asynchronous event once the transaction in progress on the pool of the plugin is committed, at once when there is none. A task of a workflow
     * action saves an appointment inside the transaction of the action when the plugin uses the same pool as the core: before the commit, the observers would
     * read the previous data. When this transaction is rolled back, the event is dropped.
     * <p>
     * The object is given to the observers later, in another thread: the caller must no longer change it, nor a list or a bean it holds, after this call.
     * </p>
     *
     * @param <T>
     *            the type of the event
     * @param event
     *            the event, with its qualifiers
     * @param payload
     *            the object sent to the observers, already built with the values of the change
     */
    public static <T> void fireAfterCommit( Event<T> event, T payload )
    {
        TransactionManager.runAfterCommit( AppointmentPlugin.getPlugin( ), ( ) -> AsyncEvents.fire( event, payload ) );
    }
}
