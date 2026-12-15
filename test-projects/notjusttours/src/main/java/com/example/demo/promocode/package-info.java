/**
 * Promo codes — percentage discounts admins hand out for marketing, resolved at booking time.
 *
 * <p>The module owns the whole lifecycle: admins manage {@code travel agencies} (and their workers),
 * {@code street promoters}, and the {@code promo codes} attributed to them (single codes or printed
 * batches per worker), each optionally constrained by a travel-date range, a booking window, a service
 * type and a specific supplier — every rule that is set must pass. Redemptions are recorded per order so
 * a code's use reveals which worker / promoter sourced the client (attribution for commission and
 * marketing statistics; payout math is deliberately out of scope for now).
 *
 * <p>The <strong>only</strong> public API is {@link com.example.demo.promocode.PromoCodeProvider} — the
 * discount-resolution port a booking flow calls with the departure details and the code the customer
 * typed. Everything else (admin management, queries, redemption recording) is internal: the admin HTTP
 * surface lives inside the module under {@code /api/admin/**}.
 */
package com.example.demo.promocode;
