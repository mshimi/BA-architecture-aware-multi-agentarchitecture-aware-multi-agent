package com.example.demo.support.internal.queries;

/**
 * Lean counts for the admin console's support notification badge — polled cheaply (no rows). {@code awaitingAdmin} is
 * the "needs a reply" figure that drives the badge; {@code open} is the total open backlog.
 */
public record InboxStatsView(long open, long awaitingAdmin) {
}
