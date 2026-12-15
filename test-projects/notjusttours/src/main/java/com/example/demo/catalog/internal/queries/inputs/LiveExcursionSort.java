package com.example.demo.catalog.internal.queries.inputs;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Ordering for the live-excursions listing: an ordered list of {@link Order sort items} (each a {@link Field} plus a
 * {@link Direction}) — the first is the primary sort and the rest are tiebreakers. Built with the {@link Builder} so
 * a caller composes exactly the orders it wants, e.g.
 * {@code LiveExcursionSort.builder().priceLowToHigh().bookingCount().build()} (cheapest first, most-booked breaking
 * ties). Use {@link #empty()} for no ordering (the query falls back to its default order).
 */
public class LiveExcursionSort {

    private final List<Order> orders;

    private LiveExcursionSort(List<Order> orders) {
        this.orders = List.copyOf(orders);
    }

    /** No ordering — the query falls back to its default order. */
    public static LiveExcursionSort empty() {
        return new LiveExcursionSort(List.of());
    }

    /** A fresh {@link Builder}. */
    public static Builder builder() {
        return new Builder();
    }

    /** The ordered sort items — never {@code null}; empty means "default order". Primary first, then tiebreakers. */
    public List<Order> orders() {
        return orders;
    }

    /** Whether no ordering was requested. */
    public boolean isEmpty() {
        return orders.isEmpty();
    }

    /** One ordering item: a {@link Field} and the {@link Direction} to sort it by. */
    public record Order(Field field, Direction direction) {
        public Order {
            Objects.requireNonNull(field, "sort field must not be null");
            Objects.requireNonNull(direction, "sort direction must not be null");
        }
    }

    /** The sortable columns of the live listing. */
    public enum Field {
        /** Effective from-price (after-offer price when an offer applies, else the list price). */
        PRICE,
        /** Booking count. */
        BOOKING_COUNT,
        /** Review count. */
        REVIEW_COUNT,
        /** Average rating. */
        RATING,
        /** Excursion duration in minutes. */
        DURATION
    }

    /** Sort direction. */
    public enum Direction {
        ASC,
        DESC
    }

    /** Builds a {@link LiveExcursionSort} by appending orders in priority order (first added = primary sort). */
    public static class Builder {

        private final List<Order> orders = new ArrayList<>();

        /** Append {@code field} sorted {@code direction}, after any previously added orders. */
        public Builder by(Field field, Direction direction) {
            orders.add(new Order(field, direction));
            return this;
        }

        /** Cheapest first ({@code PRICE} ascending). */
        public Builder priceLowToHigh() {
            return by(Field.PRICE, Direction.ASC);
        }

        /** Most expensive first ({@code PRICE} descending). */
        public Builder priceHighToLow() {
            return by(Field.PRICE, Direction.DESC);
        }

        /** Most booked first ({@code BOOKING_COUNT} descending). */
        public Builder bookingCount() {
            return by(Field.BOOKING_COUNT, Direction.DESC);
        }

        /** Most reviewed first ({@code REVIEW_COUNT} descending). */
        public Builder reviewCount() {
            return by(Field.REVIEW_COUNT, Direction.DESC);
        }

        /** Highest rated first ({@code RATING} descending). */
        public Builder rating() {
            return by(Field.RATING, Direction.DESC);
        }

        /** Shortest first ({@code DURATION} ascending). */
        public Builder durationShortToLong() {
            return by(Field.DURATION, Direction.ASC);
        }

        public LiveExcursionSort build() {
            return new LiveExcursionSort(orders);
        }
    }
}
