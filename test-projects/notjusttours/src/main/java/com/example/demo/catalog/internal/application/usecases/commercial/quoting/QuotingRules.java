package com.example.demo.catalog.internal.application.usecases.commercial.quoting;

import com.example.demo.shared.domain.time.BusinessTime;
import java.time.LocalDate;

/**
 * The rules that parameterize a quoting calculation — how the storefront pricing/availability is worked out for a
 * given caller:
 *
 * <ul>
 *   <li>{@code applyOffer} — whether the best applicable offer is folded into the returned price;</li>
 *   <li>{@code applyRelease} — whether the release (booking-window / lead-time) gating is enforced, i.e. whether a
 *       departure that is not yet bookable is hidden;</li>
 *   <li>{@code ignorePublished} — whether an unpublished excursion is still quoted (an admin preview); customers
 *       only ever see published excursions;</li>
 *   <li>{@code bookingDate} — the reference date the booking is quoted as of (drives the booking windows).</li>
 * </ul>
 *
 * <p>{@link #forCustomer()} is the fixed live storefront view (offers applied, release enforced, published only,
 * as of today). {@link #forAdmin(boolean, boolean, boolean, LocalDate)} lets an admin choose each rule freely —
 * e.g. preview raw list prices, show departures that are not yet released, quote an unpublished excursion, or
 * quote as of a future booking date. A {@code null} {@code bookingDate} defaults to today.
 */
public final class QuotingRules {

    private final boolean applyOffer;
    private final boolean applyRelease;
    private final boolean ignorePublished;
    private final LocalDate bookingDate;

    private QuotingRules(boolean applyOffer, boolean applyRelease, boolean ignorePublished, LocalDate bookingDate) {
        this.applyOffer = applyOffer;
        this.applyRelease = applyRelease;
        this.ignorePublished = ignorePublished;
        this.bookingDate = java.util.Objects.requireNonNull(bookingDate,
                "quoting needs its reference date — pass the business day the caller's clock says it is");
    }

    /**
     * The live customer view: best offer applied, only bookable + published departures, quoted as of
     * {@code today} — the business day read from the caller's clock ({@code BusinessTime.today(clock)}),
     * never from a hidden static one.
     */
    public static QuotingRules forCustomer(LocalDate today) {
        return new QuotingRules(true, true, false, today);
    }

    /** The admin view — every rule is the admin's choice; a {@code null} {@code bookingDate} means today. */
    public static QuotingRules forAdmin(boolean applyOffer, boolean applyRelease, boolean ignorePublished,
            LocalDate bookingDate, LocalDate today) {
        return new QuotingRules(applyOffer, applyRelease, ignorePublished,
                bookingDate == null ? today : bookingDate);
    }

    public boolean applyOffer() {
        return applyOffer;
    }

    public boolean applyRelease() {
        return applyRelease;
    }

    public boolean ignorePublished() {
        return ignorePublished;
    }

    public LocalDate bookingDate() {
        return bookingDate;
    }
}