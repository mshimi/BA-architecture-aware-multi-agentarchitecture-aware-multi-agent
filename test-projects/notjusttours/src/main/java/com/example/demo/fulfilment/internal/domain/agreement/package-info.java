/**
 * The agreement — one paid purchase, by one customer, under one {@code BKG-} reference.
 *
 * <p>{@link com.example.demo.fulfilment.internal.domain.agreement.Booking} is the aggregate root and the only
 * way in: nothing outside this module loads a trip or a ride on its own. It carries the two axes the whole
 * module is filtered on — {@code AgreementStatus} (does the purchase still exist) and {@code BookingState} (how
 * the work on it stands) — the money totals with their histories, and what actually passed between us and the
 * customer.
 *
 * <p>Deliberately holds no rules about what was SOLD. Whether a trip may be cancelled, what a cancellation
 * comes to, whether a ride may move to the next supplier state — none of that is here. The booking asks, and
 * the concern packages answer.
 */
package com.example.demo.fulfilment.internal.domain.agreement;
