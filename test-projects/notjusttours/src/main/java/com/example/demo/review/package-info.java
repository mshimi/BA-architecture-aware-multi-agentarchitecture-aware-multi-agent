/**
 * The {@code review} module: customer reviews of fulfilled bookings, opened <strong>lazily</strong> when the
 * customer first visits their review page and filled in by them — per-point ratings plus an overall rating,
 * and a platform ("Not Just Tours") rating with an optional website comment on every review.
 *
 * <p><strong>Aggregate:</strong> {@code Review} — one row per reviewable subject: an excursion booking as a
 * whole ({@code legIndex} 0), or each leg of a transfer booking (legs can have different suppliers and
 * vehicles, so each is rated on its own). The {@code (booking_reference, leg_index)} pair is unique — the
 * idempotency guard for the lazy registration. Review points are frozen onto the row at registration;
 * later admin edits to the point catalog never change what a customer was asked.
 *
 * <p><strong>Registration is pull-based, not event-driven.</strong> There is no completion event to listen
 * for: {@code OpenExcursionReviewUseCase} asks fulfilment through its public
 * {@code fulfilment.BookingReviewFacts} port whether the booking's trip is COMPLETED (and whose it is, and
 * which excursion/supplier were frozen on it), and opens the row on the spot. On submit the overall rating
 * is stamped back through {@code fulfilment.FulfilmentGateway.recordExcursionReviewed}. Both calls run
 * {@code review → fulfilment} only — fulfilment never imports review, so no module cycle. Transfer legs
 * walk the same seam since 2026-09-06: {@code OpenTransferReviewUseCase} pulls
 * {@code BookingReviewFacts.transferSubject} and opens one row per completed leg, with the points scoped
 * to the leg's route by transferref (a transfer submit stamps nothing back — deliberate).
 *
 * <p><strong>Display is double-gated:</strong> the customer consents at submit (default no), and the admin
 * publishes — a non-consented review can never be made public. Free text additionally passes admin
 * moderation; ratings always count into the aggregates regardless.
 *
 * <p><strong>Public API:</strong> {@code ReviewQueries} (stats and reads), {@code ReviewEvent} (module
 * events; {@code Opened} has no consumer yet — under lazy registration it fires while the customer is
 * already on the form, so a future invitation email must not hang off it), {@code ReviewException},
 * {@code ReviewedService}. Design history in {@code docs/} and {@code docs/tasks/plans/ReviewModule.md}.
 */
package com.example.demo.review;