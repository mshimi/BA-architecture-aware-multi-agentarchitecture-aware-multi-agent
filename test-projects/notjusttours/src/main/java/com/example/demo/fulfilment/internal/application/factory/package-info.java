/**
 * Minting — turning a paid order line into the booking it is owed.
 *
 * <p>Split out from the application root because it is one job with several parts, and the parts are only
 * ever used by each other: two factories, one per kind, and the three helpers they share. What arrives here
 * is a frozen order line; what leaves is a booking nobody has touched yet.
 *
 * <p>Only the two factories and the snapshot assembler are visible outside. The rest —
 * {@code ChargeShares}, {@code SnapshotMapping}, {@code TransferLogistics} — are package-private on purpose:
 * they are how minting is done, not something anyone else should be able to do a piece of.
 *
 * <p>{@code CreateBookingUseCase} deliberately stays in the parent package. It is the policy — walk the
 * lines, mint, save — and it is what the paid-order listener calls; the mapping is what lives here.
 */
package com.example.demo.fulfilment.internal.application.factory;
