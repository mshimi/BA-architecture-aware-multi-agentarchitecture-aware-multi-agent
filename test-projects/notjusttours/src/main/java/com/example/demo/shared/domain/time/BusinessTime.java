package com.example.demo.shared.domain.time;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * The business's own wall clock — <strong>Egypt</strong> ({@code Africa/Cairo}) — and the way to read any
 * <em>other</em> zone's wall clock from the same {@link Clock}.
 *
 * <p>Schedules, offers and cancellation policies speak local wall time ("departs 09:00", "free until 48 h
 * before") and local calendar days ("bookable from the 5th"). Before this class, each read used whatever
 * clock was nearest — departure instants were anchored at UTC ({@code Schedule}), "today" came from the
 * server's default zone, and fulfilment's deadline maths ran on the injected UTC {@link Clock} — so every
 * lead-time and cancellation cutoff drifted 2–3 hours in the customer's favour (audit finding A3). Every
 * "what time/day is it for selling and running excursions?" read goes through here instead.
 *
 * <p><strong>Two flavours, and the difference decides money.</strong>
 *
 * <ul>
 *   <li>{@link #now(Clock)} / {@link #today(Clock)} — the <em>business's</em> wall clock. Correct for anything
 *       about the operation itself: when a nightly job runs, what "today" means on an admin screen, how a date
 *       is stamped on a document. Egypt is where the business is, whatever it happens to be selling.</li>
 *   <li>{@link #now(Clock, ZoneId)} / {@link #today(Clock, ZoneId)} — the <em>product's</em> wall clock, for
 *       every decision measured against a product's local time: a lead-time cutoff, a cancellation deadline, an
 *       amendment window. A trip departing 09:00 in Hurghada and one departing 09:00 in Palma have deadlines
 *       three hours apart, and only these two methods can tell them apart.</li>
 * </ul>
 *
 * <p>This class used to say the single zone was deliberate, and that "if a second region ever onboards, the
 * zone becomes a property of the product's city". That is what happened: {@code geography.City} carries a zone,
 * an excursion may override its city's, and the resolved zone is frozen onto the booking at purchase so a later
 * edit can never move a sold deadline. {@link #ZONE} remains the business's own zone and the fallback for a
 * product whose zone cannot be resolved — it is not a default anybody should be relying on for new products.
 *
 * <p>{@link Instant}-based logic never needs this class — instants are zone-free. Use it exactly where a
 * {@link LocalDate} or {@link LocalDateTime} meets "now".
 */
public final class BusinessTime {

    /**
     * The zone id as a compile-time string — what {@code @Scheduled(zone = …)} needs, since annotation
     * values must be constants. {@link #ZONE} is derived from it, so the two can never disagree.
     */
    public static final String ZONE_ID = "Africa/Cairo";

    /** Where the business is, and where its products ran when there was only one region: Egypt (DST since 2023). */
    public static final ZoneId ZONE = ZoneId.of(ZONE_ID);

    private BusinessTime() {
    }

    // There are deliberately NO no-argument today()/now() here. They existed, and every call was a
    // hidden read of the system clock that no test could pin — the exact disease this class was written
    // to cure. Callers hold the application Clock (root-package TimeConfig) and pass it in.

    /** The given clock's instant read as the <strong>business's</strong> wall time. */
    public static LocalDateTime now(Clock clock) {
        return LocalDateTime.ofInstant(Instant.now(clock), ZONE);
    }

    /** The given clock's instant read as the <strong>business's</strong> calendar day. */
    public static LocalDate today(Clock clock) {
        return LocalDate.ofInstant(Instant.now(clock), ZONE);
    }

    /**
     * The given clock's instant read as wall time <strong>in {@code zone}</strong> — "what time is it where this
     * product runs?". A {@code null} zone falls back to {@link #ZONE} rather than throwing: the callers are
     * deadline checks on live bookings, and refusing to answer would turn a missing zone into a failed
     * cancellation.
     */
    public static LocalDateTime now(Clock clock, ZoneId zone) {
        return LocalDateTime.ofInstant(Instant.now(clock), zone == null ? ZONE : zone);
    }

    /** The given clock's instant read as the calendar day <strong>in {@code zone}</strong>; see {@link #now(Clock, ZoneId)}. */
    public static LocalDate today(Clock clock, ZoneId zone) {
        return LocalDate.ofInstant(Instant.now(clock), zone == null ? ZONE : zone);
    }

    /**
     * The instant a local wall-clock moment resolves to <strong>in {@code zone}</strong> — "09:00 where it
     * departs from" as a point on the timeline.
     *
     * <p>Uses {@link LocalDateTime#atZone} semantics for the two awkward days of the year: a time that does not
     * exist (the spring-forward gap) moves forward by the gap, and a time that happens twice (autumn) resolves to
     * the earlier of the two. Both are the conservative choice here — they make a cutoff fire no later than the
     * customer would expect.
     */
    public static Instant instantAt(LocalDateTime localMoment, ZoneId zone) {
        return localMoment.atZone(zone == null ? ZONE : zone).toInstant();
    }
}
