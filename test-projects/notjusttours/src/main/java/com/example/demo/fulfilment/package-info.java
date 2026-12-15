/**
 * The {@code fulfilment} module: what happens to a sale <strong>after the money is taken</strong> — supplier
 * arrangement, pickup, amendment, cancellation, completion, no-show — and the read surfaces over it.
 *
 * <p><strong>Status: live, and the only minter.</strong> This module was grown as a ground-up replacement for the
 * old {@code booking} module, ran beside it behind a switch, and took over at cutover; {@code booking} was deleted
 * once every downstream listener had been re-pointed here. There is no longer a second implementation, a gate, or
 * a rollback path — what is written here is what happens to every paid order.
 *
 * <h2>The one way in</h2>
 * {@code cart.OrderEvent.Paid} reaches {@code internal.application.listener.OrderPaidListener}, which pulls the
 * {@code cart.PaidOrder} snapshot through {@code internal.external.CartGateway} and mints one booking per paid
 * line. Nothing else creates a booking. The listener takes an advisory lock on the order before its
 * {@code existsByOrderId} check, so a redelivered {@code Paid} waits rather than minting a second set of bookings
 * under fresh references — which finance, keyed on those references, would post twice.
 *
 * <h2>What it owns</h2>
 * <ul>
 *   <li><strong>Its own tables</strong> — everything is {@code fulfilment_*}: {@code fulfilment_bookings} and its
 *       {@code fulfilment_trips} / {@code fulfilment_rides} services, plus the payment, admin-note and
 *       cost/sales-history children that hang off a booking.</li>
 *   <li><strong>Its own event contract</strong> — {@link com.example.demo.fulfilment.FulfilmentEvent}, a sealed
 *       interface, is the module's entire published API. Sealed on purpose: a listener switching over the contract
 *       is walked to a new variant by the compiler. Consumers today are {@code finance} (sale and cost accrual,
 *       cancellation settlement, no-show waiver, compensation), {@code credit} (cancellation refunds to store
 *       credit) and {@code email} (the booking confirmation off {@code BookingCreated}, the review invitation
 *       off {@code TripEvent.TripCompleted}). {@code review} deliberately does not listen: it PULLS through
 *       {@link com.example.demo.fulfilment.BookingReviewFacts} when the customer opens their review page (a
 *       completed trip is what makes a booking reviewable), and stamps the submitted total back through
 *       {@link com.example.demo.fulfilment.FulfilmentGateway#recordExcursionReviewed} — both one-directional
 *       {@code review → fulfilment}.</li>
 *   <li><strong>Its own routes</strong> — {@code /api/customer/fulfilment/bookings} and
 *       {@code /api/admin/fulfilment} (the bookings list + stats, the trips/rides day boards, the full
 *       booking detail, and every admin action including the composite cancellation).</li>
 * </ul>
 *
 * <h2>Announced per service, never per booking</h2>
 * Cancellations, completions, no-shows and compensations are all raised for one trip or one ride, each carrying its
 * own figures in its own currency. There is deliberately no whole-booking money event: a transfer booking's rides
 * settle with different companies in different currencies, so a sum across them would be a lie. Where the agreement
 * itself closed alongside a service, the event says so ({@code wholeBookingCancelled}).
 *
 * <p>Every action a booking can take, what each does step by step, and which events it fires:
 * {@code fulfilment/docs/actions.md}.
 *
 * <h2>Shape</h2>
 * {@code internal.domain} holds the aggregates and their invariants and depends on nothing outside itself;
 * {@code internal.application} holds the use cases that drive them; {@code internal.infrastructure} holds the
 * adapters that implement the ports those two declare; {@code internal.external} holds the outbound ports to other
 * modules ({@code cart}, {@code catalog}, {@code geography}, {@code supplier}); {@code internal.web} holds the read
 * surfaces. Everything stays under {@code internal} except the published event contract, the two inbound ports
 * ({@link com.example.demo.fulfilment.FulfilmentGateway}, {@link com.example.demo.fulfilment.BookingReviewFacts})
 * and {@link com.example.demo.fulfilment.BookingException}, {@link com.example.demo.fulfilment.TripException}
 * and {@link com.example.demo.fulfilment.RideException}.
 */
package com.example.demo.fulfilment;
