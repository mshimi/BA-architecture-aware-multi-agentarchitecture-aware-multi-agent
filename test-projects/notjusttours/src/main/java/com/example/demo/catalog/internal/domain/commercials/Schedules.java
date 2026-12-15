package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.catalog.internal.domain.commercials.schedule.Schedule;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Gathers all of an excursion's schedules — active and closed — for the commercials aggregate. Capacity changes
 * happen by adding (more seats) or deactivating (fewer) schedules — their seats sum — so there is no per-date
 * override here; closing specific departures is the stop-sale entity's job. Callers go through
 * {@link ExcursionCommercials} rather than reading schedules directly.
 */
final class Schedules {

    private final List<Schedule> schedules;

    Schedules(List<Schedule> schedules) {
        this.schedules = new ArrayList<>(schedules);
    }

    void add(Schedule schedule) {
        schedules.add(schedule);
    }

    Optional<Schedule> find(UUID scheduleId) {
        return schedules.stream().filter(s -> s.id().equals(scheduleId)).findFirst();
    }

    List<Schedule> active() {
        return schedules.stream().filter(Schedule::isActive).toList();
    }

    List<Schedule> all() {
        return List.copyOf(schedules);
    }

    /**
     * The de-duplicated, ascending set of start times any active schedule produces on {@code date} — the day's
     * candidate departure slots, before stop-sales and pricing are considered.
     */
    List<LocalTime> slotsOn(LocalDate date) {
        TreeSet<LocalTime> slots = new TreeSet<>();
        for (Schedule schedule : active()) {
            if (schedule.runs(date)) {
                slots.addAll(schedule.departures().times());
            }
        }
        return new ArrayList<>(slots);
    }

    /**
     * A slot's supply, split by the producing schedules' capacity kind — because the two sides are drawn down
     * against different scopes: {@code perDeparture} seats against the slot's own holds, {@code pooled} seats
     * against the whole DAY's holds (a pooled schedule shares one pool over all its start times).
     */
    record SeatSupply(int perDeparture, int pooled) {

        static final SeatSupply NONE = new SeatSupply(0, 0);

        int total() {
            return perDeparture + pooled;
        }

        SeatSupply plus(Schedule schedule, int seats) {
            return schedule.capacity() instanceof com.example.demo.catalog.internal.domain.commercials.schedule.Capacity.Pooled
                    ? new SeatSupply(perDeparture, pooled + seats)
                    : new SeatSupply(perDeparture + seats, pooled);
        }
    }

    /**
     * The seats actually bookable for {@code (date, slot)} at the instant {@code now} — the additive sum of each
     * active schedule's window-aware contribution (a schedule adds its seats only while its own booking window
     * allows it), split by capacity kind. Supply only; seats already sold are not subtracted here.
     */
    SeatSupply bookableSeats(LocalDate date, LocalTime slot, Instant now, ZoneId zone) {
        SeatSupply supply = SeatSupply.NONE;
        for (Schedule schedule : active()) {
            OptionalInt seats = schedule.seatsFor(date, slot, now, zone);
            if (seats.isPresent()) {
                supply = supply.plus(schedule, seats.getAsInt());
            }
        }
        return supply;
    }

    /** The id of an active schedule that bookably produces {@code (date, slot)} at {@code now}, if any. */
    Optional<UUID> bookableScheduleId(LocalDate date, LocalTime slot, Instant now, ZoneId zone) {
        for (Schedule schedule : active()) {
            if (schedule.seatsFor(date, slot, now, zone).isPresent()) {
                return Optional.of(schedule.id());
            }
        }
        return Optional.empty();
    }

    /**
     * The base seats produced at {@code (date, slot)} across active schedules, split by capacity kind —
     * <em>ignoring</em> each schedule's release (booking-window) gating. Used to show availability that is
     * not yet bookable.
     */
    SeatSupply producedSeats(LocalDate date, LocalTime slot) {
        SeatSupply supply = SeatSupply.NONE;
        for (Schedule schedule : active()) {
            if (schedule.produces(date, slot)) {
                supply = supply.plus(schedule, schedule.seats());
            }
        }
        return supply;
    }

    /** The id of an active schedule that produces {@code (date, slot)} — ignoring the release window, if any. */
    Optional<UUID> producingScheduleId(LocalDate date, LocalTime slot) {
        for (Schedule schedule : active()) {
            if (schedule.produces(date, slot)) {
                return Optional.of(schedule.id());
            }
        }
        return Optional.empty();
    }

    /**
     * The furthest date the excursion can still be booked, anchored at {@code today} — the latest of each active
     * schedule's {@link Schedule#lastAvailableDate last available date}. Empty when the excursion is open-ended (any
     * active schedule runs with no horizon and no end, so booking never closes) or when nothing is upcoming.
     */
    Optional<LocalDate> lastAvailableDate(LocalDate today) {
        LocalDate latest = null;
        for (Schedule schedule : active()) {
            if (schedule.isOpenEnded()) {
                return Optional.empty(); // an open-ended schedule ⇒ the excursion has no fixed last date
            }
            LocalDate end = schedule.lastAvailableDate(today).orElse(null);
            if (end != null && (latest == null || end.isAfter(latest))) {
                latest = end;
            }
        }
        return Optional.ofNullable(latest);
    }
}
