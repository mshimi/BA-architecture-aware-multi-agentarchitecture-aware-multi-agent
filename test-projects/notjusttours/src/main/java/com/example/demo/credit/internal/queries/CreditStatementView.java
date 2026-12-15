package com.example.demo.credit.internal.queries;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A customer's credit, as a statement rather than a number.
 *
 * <p>A balance alone cannot answer the questions people actually ask. <em>Where did this come from? Why is
 * some of it not spendable? What happened to the €40 I had in March?</em> The ledger holds all of that, and
 * this is the shape it reaches a screen in.
 *
 * <p>Two lists because they answer different questions. {@link #lots} is the position — what is here now, what
 * each piece can do, when it lapses. {@link #entries} is the history — what happened, in order, including the
 * things that left no position behind: a lot that expired, a hold released when a checkout was abandoned.
 * Showing only the first makes money seem to vanish; showing only the second makes the reader do arithmetic.
 */
public record CreditStatementView(

        /** What is spendable right now, one figure per currency the customer holds. Never summed here. */
        List<MoneyView> balances,

        /**
         * The same, converted into the currency asked for.
         *
         * <p>For display, never for promising. A currency with no rate today is simply left out of it, and
         * what can actually be spent is settled when the money is held, at the rates recorded then.
         */
        MoneyView spendable,

        /** Whether the account is frozen — spending, holding and cashing out refuse while it is. */
        boolean blocked,

        /** When the current freeze began — {@code null} while usable, or on a freeze older than the stamp. */
        Instant blockedSince,

        List<LotView> lots,

        List<EntryView> entries) {

    public record MoneyView(BigDecimal amount, String currency) {
    }

    /**
     * One piece of money, and what may be done with it.
     *
     * <p>{@code refundable} and {@code expiresAt} both follow from {@code source} and are sent anyway, because
     * a screen should not have to know the rule to render the answer: a gift can be spent with us and never
     * cashed out, the customer's own money back from a cancellation can be cashed out and never lapses.
     */
    public record LotView(UUID id, MoneyView amount, MoneyView held, String source, String state,
            boolean refundable, Instant expiresAt, String bookingReference, Instant grantedAt,
            boolean fromASplit) {
    }

    /**
     * One thing that happened.
     *
     * <p>Most entries are ledger movements; a freeze and its lifting appear here too (kind {@code BLOCK} /
     * {@code UNBLOCK}), with a {@code null} amount — they move no money, and inventing a zero would make
     * them sum. A renderer must treat a missing amount as "nothing to show", not as zero.
     *
     * @param converted what it came to in the currency the customer was transacting in, where that differed —
     *                  recorded at the time, never recomputed, so an FX question is settled from the record
     *                  rather than from today's rate
     */
    public record EntryView(Instant at, String kind, MoneyView amount, MoneyView converted,
            String bookingReference, String reason) {
    }
}
