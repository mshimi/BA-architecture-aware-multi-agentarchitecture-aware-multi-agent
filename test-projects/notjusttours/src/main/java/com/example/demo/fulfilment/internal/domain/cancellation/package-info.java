/**
 * Calling something off, and what that costs.
 *
 * <p>{@code CancellationPolicy} is the ladder frozen onto a service when it was sold — deadlines, not
 * durations, so a trip that moves cannot silently re-open a window that had closed. {@code CancellationRequest}
 * is what the caller supplies: when, who, in what capacity, why. {@code Cancellation} is the record left
 * behind. {@code CancellationSettlement} is what the act came to, in the shape the booking needs to announce it.
 *
 * <p><strong>There is no longer a "kind" of cancellation.</strong> Every one follows the policy in force at
 * that moment; a special condition is arranged by changing the policy first — two deliberate, separately
 * audited acts instead of one act carrying a flag.
 */
package com.example.demo.fulfilment.internal.domain.cancellation;
