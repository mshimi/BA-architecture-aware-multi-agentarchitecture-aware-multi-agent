package com.example.demo.fulfilment.internal.queries.admin;

/**
 * The bookings list's headline chips — counts over the whole table, not the current page. Work states
 * and the agreement axis counted separately, because they answer different questions and a cancelled
 * booking is usually still OPEN (the refund work is exactly what is open about it).
 */
public record AdminBookingStatsView(
        long total,
        long open,
        long closed,
        long blocked,
        long cancelledAgreements) {
}
