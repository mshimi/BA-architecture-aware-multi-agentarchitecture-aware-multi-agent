package com.example.demo.catalog.internal.domain.commercials.schedule;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * The set of start times a schedule runs at on each running day — an ascending, de-duplicated set of
 * {@link LocalTime}. Separate from capacity (a start time is just "when a departure leaves"). A schedule needs
 * at least one.
 */
public final class Departures {

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final List<LocalTime> times; // ascending, immutable

    private Departures(List<LocalTime> times) {
        this.times = times;
    }

    /** Build from parsed times, ordering and de-duplicating them. At least one is required. */
    public static Departures of(List<LocalTime> times) {
        if (times == null || times.isEmpty()) {
            throw new CommercialsException.InvalidSchedule("a schedule needs at least one start time");
        }
        return new Departures(List.copyOf(new TreeSet<>(times)));
    }

    /** Build from canonical "HH:mm" strings (parses + validates each). At least one is required. */
    public static Departures parse(List<String> times) {
        if (times == null || times.isEmpty()) {
            throw new CommercialsException.InvalidSchedule("a schedule needs at least one start time");
        }
        List<LocalTime> parsed = new ArrayList<>(times.size());
        for (String raw : times) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            try {
                parsed.add(LocalTime.parse(raw.trim(), HHMM));
            } catch (DateTimeParseException e) {
                throw new CommercialsException.InvalidSchedule("invalid start time: " + raw);
            }
        }
        return of(parsed);
    }

    /** The start times in ascending order (immutable). */
    public List<LocalTime> times() {
        return times;
    }

    /** The start times as canonical "HH:mm" strings, ascending. */
    public List<String> values() {
        return times.stream().map(HHMM::format).toList();
    }

    /** Whether the given time is one of the departures. */
    public boolean has(LocalTime slot) {
        return times.contains(slot);
    }
}
