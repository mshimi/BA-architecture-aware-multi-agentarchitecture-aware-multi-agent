# transfers — Module Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 95 files reviewed · docs-only review, no code changed_
_Layer docs: [domain.md](domain.md) · [application.md](application.md) · [infrastructure.md](infrastructure.md) · [queries-web.md](queries-web.md)_

## Purpose

The transfers module owns the **standalone transfer product**: one `SupplierTransfer` aggregate per supplier (config with cancellation policy / booking window / currency, a fleet of `SupplierVehicle`s based on `transferref` reference vehicles, and priced `Trip`s between `geography` areas), plus the `transfer_lives` storefront projection kept in step by an event-driven recompute and a daily sweep. It is called by **admins** (`/api/admin/transfers/**`), **suppliers** (`/api/supplier/transfer/**`, scoped via `@CurrentSupplier`), and the **public storefront** (`/api/public/transfers/search`, quote assembly with per-supplier markup + display-currency conversion). It **publishes** the sealed `TransfersEvent` hierarchy (id-only records) and exposes the `TransferPricing` SPI — consumed by the cart module's `TransferGateway` to freeze a NET quote onto a cart item. It **consumes** supplier / transferref / geography events for reconciliation and reads supplier, transferref, geography, currency, and markup through five anti-corruption gateways.

## Current-state map

```
transfers/
├─ TransfersEvent, TransfersException, TransferPricing   (module-root API; sealed, id-only events)
├─ package-info.java                 ⚠ still says "scaffolding only" (CC-8)
└─ internal/
   ├─ domain/
   │  ├─ suppliertransfer/          SupplierTransfer aggregate + Trips/SupplierVehicles VOs, config,
   │  │                             CancellationPolicy (JSON via @JdbcTypeCode), soft-delete via @SQLRestriction
   │  ├─ vehicle/                   SupplierVehicle entity + state/features VOs, VehicleReferenceCheck port
   │  └─ live/                      TransferLive projection row + plain repository port
   ├─ application/
   │  ├─ usecases/                  concrete-public-UseCase style; template base SupplierTransferUseCase;
   │  │  {create,config,trip,vehicle}  all @Transactional, Result<_, TransfersException>
   │  ├─ listeners/                 supplier/area/refvehicle reconciliation (⚠ Result failures swallowed)
   │  ├─ listeners/live/            TransfersEvent → projection recompute (exhaustive sealed switch)
   │  ├─ live/                      TransferLiveFactory (sellability), RecomputeService, daily 01:30 sweep,
   │  │                             5 Spring-Data "source read" interfaces (layer deviation, see A8)
   │  └─ quote/                     TransferQuoteService — storefront search + markup + FX (public class)
   ├─ infrastructure/
   │  ├─ repositories/              Jpa + adapter pairs for the two domain ports
   │  └─ external/                  Supplier/Currency/Geography/Markup/TransferRef gateways (good ACL quality;
   │                                Markup batch is order-contract-verified; no batch on transferref/geography)
   ├─ queries/                      JPQL scalar projections (no jOOQ, no caches); TransfersQueries = admin-only
   │                                reader; TransferLiveQueries + TransferPricingHandler = storefront/SPI reads;
   │                                pagination clamped to 100 server-side
   └─ web/                          TransfersExceptionAdvice (has MethodArgumentNotValid handler — best in repo),
      {admin,storefront,supplier}   thin controllers, per-audience input records (admin/supplier duplicated),
                                    supplier slice is write-only (no reads)
```

## Top 5 priorities

| # | Sev | Finding | Where |
|---|-----|---------|-------|
| 1 | HIGH | Duplicate-LIVE race: no partial unique index on `transfer_lives(trip_id) WHERE state='LIVE'`; concurrent recomputes mint two LIVE rows and every later quote/recompute for that trip 500s | [I1 — infrastructure.md](infrastructure.md) |
| 2 | HIGH | Currency change removes all trips without `TripRemoved` events — their LIVE rows stay publicly bookable at stale prices until the daily sweep | [D1 — domain.md](domain.md) |
| 3 | HIGH | `resetConfiguration` bypasses the currency invariant: EUR defaults land over trips still priced in the old currency (mixed-currency transfer) | [D2 — domain.md](domain.md) |
| 4 | HIGH | Supplier-transfer creation is check-then-act with no DB unique on `supplier_id`; a race bricks that supplier's entire transfers API (`IncorrectResultSizeDataAccessException` on every load) | [A1 — application.md](application.md) |
| 5 | MED | Suspended suppliers can stay on sale: reconciliation listeners swallow failures silently **and** the live factory/sweep never checks supplier state, so this drift can never self-heal | [A2 + A3 — application.md](application.md) |

Close behind: Q1/Q2 (booking-window math: server-TZ clock, null-`pickupAt` bypass on the `TransferPricing` SPI), A5/A6 (unrounded / mis-sorted storefront retail prices), W2 (unbounded `extras` on the public endpoint), W3 (suppliers cannot read their own data).

## Riskiest untested logic (CC-7 context — this module has ZERO tests)

`src/test/java/com/example/demo/transfers/` contains only `.gitkeep`. Everything above ships unverified; the paths where a regression costs money or availability, in order:

1. **`TransferPricingHandler.quote`** — the booking-path SPI the cart freezes prices from: window math, capacity math, NET mapping (`internal/queries/TransferPricingHandler.java`). A regression here writes wrong money into carts/orders.
2. **`TransferQuoteService`** retail math — markup application, FX conversion, cheapest-first ordering (`internal/application/quote/TransferQuoteService.java`); already carries two live defects (A5, A6).
3. **`TransferLiveFactory` + `TransferLiveRecomputeService`** — the sellability chain and create/refresh/remove idempotency that decide what the public can buy (`internal/application/live/`). The D1/I1 defects would both have been caught by a two-listener concurrency or currency-change scenario test.
4. **`SupplierTransfer` cascade invariants** — vehicle deactivate/retire → trip cascades, currency-change removal, duplicate-trip rejection, event emission per operation (`internal/domain/suppliertransfer/SupplierTransfer.java`); pure-JVM aggregate tests, cheapest to write first.
5. **`CancellationPolicy`** canonical-constructor invariants incl. the JSON-reload path (`internal/domain/suppliertransfer/CancellationPolicy.java`) — refund schedules are customer-facing money promises.

A pragmatic starter set: plain unit tests for 4 and 5 (no Spring), `@ApplicationModuleTest` slices for 3, and one Testcontainers-Postgres test for 1–2 (the JSON columns rule out H2 per the project's own test conventions).

## Cross-cutting items affecting this module

- **CC-1 (authorization):** No missing ownership check found — supplier routes derive `supplierId` exclusively from `@CurrentSupplier` (`internal/web/supplier/TransferVehicleSupplierController.java:65-119`) and use cases resolve children inside the caller's aggregate, so scoping is structural. The module still inherits the global gap: path-rule role gating only, `PERM_*` never checked.
- **CC-2 (error contract):** Module-local `ErrorResponse` duplicate at `internal/web/TransfersExceptionAdvice.java:50`; however transfers is the positive outlier — it is the only advice handling `MethodArgumentNotValidException` (`TransfersExceptionAdvice.java:42-47`) and no endpoint discards a `Result` failure. Module-specific wart: unknown child ids map to 400 not 404 (W1).
- **CC-3 (unbounded pagination):** `size` params without `@Max` at `internal/web/admin/TransferQueryAdminController.java:38,53,61` — but effectively mitigated by the server-side clamp to 100 (`internal/queries/TransfersQueriesHandler.java:199-203`). Real unbounded input is instead the public `extras` list (W2).
- **CC-4 (schema management):** The invariants this module needs are exactly the kind `ddl-auto` can't express: missing partial unique index on `transfer_lives` (I1), missing `supplier_id` uniques (I2, `db/create.sql:54-55`), nullable owning FKs (`create.sql:56,66`), JSON `cancellation_policy` columns (`create.sql:54,65`), and the status-check-constraint leak already being patched in `schema.sql:42-57`.
- **CC-7 (test shape):** Worst case in the codebase — zero tests for 95 files; see the risk ranking above.
- **CC-8 (stale docs):** `package-info.java:6-16` still declares the module "Scaffolding only for now … use cases, read models, pricing/commercials and events are yet to be designed" while all of it exists and is wired to production endpoints. Smaller drifts: `TransferLiveRecompute.java:12-14` ("stubbed"), `TransferLive.java:38-39` (index "intended" but absent), `Trip.java:59` (wrong initial state).

## Notes for the root summary
- The `TransferPricing` SPI consumer lives in `cart/internal/external/TransferGateway.java` and re-maps faithfully; contract holes (null `pickupAt`, unvalidated `pax` — Q2) should be fixed on the transfers side before more consumers appear.
- `CurrencyConverter`'s best-effort missing-rate contract was misread twice inside this module alone (A5) — a codebase-wide `Optional`-returning variant would prevent recurrence.
- transferref and geography lack bulk read APIs, forcing per-row gateway lookups in this module's admin reads (Q3/I4) and likely elsewhere.
