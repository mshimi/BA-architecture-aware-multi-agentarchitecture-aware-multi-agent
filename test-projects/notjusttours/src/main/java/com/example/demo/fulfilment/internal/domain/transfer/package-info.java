/**
 * The transfer kind — one booking, several drives, each settling on its own.
 *
 * <p>The opposite of an excursion in the way that matters: a ride can be declined, replaced or cancelled while
 * the rest of the booking stands, and each settles with its own company in its own currency. {@code Rides} owns
 * every question asked across them, so the booking above never filters a raw list.
 *
 * <p>Holds only what is peculiar to transfers — the route, the vehicle, the flight it is timed around.
 */
package com.example.demo.fulfilment.internal.domain.transfer;
