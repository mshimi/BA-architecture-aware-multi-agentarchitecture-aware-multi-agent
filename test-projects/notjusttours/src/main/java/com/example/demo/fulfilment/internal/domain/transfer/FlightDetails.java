package com.example.demo.fulfilment.internal.domain.transfer;

import com.example.demo.fulfilment.internal.domain.service.LocationType;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.time.LocalDateTime;

/**
 * The flight a ride is timed around — typed and first-class, not string answers under magic field codes.
 * {@code null} on a ride with no flight involved.
 *
 * <p><strong>Shaped by which end of the drive is the airport</strong>, because that is what decides which facts
 * exist at all. A single flat record could hold all of them at once, and did: it let an airport pickup be saved
 * with a takeoff time and no landing time — a state nothing in the world corresponds to. Sealed into the two
 * real cases, the impossible combinations cannot be built, and the compiler walks every reader through both:
 *
 * <ul>
 *   <li>{@link Arrival} — <b>airport → hotel</b>: the flight that brings them in. Where it took off from, and
 *       when it lands: the moment the pickup is timed against.</li>
 *   <li>{@link Departure} — <b>hotel → airport</b>: the flight they must catch. Where it is going, and when it
 *       leaves: the moment the drop-off must beat.</li>
 * </ul>
 *
 * <p>A drive between two hotels touches no airport and so has no flight at all — {@code null}, not an empty
 * record. The room number and the wished pickup time are not flight facts and live on the {@link Ride}.
 *
 * <p>Records, because the value is stored as JSONB; {@code kind} is the discriminator that tells the two apart
 * on the way back in.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "kind")
@JsonSubTypes({
    @JsonSubTypes.Type(value = FlightDetails.Arrival.class, name = "ARRIVAL"),
    @JsonSubTypes.Type(value = FlightDetails.Departure.class, name = "DEPARTURE")
})
public sealed interface FlightDetails permits FlightDetails.Arrival, FlightDetails.Departure {

    /** Which of the two shapes this is — the discriminator, and what a form renders from. */
    Kind kind();

    /** The flight itself, on either shape — what a supplier manifest and a delay check key on. */
    String flightNumber();

    /** The other airport: where the flight comes from ({@link Arrival}) or goes to ({@link Departure}). */
    String airport();

    /** The flight moment the ride is timed against: the landing, or the takeoff. */
    LocalDateTime moment();

    /** Which end of the drive the airport is. */
    enum Kind {

        /** The drive starts at an airport — the customer is collected off an arriving flight. */
        ARRIVAL,

        /** The drive ends at an airport — the customer must be there before a departing flight. */
        DEPARTURE
    }

    /** The flight that brings them in, on a drive <strong>from</strong> an airport. */
    record Arrival(String flightNumber, String departureAirport, LocalDateTime arrivalTime)
            implements FlightDetails {

        @Override
        public Kind kind() {
            return Kind.ARRIVAL;
        }

        @Override
        public String airport() {
            return departureAirport;
        }

        @Override
        public LocalDateTime moment() {
            return arrivalTime;
        }
    }

    /** The flight they must catch, on a drive <strong>to</strong> an airport. */
    record Departure(String flightNumber, String destinationAirport, LocalDateTime takeoffTime)
            implements FlightDetails {

        @Override
        public Kind kind() {
            return Kind.DEPARTURE;
        }

        @Override
        public String airport() {
            return destinationAirport;
        }

        @Override
        public LocalDateTime moment() {
            return takeoffTime;
        }
    }

    /**
     * Which shape a drive between these two places takes, or {@code null} when it touches no airport and so has
     * no flight. A drive starting at an airport is an {@link Kind#ARRIVAL} even if it also ends at one — the
     * flight that has to be met is the one already in the air.
     */
    static Kind kindFor(LocationType from, LocationType to) {
        if (from == LocationType.AIRPORT) {
            return Kind.ARRIVAL;
        }
        return to == LocationType.AIRPORT ? Kind.DEPARTURE : null;
    }

}
