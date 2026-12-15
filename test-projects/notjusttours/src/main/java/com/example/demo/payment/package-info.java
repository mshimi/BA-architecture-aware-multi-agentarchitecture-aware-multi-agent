/**
 * Payments — turns an order's frozen amount into a Stripe checkout session and reports the outcome.
 *
 * <p>Public surface: {@link com.example.demo.payment.PaymentGateway} (create / cancel a checkout session — a
 * <em>port call</em> the booking module makes) and {@link com.example.demo.payment.PaymentEvent}
 * (Succeeded / Failed — events the booking module listens for). The module depends only on {@code shared}; it
 * never depends on or listens to {@code booking}, so the dependency stays one-directional and no cycle forms.
 *
 * <p>Implementation: {@code StripePaymentGateway} opens a Stripe <strong>embedded</strong> Checkout Session
 * ({@code ui_mode=embedded}) and returns its client secret; {@code StripeWebhookController}
 * ({@code POST /api/public/payments/stripe/webhook}, public + CSRF-exempt) verifies Stripe's signature and drives
 * the Succeeded / Failed events. Session records + the one-shot {@code settle(...)} guard on
 * {@code PaymentTransaction} make webhook redeliveries idempotent. Secrets come from {@code stripe.secret-key} /
 * {@code stripe.webhook-secret}.
 *
 * <h2>Shape</h2>
 * Deliberately flat: at this size ({@code internal} holds one adapter set around one provider), layer
 * directories would add ceremony without insight — the module's real abstraction is the
 * {@code PaymentGateway} port at the root, and everything under {@code internal} is Stripe plumbing
 * behind it. Revisit if a second provider ever lands.
 */
package com.example.demo.payment;
