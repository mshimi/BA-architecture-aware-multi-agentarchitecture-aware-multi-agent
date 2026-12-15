# promocode — Module Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 34 module files + 6 test files reviewed (plus 6 cross-module call sites in cart/booking for context) · docs-only review, no code changed_

## Purpose

The module owns percentage promo codes end to end: admins manage travel agencies, their workers and street promoters (the unified `Partner`), mint single codes or printable 500-code batches attributed to a partner, and deactivate them; each code optionally carries a travel-date range, booking window, service type and supplier restriction (AND-combined). It exposes exactly two SPI ports: `PromoCodeProvider` (pure read — resolve a typed code into a `Result<Discount, Failure>` for one booking) consumed by cart's `ApplyPromoUseCase` through `cart/internal/external/PromocodeGateway`, and `PromoCodeRedemptions` (write — record consumption, idempotent per order) called by cart's `OrderPaymentListener` and `ReconcilePaidOrderUseCase` **after payment only**. It publishes no events and listens to none; the admin HTTP surface lives inside the module under `/api/admin/**`. Booking's cancel flow documents a future need to *reverse* redemptions via the same port — that operation does not exist yet.

## Current-state map

```
promocode/
├─ PromoCodeProvider.java      # SPI read port: code + booking context → Result<Discount, Failure> (7 reasons)
├─ PromoCodeRedemptions.java   # SPI write port: record(promoCodeId, orderId), idempotent per order
├─ package-info.java           # STALE: still claims Provider is the "only" public API (CC-8)
└─ internal/
   ├─ application/    # 4 concrete public @UseCase handlers (no root interfaces), nested-record commands,
   │                  #   @Transactional; RedeemPromoCodeHandler implements the write port
   ├─ domain/         # 3 aggregates (PromoCode, Partner, TravelAgency) + PromoCodeRedemption audit row;
   │                  #   NO events / AbstractAggregateRoot; plain-interface repo ports; sealed
   │                  #   PromoCodeException; Codes (normalize / SecureRandom generate, 32^8 space)
   ├─ infrastructure/ # 4 JpaRepository+adapter pairs; PromoCodeDiscountResolver implements the read port
   │                  #   (deliberately uncached, documented rationale)
   ├─ queries/        # PromoCodeQueriesHandler: JPA entities filtered/sorted/paged IN MEMORY (no jOOQ,
   │                  #   no JPQL projections, no caches); flat view records double as wire shapes
   └─ web/            # 3 admin @RestControllers (/api/admin/promo-codes|travel-agencies|street-promoters),
                      #   shared exhaustive PromoCodeErrors switch via per-controller @ExceptionHandler
                      #   (no @RestControllerAdvice); no storefront endpoints; no audience sub-packages
                      #   (admin-only, so the flat package is fine)
```

Tests (6 files): `PromoCodeTest` + `PartnerTest` (full domain rule matrix, plain JUnit), `PromoCodeHandlerTest` (Mockito), `PromoCodeModuleIntegrationTest` (`@ApplicationModuleTest`, every `Failure`, idempotent redemption), two `@SpringBootTest` MockMvc controller tests asserting statuses *and* error codes. No concurrency coverage.

## Top 5 priorities

| # | Sev | Finding | Where |
|---|-----|---------|-------|
| 1 | HIGH | `redeem()` is an unguarded, unversioned `count++` — lost updates undercount, and `maxRedemptions` is never enforced at write time | [domain.md D1](domain.md#d1-high-redemption-counting-is-lost-update-prone-and-uncapped-at-write-time) |
| 2 | HIGH | `record()` re-validates nothing at payment time — a code applied at checkout is honored and counted hours later even if deactivated or exhausted; the cap is a soft limit with an unbounded overshoot window | [application.md A1](application.md#a1-high-recording-a-redemption-re-checks-neither-the-cap-nor-active) |
| 3 | MED | No `release()` operation, though booking's cancel flow documents needing it — cancelled paid orders permanently consume codes and inflate partner attribution | [application.md A2](application.md#a2-med-no-release-operation--a-documented-consumer-needs-one-and-cancelled-orders-skew-attribution-forever) |
| 4 | MED | Idempotency guard is check-then-act; a webhook/reconcile race hits the unique index and rolls back the caller's PAID-marking transaction instead of no-opping | [application.md A3](application.md#a3-med-the-idempotency-guard-is-check-then-act-the-losers-rollback-takes-the-payment-marking-with-it) |
| 5 | MED | `POST /{agencyId}/workers/{workerId}/deactivate` never checks the worker belongs to the agency (or is a worker at all) | [queries-web.md W1](queries-web.md#w1-med-worker-deactivation-ignores-the-agency-in-the-path) |

A verified non-finding worth stating: the "superseded / never-paid order holds a redemption" risk pattern does **not** occur here. Redemption is recorded exclusively after payment (`OrderPaymentListener.java:58-59`, `ReconcilePaidOrderUseCase.java:56-57` are the only `record` call sites); applying a code at checkout consumes nothing, so abandoned, expired and superseded orders never touch a code's count. The real exposure runs the other way — no re-validation between apply and pay (priority 2) and no reversal after cancellation (priority 3).

## Cross-cutting items affecting this module

- **CC-1** — All three admin controllers rely solely on the global `/api/admin/**` path rule; `@CurrentAdmin` binds identity only for audit columns (`promocode/internal/web/PromoCodeAdminController.java:50-51`). No `PERM_*` checks; tolerable here since every admin is equally privileged and the module has no ownership concept (W1 is a parent-scope check, not an authz gap).
- **CC-2** — Another module-local `ErrorResponse` duplicate (`promocode/internal/web/PromoCodeErrors.java:82`); no `MethodArgumentNotValidException` handler, so `@NotBlank`/`@Min` violations bypass the `{code,message}` contract entirely (all three controllers use `@Valid`).
- **CC-3** — Agencies, workers and promoters lists are fully unpaginated (`TravelAgencyAdminController.java:56-59,93-96`, `StreetPromoterAdminController.java:50-53`); the codes list is the codebase's positive counterexample with `Math.clamp(size, 1, 200)` (`PromoCodeAdminController.java:82`).
- **CC-4** — The constraints the module's correctness leans on (`ux_promo_codes_code`, `ux_promo_redemptions_order`) exist only via entity `@Index` under `ddl-auto` plus hand-maintained `db/create.sql:46-47`; `promo_codes` has no `version` column (`create.sql:47`), which is exactly what D1 needs changed; free-text columns are default `varchar(255)` (W3).
- **CC-7** — One of the better-tested modules (6 files, full rule matrix, module + MockMvc tests) but web tests are `@SpringBootTest` (no `@WebMvcTest`) and the redemption concurrency paths (D1/A3) have zero coverage.
- **CC-8** — `promocode/package-info.java:11-14` claims `PromoCodeProvider` is "the only public API" and redemption recording is "internal … wired to booking later"; both stale since `PromoCodeRedemptions` became the second public port, live-wired to cart's payment listener. `PromoCodeProvider.java:23` repeats the stale "wired to booking later".

## Notes for the root summary

- Cart does not re-run promo resolution at payment initiation (already tracked in `cart/docs/order-shared.md:70`); promocode-side hardening (A1/D1/I1) bounds the damage but only the cart-side gate can stop an exhausted code before money moves.
- Cart's `ApplyPromoUseCase` evaluates **only** `ExcursionCartItem` lines and hardcodes `ServiceType.EXCURSIONS` (`PromocodeGateway.excursionDiscount`), so a `TRANSFERS`-restricted promo code can never apply anywhere — either wire transfer lines or stop admins from minting `TRANSFERS` codes.
- The storefront promo endpoint (`POST /api/.../orders/{id}/promo`, cart module) has no rate limiting; combined with 4-char custom codes and a failure enum that confirms code existence (`CODE_NOT_FOUND` vs the rest), code enumeration is feasible — limiter belongs to cart/security.
- Redemption reversal EXISTS: the public port `PromoCodeRedemptions.reverse(orderId)` is implemented in `RedeemPromoCodeHandler` (idempotent via the `stands()` guard, releases the redeemed-count slot, keeps the audit row as a reversal stamp). What still lacks is the fulfilment-side cancel flow that calls it — the contract is agreed and waiting. (Corrected 2026-09-05; this row previously claimed the contract was still open.)
