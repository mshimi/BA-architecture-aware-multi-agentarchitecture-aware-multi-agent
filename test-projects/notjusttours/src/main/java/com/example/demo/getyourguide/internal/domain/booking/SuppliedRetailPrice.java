package com.example.demo.getyourguide.internal.domain.booking;

import com.example.demo.getyourguide.internal.domain.product.pricing.RetailQuote;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * What GetYourGuide says it charged the traveller, exactly as received: an ISO 4217 code that may
 * be a currency this platform does not model, and integer minor units per category line.
 * The Supplier API forbids failing a booking because of this figure, so it is kept next to the
 * frozen quote for reconciliation instead of being validated against it.
 */
public record SuppliedRetailPrice(String currency, List<Line> lines, long totalMinor, boolean deviates) {
    public SuppliedRetailPrice {
        if (currency == null || currency.isBlank()) throw new IllegalArgumentException("Supplied currency is required");
        currency = currency.strip().toUpperCase();
        lines = lines == null ? List.of() : List.copyOf(lines);
        if (totalMinor < 0 || lines.stream().anyMatch(Objects::isNull)) throw new IllegalArgumentException("Supplied prices must be complete and nonnegative");
    }

    /** One category line: the per-ticket price in minor units and how many tickets carry it. */
    public record Line(TicketCategory category, int count, Integer groupSize, long unitMinor) {
        public Line {
            Objects.requireNonNull(category, "Category is required");
            if (count < 1 || unitMinor < 0) throw new IllegalArgumentException("Supplied line needs a positive count and a nonnegative unit price");
        }
    }

    /** Builds the wire figures from a platform quote, e.g. for a request that echoes our own prices. */
    public static SuppliedRetailPrice of(RetailQuote quote) {
        var currency = quote.currency();
        var lines = quote.lines().stream().map(line -> new Line(line.category(), line.count(), line.groupSize(),
                minor(line.unitRetailPrice().amount(), currency.fractionDigits()))).toList();
        return new SuppliedRetailPrice(currency.name(), lines, minor(quote.total().amount(), currency.fractionDigits()), false);
    }

    /** The same figures marked as differing from the frozen quote; the caller decides that. */
    public SuppliedRetailPrice deviating() { return new SuppliedRetailPrice(currency, lines, totalMinor, true); }

    /** True when the supplied currency, total or any category unit differs from the frozen quote. */
    public boolean differsFrom(RetailQuote quote) {
        var scale = quote.currency().fractionDigits();
        if (!currency.equals(quote.currency().name()) || totalMinor != minor(quote.total().amount(), scale)) return true;
        var expected = quote.lines().stream().sorted(Comparator.comparing(x -> x.category().name())).map(line ->
                line.category().name() + ":" + line.count() + ":" + minor(line.unitRetailPrice().amount(), scale)).toList();
        var supplied = lines.stream().sorted(Comparator.comparing(x -> x.category().name())).map(line ->
                line.category().name() + ":" + line.count() + ":" + line.unitMinor()).toList();
        return !expected.equals(supplied);
    }

    private static long minor(java.math.BigDecimal amount, int scale) {
        return amount.movePointRight(scale).longValueExact();
    }

    /** Sum of the supplied lines, for callers that build the record from wire items. */
    public static long total(List<Line> lines) {
        return lines.stream().mapToLong(line -> line.unitMinor() * line.count()).sum();
    }
}
