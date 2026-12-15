# currency — Module Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 34 module files reviewed (+16 tests, +~10 consumer/shared call sites) · docs-only review, no code changed_

## Purpose

The `currency` module owns the platform's runtime currency configuration: which of the shared-kernel `Currency` enum values are registered, active, client-facing (sales), which single one is the **base**, and each currency's exchange rate quoted against that base. It is written only through five admin use cases behind `/api/admin/currencies` and read three ways: the cached `CurrencyQueries` read port (storefront switcher via `/api/frontend/currencies`, and the shared `SelectedCurrencyArgumentResolver` that turns the visitor's cookie into a display `Currency`), the uncached `CurrencyAdminQueries` port for the admin screen, and — repo-critically — the `CurrencyConverter` SPI, the single seam through which **cart (Stripe charge amounts, promo sums, finance settlement), catalog (display prices, EUR sort keys) and transfers (quotes)** convert money via their `CurrencyGateway`s. It publishes the sealed `CurrencyEvent` family (consumed today by its own cache-eviction and frontend-revalidation listeners) and consumes nothing from other modules — a pure leaf. This module is the house-convention reference implementation, and mostly earns it; the findings below concentrate on the FX-rate contract, which is repo-wide money-critical.

## Current-state map

```
currency/                        12 root files — public API
├── RegisterCurrency / ManageActivation / ManageSales / DesignateBaseCurrency /
│   UpdateExchangeRate ..UseCase   root-interface style, nested (sealed) Command records
├── CurrencyQueries               cached + enum-padded read port; resolveSalesCurrency (never null)
├── CurrencyAdminQueries          uncached, DB-exact admin read port (split documented)
├── CurrencyConverter             @FunctionalInterface SPI — the money-conversion seam (best-effort!)
├── CurrencyView (sealed→Detail), CurrencyEvent (sealed, 7 records),
│   CurrencyException (sealed, 6 RuntimeException variants), CurrencyQueryInput (@Builder)
└── internal/
    ├── application/    5 — one thin @UseCase …Handler per root interface (load → mutate → save)
    ├── domain/         4 — CurrencyCatalog: NON-JPA aggregate root over the whole set (single-base
    │                       invariant); AppCurrency JPA member (AbstractAggregateRoot, package-private
    │                       mutators); ExchangeRate record @Embeddable VO; plain repository port
    ├── infrastructure/ 3 — package-private CurrencyJPARepository + @Repository adapter;
    │                       frontend SSR revalidation webhook (@ApplicationModuleListener)
    ├── queries/        7 — JPQL constructor projection (no jOOQ); CurrencyDetailCache (@Cacheable
    │                       Caffeine, full enum-padded list); sync AFTER_COMMIT eviction listener;
    │                       @Queries handlers ×2; ExchangeRateConverter (SPI impl)
    └── web/            2 — package-private controllers (admin + frontend), no audience sub-packages,
                            no module advice — sealed-switch @ExceptionHandler in the admin controller
```

Tests: 16 classes under `src/test/java/com/example/demo/currency/` — 12 pure unit (all 5 handlers, domain, converter, cache, eviction), 2 `@ApplicationModuleTest` slices for the read side, 2 `@SpringBootTest` MockMvc security-gating tests. Best unit-to-context ratio in the repo.

## Top 5 priorities

| # | Sev | Finding | Where |
|---|-----|---------|-------|
| 1 | HIGH | `CurrencyConverter`'s "best effort — unconverted when a rate is missing" contract feeds display semantics into the Stripe charge, settlement, promo, sort-key and quote paths of cart/catalog/transfers; the Go reference converter is strict. The canonical contract decision lives here | [Q1](queries-web.md#q1-high-missing-rate-conversions-silently-return-the-unconverted-amount--the-canonical-contract-decision) |
| 2 | HIGH | `ExchangeRate`'s Javadoc defines the rate direction **inverted** relative to the converter, its test, and the Go reference — the only precise statement of what an admin must type into the rate field is the wrong one | [D1](domain.md#d1-high-exchangerate-documents-the-fx-rate-direction-inverted) |
| 3 | HIGH | The single-base invariant exists only in memory: no `@Version`, no partial unique index — a concurrent `designateBase` race can commit two base rows and brick every currency command with `MultipleBaseCurrencies` | [D2](domain.md#d2-high-single-base-invariant-is-unguarded-against-concurrent-writes) |
| 4 | MED | Re-basing instantly wipes all rates yet leaves currencies *active* (contradicting `activate()`'s own precondition) with zero coordination with in-flight carts/orders — the state that makes #1 reachable | [D3](domain.md#d3-med-re-basing-leaves-currencies-active-without-a-rate) + [A1](application.md#a1-med-base-currency-change-is-instant-and-uncoordinated-with-in-flight-carts-and-orders) |
| 5 | MED | The public switcher filters on `sales` only while the resolver requires `active && sales` — deactivated-but-sales currencies show up as dead options that silently snap back to the default | [W1](queries-web.md#w1-med-the-public-switcher-lists-sales-currencies-the-resolver-refuses) + [D4](domain.md#d4-med-deactivation-keeps-the-sales-flag-set) |

Close behind: [Q2](queries-web.md#q2-med-stale-rates-can-be-served-for-up-to-30-minutes-after-an-update) (node-local eviction + cache-repopulation race can serve stale rates to the charge path for up to the 30m TTL) and [Q3](queries-web.md#q3-med-no-rate-timestamp-anywhere-in-the-read-model--staleness-is-invisible) (rates are manual-only with no visible age; the Go reference's rate-revision history was dropped in the port).

## Cross-cutting items affecting this module

- **CC-1** — All five write endpoints rely solely on the `/api/admin/**` → `ROLE_ADMIN` path rule; the controller documents this reliance explicitly (`currency/internal/web/CurrencyAdminController.java:31-33`, "Needs no principal … `/api/admin/**` already guarantees the caller is an admin"). Platform-wide reference data has no ownership dimension, so no missing-ownership finding — but note there is no audit actor on any currency mutation either (see domain.md D7).
- **CC-2** — No module `@RestControllerAdvice`; one more local `ErrorResponse` clone (`CurrencyAdminController.java:170`); no `MethodArgumentNotValidException` handler and no `@Valid` anywhere (null fields become 400s only via downstream `IllegalArgumentException`s). Counterpoint worth copying repo-wide: the sealed-switch domain-error mapping (`CurrencyAdminController.java:119-142`) is the most precise error contract in the codebase.
- **CC-4** — `currencies` lives in the hand-maintained `db/create.sql:13` under `ddl-auto=update`. Two module-specific traps: the generated enum check constraints (`code in ('USD','EUR','GBP','EGP')`, same for `rate_base_currency`) freeze the currency set at table-creation time — adding a fifth `Currency` enum value will pass validation and then fail every insert against the stale constraint; and the schema has **no** partial unique index guarding single-base (the enforcement gap behind domain.md D2). `CurrencyEvent` payloads (code + instant + rate) are safely under the 255-char `event_publication.serialized_event` limit.
- **CC-7** — Inverse manifestation: with 16 test classes for 34 files, 12 of them pure unit tests, currency has the best test shape in the repo. The two controller tests are still full `@SpringBootTest` + MockMvc (`CurrencyAdminControllerTest.java:22`, `CurrencyFrontendControllerTest.java:18`) rather than `@WebMvcTest` slices, and no test covers the admin controller's error-mapping switch.
- **CC-8** — Confirmed: the module has **no package-info.java at all** (root or any `internal` package — verified by glob), so the module's architecture story exists only in class-level Javadoc. For the module held up as the reference implementation, a root `package-info` describing the catalog-aggregate design, the two read ports, and the converter SPI contract (including the Q1 best-effort decision) would be the single highest-leverage doc addition.

## Notes for the root summary

- The strict-vs-best-effort `CurrencyConverter` decision (queries-web.md Q1) needs a coordinated fix across cart (order-shared A4 already tracks it), catalog (`LiveFromPriceResolver` sort keys) and transfers (quotes) once the SPI grows a strict variant — one global decision, four modules touched.
- `CurrencyCacheRevalidationListener` is a near-verbatim clone of the language module's revalidation listener, including the no-timeout `RestClient.create()` flaw (infrastructure.md I1); a shared frontend-revalidation client in `shared/` would fix both and any future copies.
- The Go reference keeps a full exchange-rate revision history (`exchange_rate_revision.go`, `rate_history_listener.go`) that the Java port dropped — worth a global decision on FX-rate auditability/staleness monitoring rather than a per-module patch (queries-web.md Q3 is the minimal local step).
- Repo-wide, `Currency` enum display metadata (symbol, fraction digits) is healthy in `shared/domain/money`, but the enum check constraints Hibernate generates for it (CC-4 above) will bite *any* module with a persisted enum column when the enum grows — currency is just the first place it will hurt.
