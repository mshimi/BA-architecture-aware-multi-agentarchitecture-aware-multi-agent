package com.example.demo.catalog.internal.domain.commercials.pricing;

import com.example.demo.shared.domain.money.Money;
import com.fasterxml.jackson.annotation.JsonAlias;

/**
 * The group price for a group-size range within a Private price rule. The whole group pays a flat
 * {@link #basePrice} for the range (the fixed vehicle/service cost), plus {@link #pricePerPerson} for every head:
 * {@code total = basePrice + pricePerPerson × pax} (see {@link #priceFor}). {@code paxTo} {@code null} means an open
 * upper end (e.g. 9+). A pure value — persisted as part of the price rule's JSON bracket list, so it must stay a
 * plain, JSON-serialisable record.
 *
 * <p>{@code basePrice} was previously named {@code flatPrice}; the {@link JsonAlias} keeps rows written under the old
 * key readable. {@code pricePerPerson} may be {@code null} on such legacy rows (flat-only) — {@link #priceFor} then
 * treats it as zero, so those rules keep pricing exactly as before.
 */
public record GroupBracket(
        int paxFrom,
        Integer paxTo,
        @JsonAlias("flatPrice") Money basePrice,
        Money pricePerPerson,
        int sortOrder) {

    /** Whether this bracket covers the given group size. */
    public boolean covers(int pax) {
        if (pax < paxFrom) {
            return false;
        }
        return paxTo == null || pax <= paxTo;
    }

    /** The bracket's price for {@code pax} heads: {@code basePrice + pricePerPerson × pax} (per-head part zero if unset). */
    public Money priceFor(int pax) {
        if (pricePerPerson == null || pricePerPerson.isZero()) {
            return basePrice;
        }
        return basePrice.add(pricePerPerson.multiply(pax)); // same currency by construction
    }
}
