# cart — Improvement Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 13 module-root files reviewed here + 82 via the layer docs · docs-only review, no code changed_
_Scope: consolidated README for the whole `cart` module. Layer findings live in [cart.md](cart.md) (`internal/cart/**`, 40 files) and [order-shared.md](order-shared.md) (`internal/order/**`, `internal/shared/**`, `internal/external/**`, 42 files incl. booking-side context). The 13 module-root contract files (`package-info` + 12 public records/ports) were reviewed directly for this file — findings `F#` below._

All paths relative to `src/main/java/com/example/demo/`.

## Purpose

The `cart` module is the checkout side of the commerce flow: the shopping **Cart** (guest + customer, hold-based items with frozen quotes) and the checkout **Order** (promo, currency, booking fields, payment orchestration against the `payment` module). It ends at PAID — `OrderEvent.Paid` is the outbound fulfilment signal, and the `fulfilment` module pulls the frozen `PaidOrder` snapshot back through the read-only `PaidOrders` port. The module root is also the platform's **shared snapshot vocabulary**: `BookingFields`, `Party`, the `Breakdown` family, `PickupSnapshot`, `CancellationSnapshot`, `TransferWay` are persisted as JSON by both cart items and fulfilment aggregates. Storefront callers reach it via `/api/cart/**` and `/api/orders/**`; it consumes `security`'s `GuestAuthenticated` (guest-cart merge) and `payment`'s `PaymentEvent`s, and never depends on `fulfilment` (no cycle).

**Note on the restructure:** the cart/order/checkout implementation was extracted from `booking` into this top-level module mid-review. Both layer docs adapted their scope to the new location (see their scope headers); a residue of the move is that many class-level Javadocs and all nine gateway bean names still say "booking module" — written up as cart.md D4, order-shared.md I22 and F2 below.

## Current-state map

```
cart/
├── package-info.java              # accurate post-restructure (rare — see CC-8)
├── OrderEvent.java                # sealed, id-only payloads; Paid = fulfilment signal
├── PaidOrder.java / PaidOrders.java   # frozen settled snapshot + read-only port
├── BookingFields.java, Party.java, Breakdown.java, ExcursionBreakdown.java,
│   TransferBreakdown.java, MarkedUpPrice.java, TransferWay.java,
│   PickupSnapshot.java, CancellationSnapshot.java   # frozen VOs shared with booking (JSON)
├── docs/                          # this review
└── internal/
    ├── cart/       (40) # Cart/CartItem aggregates, add/remove/fill/merge use cases,
    │                    #   storefront + (empty) admin controllers — covered by cart.md
    ├── order/      (22) # Order aggregate (@Version), checkout/payment/promo use cases,
    │                    #   expiry job, reconciliation, storefront controller — order-shared.md
    ├── external/    (9) # ACL gateways (catalog, transfers, geography, currency, markup,
    │                    #   promocode, customer, excursionref, payments) — order-shared.md
    ├── shared/      (3) # OwnerType, References, AreaTransferSnapshot — order-shared.md
    └── logging/     (1) # DomainFlowLogger event narrator
```

Notes: concrete public `…UseCase` classes (not root interfaces); no `@RestControllerAdvice` anywhere in the module (order controller has a local `@ExceptionHandler`, cart controller returns empty bodies); no queries layer — reads go through the aggregates + view assemblers; JPA only (no jOOQ); heavy `jsonb` persistence (10 JSON columns on `cart_items`).

## Top 5 priorities

The two layer docs contain six HIGHs, all on the money path. Ranked by (likelihood × customer impact):

| # | Sev | Finding | Where |
|---|-----|---------|-------|
| 1 | HIGH | Superseding an order never cancels its live Stripe session — a displaced order stays payable; the late webhook is then refused, so the customer is charged and gets nothing (and may pay the replacement too) | [order-shared.md A1](order-shared.md#a1-high-superseding-an-order-never-cancels-its-live-stripe-session) |
| 2 | HIGH | Concurrent checkout double-submit defeats the single-holder rule — two payable orders over the same cart rows → double charge, double fulfilment | [order-shared.md A2](order-shared.md#a2-high-concurrent-checkout-double-submit-defeats-the-single-holder-rule) |
| 3 | HIGH | Late-webhook policy ("ops refund") and startup reconciliation contradict each other — a refunded customer can still be auto-fulfilled on the next restart | [order-shared.md A3](order-shared.md#a3-high-late-webhook-policy-and-startup-reconciliation-contradict-each-other-refund--auto-fulfil) |
| 4 | HIGH | Paid-order settlement is recomputed from **live** FX at fulfilment time instead of frozen at payment — delayed fulfilment ledgers figures that don't match the charge | [order-shared.md D5](order-shared.md#d5-high-paid-order-settlement-is-recomputed-from-live-fx-at-fulfilment-time-not-frozen-at-payment) |
| 5 | HIGH | Cart rules are enforced only in memory — concurrent adds bypass duplicate/limit checks, and whole-cart saves silently lose concurrent updates to booking data | [cart.md A1](cart.md#a1-high-cart-rules-are-enforced-only-in-memory--concurrent-adds-bypass-duplicatelimit-checks-and-whole-cart-saves-lose-concurrent-updates) |

The sixth HIGH — [order-shared.md A4](order-shared.md#a4-high-charge-path-currency-conversion-silently-falls-back-to-unconverted-when-a-rate-is-missing) (charge-path conversion silently falls back to "unconverted", i.e. the raw number in the wrong currency) — misses the table only because the currency module actively maintains the every-active-currency-has-a-rate invariant; its `convertOrThrow` fix is S-effort and should ride along with #4.

Runner-up MEDs worth scheduling together: the Stripe-inside-transaction restructure (order-shared A13), the missing cart index + unbounded `cart_items` growth pair (cart.md I4 + I5), and the transfer/promo re-validation gaps at the pay gate (order-shared A8 + A9).

## Contract (module root) findings

The 12 public records/ports + `package-info` are the module's API surface and the snapshot vocabulary booking persists — reviewed directly here; nobody else covered them.

### What's already good

- `package-info.java` is accurate post-restructure — the ends-at-PAID boundary, the `PaidOrders` pull-back and the no-cycle rationale all match the code. One of the few current module package-infos in the codebase (contrast CC-8).
- The booking↔cart edge is the model inter-module contract: id-only `OrderEvent.Paid` (sized for the `event_publication` column, `OrderEvent.java:7-11`) + read-only `PaidOrders.snapshot` returning a fully frozen `PaidOrder` — no live-aggregate exposure, exhaustive sealed `Item` dispatch (`PaidOrder.java:23`).
- `BookingFields` derives `filled()`/`valid()`/`complete()` from the frozen definition + answers instead of storing them, so completeness can never go stale (`BookingFields.java:22-23`); the prefill seeding rule (lead traveller slot only) is precisely documented *and* implemented (`BookingFields.java:60-76`).
- Sealed hierarchies wherever a consumer must dispatch — `Breakdown` (with a matching Jackson discriminator for the JSON round-trip, `Breakdown.java:15-19`), `PaidOrder.Item`, `OrderEvent` — so a new service kind is a compile error for every consumer.

### Findings

#### Logic & correctness

##### F1 [LOW] `PaidOrder.TransferItem.supplierId` is ambiguous for a mixed-supplier round trip — the contract never says which leg it is
- **Where:** `cart/PaidOrder.java:28-29` (Javadoc: "The supplier serving this line"), `:46-48` (one `supplierId` beside `List<TransferWay> ways`, each way carrying its own `supplierId` — `cart/TransferWay.java:21`)
- **Problem:** Booking consumes this snapshot and posts the *whole journey's* cost against the single item-level supplier; its Javadoc had to guess ("the outbound leg's" — see booking/docs/booking.md D3, which explicitly asks the cart side to answer). The contract is where the guarantee (or the per-leg data) belongs, and today it is silent — if legs can ever be priced by different suppliers, the return-leg supplier accrues no payable.
- **Fix:** Document the invariant on `Item.supplierId` ("for transfers, equals every way's `supplierId`; mixed-supplier journeys are not produced") and assert it where the snapshot is assembled (`internal/order/application/PaidOrdersAdapter`) — or drop the item-level field for transfers and let consumers read the ways.
- **Effort:** S

##### F2 [LOW] Contract factories enforce almost no invariants — impossible values are representable
- **Where:** `cart/Party.java:37-39` (`of` accepts negative `adults`, unbounded/negative child ages), `cart/MarkedUpPrice.java:17-22` (`of` accepts a null or negative percentage), `cart/TransferBreakdown.java:20-22` (`of` accepts ROUND_TRIP with one way, ONE_WAY with two, or duplicate legs), `cart/ExcursionBreakdown.java:42-48` (no guard that the offer saving ≤ the excursion gross — a negative `grandTotal` is representable), `cart/CancellationSnapshot.java:35` (`Tier` accepts a refund percent outside 0–100)
- **Problem:** These records are the frozen money/party vocabulary persisted by two modules, but every real guard lives in the web layer's bean validation (`internal/cart/web/inputs/AddToCartInput`). Any non-web caller — a listener, admin tooling, a fixture — can mint a snapshot that is arithmetically wrong and freeze it into `jsonb` for good. The canonical constructors must stay open for the Jackson round-trip, but the factories are the module's own API and check nothing.
- **Fix:** Cheap factory/compact-constructor guards: `adults >= 0` and `pax() > 0` in `Party.of`; non-null, `>= 0` percentage in `MarkedUpPrice.of`; direction/leg-count + distinct-legs consistency in `TransferBreakdown.of`; non-negative `excursionFinal` in `ExcursionBreakdown.of`; `0..100` in `Tier`.
- **Effort:** S

#### Organization

##### F3 [MED] `PickupSnapshot` exposes `geography.LocationType` in the frozen contract, contradicting its own independence claim
- **Where:** `cart/PickupSnapshot.java:3` (import), `:16` (record component), claim at `:9-13` ("never geography's own type … so the cart and order stay independent of the geography module and its later changes")
- **Problem:** The snapshot exists precisely to decouple frozen cart/order/booking rows from the geography module — its Javadoc says so — yet the `type` component *is* `geography.LocationType`. Both cart items and booking aggregates persist this record as JSON, so historical rows in **two** modules now encode a foreign module's enum constant names: renaming a `LocationType` constant breaks deserialization of frozen data everywhere, and every contract consumer imports a geography type. This is the deeper sibling of order-shared.md I20 (`GeographyGateway.PickupInfo` leaks the same enum at the gateway level) — deeper because this one is persisted.
- **Fix:** Mirror the enum in the cart root (e.g. nested `PickupSnapshot.Kind` with identical constant names so existing JSON deserializes unchanged), map at `GeographyGateway`, and fix I20 with the same type.
- **Effort:** S

#### Readability

##### F4 [LOW] Root Javadocs still narrate the pre-split world — wrong owner module, links to internal types, "excursion-only" `BookingFields`
- **Where:** `cart/CancellationSnapshot.java:9-12` ("owned by the booking module"; `{@link CommercialsRefs}` — an internal type, unresolvable from the root), `cart/PickupSnapshot.java:9-10` ("owned by the booking module"), `cart/TransferWay.java:11` (`{@link TransferCartItem}` — internal) and `:15-16` ("A booking-local copy"), `cart/Breakdown.java:9` (`{@link CartItem}` — internal), `cart/BookingFields.java:15` ("The **excursion's** custom booking fields, frozen onto an {@link ExcursionCartItem}" — yet `PaidOrder.TransferItem` carries `BookingFields transferFields`, `cart/PaidOrder.java:48`, and `TransferCartItem` persists one)
- **Problem:** The module root is the first thing a consumer reads; five files either attribute ownership to a module that no longer owns them or `{@link}` internal types a root-level reader cannot resolve, and `BookingFields` under-describes its own scope (it is also the transfer contextual-fields container). Same family as cart.md D4 (internal cart classes) and order-shared.md I22 (all nine gateways) — one sweep should cover all three batches.
- **Fix:** s/booking module/cart module/; replace internal `{@link}`s with `{@code}` names; generalize the `BookingFields` opening sentence to both service kinds.
- **Effort:** S

### Minor items (uncurated)

- `cart/TransferWay.java:3-5` — three same-package imports (`CancellationSnapshot`, `PickupSnapshot`, `TransferBreakdown`), a leftover of the package move.
- `cart/Party.java:71-80` — `equals` is order-sensitive over children's ages (`[5,7]` ≠ `[7,5]`), and cart duplicate detection keys on party equality — reordered ages count as a new selection. Sorting ages on construction would make the duplicate rule multiset-based.
- `cart/CancellationSnapshot.java:26-31` — `refundPercentFor` picks the highest *threshold* met and the Javadoc calls that "the most generous tier"; true only if tiers are monotonic (more notice ⇒ higher refund), which nothing validates on the frozen copy.
- `cart/MarkedUpPrice.java:38` — no newline at end of file.

## Cross-cutting items affecting this module

- **CC-1 (authorization):** *positive on both halves* — every `/api/cart/**` endpoint derives the owner from the verified principal (`cart/internal/cart/web/CartStorefrontController.java:186-197`) and every `/api/orders/**` read/mutation owner-scopes via `findByIdAndOwner`/`findByReferenceAndOwner` + `customerId(actor)` (`cart/internal/order/web/OrderStorefrontController.java:85,96,157,164,174`). No missing ownership check found anywhere in the module.
- **CC-2 (error contract):** the cart storefront discards `Result` failure detail into empty-body 409/404s (`CartStorefrontController.java:121,145,166,179` — cart.md W2); the order side adds the codebase's fourth duplicated `ErrorResponse` record with a controller-local `@ExceptionHandler` instead of a module advice (`OrderStorefrontController.java:191-223,244`); no `@RestControllerAdvice` exists in the module.
- **CC-3 (unbounded pagination):** the storefront "my orders" list is entirely unpaginated (`OrderStorefrontController.java:171-178`).
- **CC-4 (schema management):** `cart_items` carries 10 `jsonb` columns and a `columnDefinition` default hack for `extended_count` (`cart/internal/cart/domain/CartItem.java:173-177`); `orders.version` uses the same hack (`cart/internal/order/domain/Order.java:52-54`); the module's hottest query has no supporting index and `order_items.order_item_id` is an unindexed FK (`db/create.sql:9,100` — cart.md I4); supersede correctness depends on `order_items` having **no** unique constraint, guaranteed only by ddl-auto inference (`Order.java:127-131`).
- **CC-7 (test shape):** comparatively well tested (six `AddCartItem*` suites, `PaymentSettlementTest`, `PromoDiscountTest`, `OrderReconcileTest`, `CheckoutFlowIntegrationTest`, `OrderPaymentFulfilmentIntegrationTest`, gateway tests under `src/test/java/com/example/demo/cart/`), but every integration test is `@SpringBootTest`-shaped; untested: `MergeGuestCartUseCase`, `ExpireStaleOrdersJob`, `OrderCartRemovalListener`, the supersede flow, the `InitiatePaymentUseCase` gates; the cart-limit rules are untestable until cart.md D2's config factory exists. The root contract records have no direct unit tests except via the settlement/breakdown suites.
- **CC-8 (stale docs):** the module `package-info.java` is accurate (positive exception); the staleness is class-level and pervasive — all nine gateways + their bean names still say "booking" (order-shared.md I22), cart domain/application Javadocs (cart.md D4), and five of the twelve root contract files (F4 here).
- **CC-9 (dead/unwired):** `cart/internal/cart/web/CartAdminController.java:10-13` is an empty registered controller scaffold; the `cart_configs` table + `CartConfigRepositoryAdapter.save` path are unreachable dead machinery until cart.md D2 is fixed; `CartConfig.maxValue` is stored but never enforced (cart.md D1).

## Notes for the root summary

- Currency module: `ExchangeRateConverter`'s silent unconverted fallback (`currency/internal/queries/ExchangeRateConverter.java:34`) is a dangerous default for any money-moving caller — a strict variant should exist module-side (root cause of order-shared A4).
- Payment module: `StripePaymentGateway.reconcile` hits Stripe before consulting the local transaction record (`payment/internal/StripePaymentGateway.java:134-147`) — pairs badly with the unbounded stranded-order work list (order-shared I16); also consider recording refunds so reconciliation can detect them (order-shared A3).
- A platform-wide idempotency-key convention for money-moving POSTs (`/checkout`, `/{id}/payment`) would close the double-submit class generically (order-shared A2).
- Geography module: `geography.LocationType` leaks into this module twice — persisted in the root contract (F3) and via `GeographyGateway.PickupInfo` (order-shared I20); one mirrored enum fixes both.
- Booking module cross-reference: booking/docs/booking.md D3 asked whether `PaidOrder.TransferItem.supplierId` matches every leg's supplier — the contract is silent (F1 here); the answer belongs on the cart side.
- `CatalogGateway.Quote.Prefill` and `ExcursionRefGateway.Prefill` are duplicate enums forcing duplicated resolver code (cart.md A5, order-shared I21) — one shared `Prefill` in the module root fixes both sides.
- The review brief's module map was stale: cart/order were extracted from `booking` into this module mid-review. Both layer docs adapted in place and now review the real locations; all three docs (plus this README) live under `cart/docs/` + `booking/docs/` — resolved, no further action.
