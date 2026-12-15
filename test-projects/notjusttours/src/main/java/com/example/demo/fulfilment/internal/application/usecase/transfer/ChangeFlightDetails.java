package com.example.demo.fulfilment.internal.application.usecase.transfer;

import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * The flight moved — a new number, a new time, perhaps a new airport on the far end.
 *
 * <p>Only for a ride that involves a flight at all: a drive FROM an airport (the arrival to meet) or TO one
 * (the departure to beat) — a hotel-to-hotel drive refuses. The flight's shape never changes here; the
 * customer rebooked their flight, not their route.
 *
 * <p><strong>The 12-hour rule.</strong> Everyone but the office loses this action 12 hours before the
 * drive's moment — the manifest the driver holds must stop moving. An {@code ADMIN} is never gated, which is
 * why the role travels with the call: the airline moved the flight whether or not the window likes it.
 */
public interface ChangeFlightDetails {

    /**
     * Restate the flight of ride {@code rideId} on the booking known by {@code bookingReference}.
     *
     * @param flightNumber the new flight
     * @param airport      the far end — where it comes from (arrival) or goes to (departure)
     * @param flightMoment the landing to meet, or the takeoff to beat
     * @param actorId      who is asking
     * @param role         in what capacity — {@code ADMIN} bypasses the 12-hour window, nobody else does
     */
    void change(String bookingReference, UUID rideId, String flightNumber, String airport,
            LocalDateTime flightMoment, UUID actorId, ActorRole role);

    /**
     * The same act as the signed-in customer: owner-scoped (a foreign reference answers like a missing one),
     * always {@code CUSTOMER}-role — so the 12-hour window always binds.
     */
    void changeAsCustomer(String bookingReference, UUID rideId, String flightNumber, String airport,
            LocalDateTime flightMoment, UUID customerId);
}
