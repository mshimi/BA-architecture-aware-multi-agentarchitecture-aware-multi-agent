package com.example.demo.cart.internal.cart.domain;
import com.example.demo.cart.TransferWay;

import com.example.demo.cart.BookingFields;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The cross-field windows for the built-in per-leg transfer time fields (see {@link TransferContextualFields}),
 * anchored on each leg's frozen service date/time ({@link TransferWay#date()} + {@link TransferWay#time()}):
 * <ul>
 *   <li><b>flight_arrival_time</b> / <b>flight_takeoff_time</b> — at or after the leg's service time, at most
 *       {@value #MAX_HOURS_AFTER_SERVICE} hours after it.</li>
 *   <li><b>hotel_pickup_time</b> — strictly before the same leg's takeoff time, at most
 *       {@value #MAX_HOURS_BEFORE_TAKEOFF} hours before it (skipped while the takeoff answer is blank/unparseable —
 *       that field's own validation covers it).</li>
 * </ul>
 *
 * <p>Blank or type-invalid values are skipped — required + per-type validation ({@link BookingFields.Field#valid()})
 * owns those; these rules only judge parseable values. Pure domain, null-tolerant, no persistence / I/O.
 */
public final class TransferContextualTimeRules {

    private static final Pattern LEG_TIME_CODE = Pattern.compile(
            "^transfer\\.leg(\\d+)\\.(flight_arrival_time|flight_takeoff_time|hotel_pickup_time)$");

    /**
     * How long after the leg's service time a flight may be — also the lead time
     * {@link TransferContextualFields} seeds a takeoff with, so the seeded value sits at the edge of this window
     * rather than outside it.
     */
    public static final long MAX_HOURS_AFTER_SERVICE = 3;

    private static final long MAX_HOURS_BEFORE_TAKEOFF = 8;

    private static final Duration MAX_AFTER_SERVICE = Duration.ofHours(MAX_HOURS_AFTER_SERVICE);
    private static final Duration MAX_BEFORE_TAKEOFF = Duration.ofHours(MAX_HOURS_BEFORE_TAKEOFF);

    private TransferContextualTimeRules() {
    }

    /** True when every parseable time answer sits inside its window; blank/unparseable values are skipped. */
    public static boolean satisfied(List<TransferWay> ways, BookingFields fields) {
        if (fields == null || ways == null || ways.isEmpty()) {
            return true;
        }
        return fields.fields().stream().allMatch(field -> satisfied(ways, fields, field));
    }

    private static boolean satisfied(List<TransferWay> ways, BookingFields all, BookingFields.Field field) {
        if (field.code() == null) {
            return true;
        }
        Matcher matcher = LEG_TIME_CODE.matcher(field.code());
        if (!matcher.matches()) {
            return true;
        }
        int legIndex = Integer.parseInt(matcher.group(1));
        if (legIndex >= ways.size()) {
            return true; // a field for a leg that no longer exists — nothing to check against
        }
        LocalDateTime value = parse(singleValue(field));
        if (value == null) {
            return true; // blank / type-invalid: required + type validation cover it
        }
        return switch (matcher.group(2)) {
            case "flight_arrival_time", "flight_takeoff_time" -> withinAfterService(ways.get(legIndex), value);
            case "hotel_pickup_time" -> beforeTakeoff(all, legIndex, value);
            default -> true;
        };
    }

    /** serviceDT &le; value &le; serviceDT + {@value #MAX_HOURS_AFTER_SERVICE}h. */
    private static boolean withinAfterService(TransferWay way, LocalDateTime value) {
        if (way == null || way.date() == null || way.time() == null) {
            return true;
        }
        LocalDateTime service = LocalDateTime.of(way.date(), way.time());
        return !value.isBefore(service) && !value.isAfter(service.plus(MAX_AFTER_SERVICE));
    }

    /** takeoff − {@value #MAX_HOURS_BEFORE_TAKEOFF}h &le; pickup &lt; takeoff; skipped without a parseable takeoff. */
    private static boolean beforeTakeoff(BookingFields all, int legIndex, LocalDateTime pickup) {
        String takeoffCode = "transfer.leg" + legIndex + ".flight_takeoff_time";
        LocalDateTime takeoff = all.fields().stream()
                .filter(field -> takeoffCode.equals(field.code()))
                .findFirst()
                .map(field -> parse(singleValue(field)))
                .orElse(null);
        if (takeoff == null) {
            return true;
        }
        return pickup.isBefore(takeoff) && !pickup.isBefore(takeoff.minus(MAX_BEFORE_TAKEOFF));
    }

    /** The contextual fields are PER_BOOKING — a single answer slot. */
    private static String singleValue(BookingFields.Field field) {
        return field.answers().isEmpty() ? null : field.answers().get(0).value();
    }

    private static LocalDateTime parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
