package com.example.demo.catalog.internal.domain.commercials.kernel;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The set of departure time slots a commercial entity applies to, held as canonical {@code "HH:mm"} strings in
 * ascending order. Empty means "applies at every slot". A value object — trimmed, format-validated,
 * de-duplicated and ordered at construction ({@link #of}); {@link #reconstitute} trusts already-stored values.
 *
 * <p>Persisted directly as a {@code jsonb} column via {@code @JdbcTypeCode(JSON)}: it (de)serializes as a plain
 * JSON array of the {@code "HH:mm"} strings ({@link #values()} is the {@code @JsonValue}, {@link #reconstitute}
 * the {@code @JsonCreator}), so the stored shape is a bare array — not wrapped in an object.
 */
public final class StartTimes {

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final List<String> values; // canonical, ascending, immutable

    private StartTimes(List<String> values) {
        this.values = values;
    }

    /**
     * Build the set from raw input: blanks are dropped, each remaining entry must be a valid 24-hour
     * {@code "HH:mm"} time (normalised to two-digit form), duplicates removed, result sorted. An empty or
     * all-blank input yields the empty set (applies at every slot). A malformed time → {@link
     * CommercialsException.InvalidPriceRule}.
     */
    public static StartTimes of(List<String> times) {
        if (times == null || times.isEmpty()) {
            return new StartTimes(List.of());
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String raw : times) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            try {
                seen.add(LocalTime.parse(raw.trim(), HHMM).format(HHMM));
            } catch (DateTimeParseException e) {
                throw new CommercialsException.InvalidPriceRule("invalid start time: " + raw);
            }
        }
        List<String> out = new ArrayList<>(seen);
        out.sort(null); // canonical HH:mm sorts chronologically
        return new StartTimes(List.copyOf(out));
    }

    /** Rebuild from stored data (DB / JSON), trusting it is already canonical. */
    @JsonCreator
    public static StartTimes reconstitute(List<String> values) {
        return new StartTimes(values == null ? List.of() : List.copyOf(values));
    }

    /** The start times in canonical ascending order (an immutable copy); also the JSON representation. */
    @JsonValue
    public List<String> values() {
        return values;
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    /** Whether the given start time is allowed. An empty set matches every slot. */
    public boolean matches(String startTime) {
        return values.isEmpty() || values.contains(startTime);
    }
}
