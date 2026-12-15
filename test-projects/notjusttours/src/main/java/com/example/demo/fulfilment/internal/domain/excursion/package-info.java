/**
 * The excursion kind — one booking, one trip, for the booking's whole life.
 *
 * <p>That one-to-one is what makes this kind simple and what makes it different: cancelling the trip IS
 * cancelling the booking, so there is never a question of which parts survive. The pickup that brings the
 * customer to the meeting point hangs off the trip and settles with it.
 *
 * <p>Holds only what is peculiar to excursions — the departure, the frozen catalog snapshot, the price
 * breakdown. Everything a trip has in common with a ride lives in {@code service}, {@code lifecycle},
 * {@code money} and {@code cancellation}.
 */
package com.example.demo.fulfilment.internal.domain.excursion;
