/**
 * The two state machines every sold thing moves through, and nothing else.
 *
 * <p>{@code CustomerState} is what the person who paid still has coming to them. {@code SupplierState} is how
 * far the conversation with the company running it has got. They are independent on purpose — a supplier who
 * never answered does not change what the customer is owed, and a customer who cancelled does not un-send the
 * message that already went out.
 *
 * <p>Each owns its own transition table and answers {@code canMoveTo} for itself. A move returns a new state
 * rather than throwing: the value object does not know whether its owner should raise a {@code BookingException},
 * a {@code TripException} or a {@code RideException}, and it must not learn.
 */
package com.example.demo.fulfilment.internal.domain.lifecycle;
