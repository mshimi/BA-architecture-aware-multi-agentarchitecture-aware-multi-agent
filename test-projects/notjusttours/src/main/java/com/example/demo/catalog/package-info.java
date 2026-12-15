/**
 * The {@code catalog} module: the excursion master data the platform sells, and everything that decides what an
 * excursion <em>costs</em> and whether it is <em>sellable today</em>.
 *
 * <p>Two aggregates sit side by side under {@code internal/domain}:
 *
 * <ul>
 *   <li>{@link com.example.demo.catalog.internal.domain.excursion.Excursion Excursion} — identity, slug and type,
 *       supplier, publication lifecycle, cost currency, transfer policy, media, editorial content and
 *       {@code excursionref} classification, party-size / duration / child-admission constraints, cancellation and
 *       children policies, ownership and audit. Edits arrive as command records and are gated by a
 *       publish-readiness checklist; failures are the typed
 *       {@link com.example.demo.catalog.internal.domain.excursion.ExcursionException}.</li>
 *   <li>{@link com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials ExcursionCommercials} —
 *       the commercials subdomain: price rules, schedules, offers and stop-sales, assembled per excursion. It
 *       segregates the read-only {@code Quoting} role (what a departure costs) from {@code CommercialsManagement}
 *       (what an admin may change), so pricing a booking cannot mutate anything.</li>
 * </ul>
 *
 * <p>Beside them, {@link com.example.demo.catalog.internal.domain.live.LiveExcursion LiveExcursion} is a
 * denormalised projection — one row per publicly sellable excursion, rebuilt by the recompute service, whose mere
 * existence is the storefront's visibility predicate — and {@code internal/domain/logs} holds four immutable
 * history logs (content, cancellation and children policies, area transfers).
 *
 * <p><strong>Public API</strong> — four types in this package, nothing else:
 *
 * <ul>
 *   <li>{@link com.example.demo.catalog.BookingPricing} — the SPI {@code cart} and {@code booking} price a
 *       booking through, addressed by slug, returning supplier NET plus the commercial reference ids to record.</li>
 *   <li>{@link com.example.demo.catalog.ExcursionCardQueries} and
 *       {@link com.example.demo.catalog.ExcursionSnapshotQueries} — live-card and snapshot reads for other
 *       modules.</li>
 *   <li>{@link com.example.demo.catalog.ExcursionEvent} (sealed, several members carrying VO snapshots) and
 *       {@link com.example.demo.catalog.CommercialsEvent} (deliberately id-only — it drives cache eviction and
 *       live recompute, so it stays small enough for the Modulith event table).</li>
 *   <li>Inbound SPIs this module <em>consumes</em> when present:
 *       {@link com.example.demo.catalog.ExcursionRatingSource} (review figures),
 *       {@link com.example.demo.catalog.ExcursionReviewFacts} and
 *       {@link com.example.demo.catalog.SoldSeatsProvider}.</li>
 * </ul>
 *
 * <p>Everything else lives under {@code internal}: 73 mostly single-method {@code @UseCase} classes
 * ({@code application/usecases}), a jOOQ-only read side ({@code queries}), 36 controllers in audience packages
 * ({@code web/admin|storefront|supplier}), and Caffeine-cached JPA adapters ({@code infrastructure}). Foreign
 * types enter only through the six anti-corruption gateways in {@code internal/external} — supplier, geography,
 * excursionref, markup, currency and favorites.
 *
 * <p>Outbound, this module also <em>implements</em> one foreign SPI: {@code markup}'s
 * {@link com.example.demo.markup.ExcursionTitleSource} (see {@code internal/queries}), which names the excursions a
 * markup rule points at. It is declared over there, not here, because catalog already depends on markup for
 * pricing and the reverse import would close a module cycle.
 */
package com.example.demo.catalog;
