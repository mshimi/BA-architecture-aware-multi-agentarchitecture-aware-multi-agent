package com.example.demo.fulfilment.internal.application.factory;

import com.example.demo.fulfilment.internal.domain.service.BookingFields;
import com.example.demo.fulfilment.internal.domain.transfer.FlightDetails;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/**
 * Lifts one ride's built-in logistics answers out of the frozen {@code BookingFields} into the typed shapes the
 * ride carries. The cart asks these as ordinary questions under deterministic codes
 * ({@code transfer.leg{i}.{suffix}} — the cart's own naming, minted by {@code cart…TransferContextualFields});
 * leaving them as strings under magic codes is exactly the debt {@code docs/transfer-booking.md} set out to
 * end, so they are read once here, at minting, rather than re-parsed by every reader.
 *
 * <p>Which questions a ride asked follows from its own endpoints, and the mapping needs no copy of those rules —
 * it reads whatever was answered:
 * <ul>
 *   <li><b>airport → hotel</b> — departure airport, flight number, arrival (landing) time.</li>
 *   <li><b>hotel → airport</b> — destination airport, flight number, takeoff time, plus the room number and the
 *       wished hotel pickup time, which are not flight facts and so ride beside {@link FlightDetails}.</li>
 *   <li><b>hotel → hotel</b> (or anything else) — no flight at all, so {@link #flight} is {@code null}; a hotel
 *       start still gives a room number.</li>
 * </ul>
 *
 * <p>The answers are the customer's own text, never validated here: a malformed date-time degrades to
 * {@code null} in the typed field and stays readable in the frozen questions, which remain the record of what
 * was actually said.
 */
final class TransferLogistics {

    /** The code prefix the cart mints per ride — {@code transfer.leg0.flight_number} and friends. */
    private static final String PREFIX = "transfer.leg";

    private TransferLogistics() {
    }

    /**
     * The flight this ride is timed around, in the shape its own endpoints demand — {@code null} on a drive that
     * touches no airport ({@code kind} null), and {@code null} too when that shape's questions came back empty.
     * Only the shape's own fields are read: an airport pickup never picks up a stray takeoff time.
     */
    static FlightDetails flight(BookingFields fields, int legIndex, FlightDetails.Kind kind) {
        if (kind == null) {
            return null;
        }
        String flightNumber = answer(fields, legIndex, "flight_number");
        return switch (kind) {
            case ARRIVAL -> arrival(flightNumber, answer(fields, legIndex, "flight_departure_airport"),
                    moment(answer(fields, legIndex, "flight_arrival_time")));
            case DEPARTURE -> departure(flightNumber, answer(fields, legIndex, "destination_airport"),
                    moment(answer(fields, legIndex, "flight_takeoff_time")));
        };
    }

    /** Nothing answered at all is no flight; a partly answered one is kept as far as it goes. */
    private static FlightDetails arrival(String flightNumber, String airport, LocalDateTime landsAt) {
        return flightNumber == null && airport == null && landsAt == null ? null
                : new FlightDetails.Arrival(flightNumber, airport, landsAt);
    }

    private static FlightDetails departure(String flightNumber, String airport, LocalDateTime leavesAt) {
        return flightNumber == null && airport == null && leavesAt == null ? null
                : new FlightDetails.Departure(flightNumber, airport, leavesAt);
    }

    /** The room the driver asks for — a hotel start, or a hotel-to-airport ride; {@code null} otherwise. */
    static String roomNumber(BookingFields fields, int legIndex) {
        return answer(fields, legIndex, "room_number");
    }

    /**
     * The collection time the customer asked for at checkout — asked only on a ride leaving a hotel for an
     * airport. It is not a wish kept beside the arrangement: what they ask for is what is scheduled, so this
     * <em>is</em> the ride's pickup time. {@code null} when the question was not asked or not answered, and
     * the ride's own booked time stands instead.
     */
    static LocalDateTime hotelPickupTime(BookingFields fields, int legIndex) {
        return moment(answer(fields, legIndex, "hotel_pickup_time"));
    }

    /** The first non-blank answer to this ride's question, trimmed — the fields are asked once, of one slot. */
    private static String answer(BookingFields fields, int legIndex, String suffix) {
        if (fields == null) {
            return null;
        }
        String code = PREFIX + legIndex + "." + suffix;
        return fields.fields().stream()
                .filter(field -> code.equals(field.code()))
                .flatMap(field -> field.answers().stream())
                .map(BookingFields.Answer::value)
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .findFirst()
                .orElse(null);
    }

    /** An ISO local date-time answer as a moment; {@code null} when unanswered or malformed. */
    private static LocalDateTime moment(String value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
