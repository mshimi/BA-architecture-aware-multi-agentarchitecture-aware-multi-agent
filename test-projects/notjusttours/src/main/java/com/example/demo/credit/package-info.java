/**
 * Customer store credit, kept as a ledger.
 *
 * <p>Money reaches a customer two ways: a cancellation refund, which is their own money coming back, and
 * goodwill, which is ours and given. That one distinction decides everything else — a refund never expires and
 * can be asked for in cash; a gift lapses on a date and can only ever be spent with us. Nothing else needs to
 * be stored to know which is which.
 *
 * <h2>How it is arranged</h2>
 *
 * <ul>
 *   <li>An <strong>account</strong> per customer, which is the boundary two racing checkouts contend on.</li>
 *   <li><strong>Lots</strong> — a lot is never partly spent. Spending part of one splits it and the remainder
 *       becomes a new lot the old one names, so a balance is a sum over open rows rather than an arithmetic
 *       over history.</li>
 *   <li><strong>Movements</strong> — append-only, one row per act, each with an idempotency key and a
 *       database trigger that refuses to let it be edited. Modulith redelivers, so "this ran twice" is
 *       ordinary; a mutated history would not be.</li>
 * </ul>
 *
 * <p>A mistake is corrected by a compensating entry, never by editing the entry that was wrong — which is why
 * the ledger can answer "what did we think at the time?" as well as "what is true now".
 *
 * <h2>What other modules may ask</h2>
 *
 * {@link com.example.demo.credit.CustomerCreditAccount} — a balance, for display. Cart reserves through its
 * own {@code CreditReservations} interface, which this module implements: cart owns the contract so the
 * dependency runs credit → cart and the two do not close a cycle.
 *
 * <p>Everything else arrives as an event. A paid or dead order settles or gives back a hold; money fulfilment
 * says a customer is owed comes back onto the lots that funded the booking, keeping their source, so a gift
 * returns as a gift. The one outbound event is {@link com.example.demo.credit.CreditEvent.OperatorReviewNeeded}
 * — a call for a human on the situations the ledger records correctly but cannot resolve on its own; routine
 * traffic publishes nothing, because the movement log is the durable record.
 */
package com.example.demo.credit;
