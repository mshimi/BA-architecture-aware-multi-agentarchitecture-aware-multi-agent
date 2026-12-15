package com.example.demo.catalog.internal.domain.commercials.pricing;

/**
 * Raw input for one {@link GroupBracket} of a Private price rule: the inclusive pax range ({@code paxTo} {@code null}
 * = open upper end) and its two price parts — {@code basePrice} (the flat whole-group amount, required) and
 * {@code pricePerPerson} (a per-head rate, optional; blank/null = none). Amounts are decimal strings, parsed in the
 * excursion's currency. The sort order is derived from the canonical pax ordering at build time, not supplied here.
 */
public record GroupBracketInput(int paxFrom, Integer paxTo, String basePrice, String pricePerPerson) {}
