package com.example.demo.fulfilment.internal.domain.transfer;

import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Something done to one RIDE that no other kind could answer — the transfer-only commands
 * {@code ServiceOperation} promised would live here rather than as cases every kind must refuse.
 *
 * <p>Both carry {@code now} beside {@code at} because the two are different questions: {@code at} is when
 * somebody wrote it down, for the audit; {@code now} is what the change window is measured against — a LOCAL
 * time, like the drive's own moment.
 *
 * <p><strong>The window is 12 hours before the drive, and it binds everyone but the office.</strong> A
 * {@code CUSTOMER} (or supplier, or the system) may change a flight or the form answers until 12 hours before
 * the ride's moment; an {@code ADMIN} is never gated — the airline moved the flight whether or not the window
 * likes it, and refusing the office would move the correction into a phone call and leave the booking saying
 * something untrue.
 */
public sealed interface RideOperation {

    /** When it was done. */
    Instant at();

    /** Who did it — {@code null} where the system did. */
    UUID by();

    /** In what capacity — what decides whether the 12-hour window binds. */
    ActorRole role();

    /** The local moment the change window is measured against. */
    LocalDateTime now();

    /**
     * The flight moved — a new number, a new time, perhaps a new airport on the far end.
     *
     * <p>Only for a ride that involves a flight at all — a drive from or to an airport. Which SHAPE the
     * flight has (arrival to meet, departure to beat) was decided by the ride's geography at minting and
     * never changes here: the customer rebooked their flight, not their route.
     */
    record ChangeFlight(String flightNumber, String airport, LocalDateTime flightMoment,
            LocalDateTime now, Instant at, UUID by, ActorRole role) implements RideOperation {
    }

    /**
     * Restate answers on the ride's booking form — several at once, as a form submits: all of them land or
     * none do, so a typo in one line cannot leave the form half-written.
     */
    record ChangeBookingForm(List<Answer> answers, LocalDateTime now, Instant at, UUID by, ActorRole role)
            implements RideOperation {

        public ChangeBookingForm {
            answers = answers == null ? List.of() : List.copyOf(answers);
        }

        /** One corrected answer — the question itself never changes, only what came back. */
        public record Answer(String code, int participantIndex, String value) {
        }
    }
}
