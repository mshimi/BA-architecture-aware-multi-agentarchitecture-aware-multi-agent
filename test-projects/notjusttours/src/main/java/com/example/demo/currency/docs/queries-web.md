# currency — Queries & Web Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 9 files reviewed (7 internal/queries + 2 internal/web), plus consumer call sites in cart/catalog/transfers and shared/web · docs-only review, no code changed_
_Scope: `currency/internal/queries`, `currency/internal/web` (and the root read/SPI contracts `CurrencyQueries`, `CurrencyAdminQueries`, `CurrencyConverter` they implement)_

## Queries

### What's already good

- **Two read ports with explicitly divergent freshness contracts.** `CurrencyQueries` (cached, padded with every enum value) vs `CurrencyAdminQueries` (uncached, DB-exact) is a deliberate split, and `CurrencyAdminQueries.java:10-14` documents *why* the admin must not share the hot-path cache — the clearest read-model contract statement in the repo.
- **The cache boundary is a separate bean for a stated reason.** `CurrencyDetailCache.java:18-19` explains the proxy-boundary problem (`@Cacheable` self-invocation) that other modules hit silently; the cached list is `List.copyOf` immutable, enum-padded so callers never handle absence.
- **Read-your-writes eviction, with the trade-offs written down.** `CurrencyCacheEvictionListener` runs synchronously `AFTER_COMMIT`, and its Javadoc (`:13-23`) compares this against the previous `@ApplicationModuleListener` design (no `event_publication` rows, no async lag) and honestly names the residual limitation (node-local, other nodes converge within TTL).
- **The converter rounds exactly once.** `amount.multiply(rateTo).divide(rateFrom, to.fractionDigits(), HALF_UP)` (`ExchangeRateConverter.java:36`) — one multiply, one divide, rounding only at the target's fraction digits; no intermediate-rounding precision loss on cross rates.
- **`resolveSalesCurrency` is a well-designed never-null contract** (`CurrencyQueries.java:20-27`): unknown/blank/non-sales input degrades to base → first active sales → EUR, and the shared `SelectedCurrencyArgumentResolver` leans on it to heal the visitor's cookie transparently (`shared/web/SelectedCurrencyArgumentResolver.java:49-54` — evidence only, that class is outside this module).

### Findings

#### Logic & correctness

##### Q1 [HIGH] Missing-rate conversions silently return the unconverted amount — the canonical contract decision ✅ Fixed 2026-07-26

> **What landed:** the SPI is split, per decision D5. `CurrencyConverter.convert` stays best-effort and its Javadoc now says *display only, and here is why*; `convertStrict` throws `CurrencyException.ExchangeRateRequired` (naming which side lacks the rate) instead of relabelling the amount. Chosen over the `Optional<BigDecimal> tryConvert` shape because every money-moving caller would have had to `orElseThrow` anyway, and an ignored `Optional` fails as silently as the old contract did.
>
> **Consumers migrated (cart, the module that charges):** `InitiatePaymentUseCase` (both line loops — the amount actually charged), `ApplyPromoUseCase` (feeds the frozen `discountTotal` subtracted from the charge) and `PaidOrdersAdapter` (per-line grosses that become booking sales / netSales and the finance postings). The cart's `CurrencyGateway` translates the currency exception into `OrderException.NotReadyForPayment` at the boundary, so callers keep switching over one exception family.
>
> **Consumers deliberately left best-effort, now documented as a choice rather than an accident:** catalog (storefront prices + the EUR sort key — nothing there charges) and transfers (quote display price + base-currency sort key). The transfers gateway carries an explicit warning that the quote figure must move to `convertStrict` if it is ever carried into a cart item's breakdown instead of being re-derived.
>
> Tests: strict and best-effort agree when rates exist; strict throws (naming the missing currency) on both the source and target side.
- **Where:** contract: `currency/CurrencyConverter.java:11-13,19-21`; implementation: `currency/internal/queries/ExchangeRateConverter.java:33-35`
- **Problem:** The SPI *promises* best-effort semantics: "when a needed rate is not available the amount is returned unconverted … rather than failing", and the implementation does exactly that (`return amount; // a rate is missing`). Every consumer inherits display semantics on money-moving paths, because this is the **only** conversion seam the module offers: the Stripe charge amount (`cart/internal/order/application/InitiatePaymentUseCase.java:89-97` — an EGP 5000 line under a USD display currency becomes a $5,000 charge; the reverse is a massive undercharge), promo-eligibility sums (`ApplyPromoUseCase.java:71`), finance settlement (`PaidOrdersAdapter.java:58`), cross-currency price sort keys (`catalog/internal/application/live/LiveFromPriceResolver.java:78-84`), and transfer quotes (`transfers/internal/application/quote/TransferQuoteService.java:148`). A missing rate is a *reachable* state, not a hypothetical: every base change wipes all rates while leaving currencies active (domain.md D3), and amounts frozen on old cart items keep their original currency. The Go reference converter is strict — missing rate returns `ErrCurrencyNotConvertible`, and it distinguishes `ForSales`/`ForCost` with target-eligibility checks (`Go internal/modules/currency/internal/conversion/converter.go:51-77`) — so the port deliberately weakened the contract, and both the catalog review (`catalog/docs/infrastructure-queries.md:160`) and the order review (`cart/docs/order-shared.md:37-41`, A4) independently flagged the fallout. The root decision lives here.
- **Fix:** Split the SPI: keep `convert` as documented best-effort **for display only** (say so in its Javadoc), and add a strict variant — `Optional<BigDecimal> tryConvert(BigDecimal, Currency, Currency)` (empty on missing rate) or `convertOrThrow` — implemented in the same `ExchangeRateConverter`. Consumers then choose per call site; the cart charge path adopts the strict form per order-shared A4. Coordinate the consumer migration with cart/catalog/transfers (root-summary note).
- **Effort:** S (module side) — consumer adoption tracked in the respective module reviews

##### Q2 [MED] Stale rates can be served for up to 30 minutes after an update ✅ Fixed 2026-08-03

> **What landed:** `currency.details` got its own Caffeine cache (`CurrencyCacheConfig`, registered via a `CacheManagerCustomizer`) with a 1-minute `expireAfterWrite` — a cheap backstop over a four-row query that bounds both the cross-node window and the repopulation race at ~1m. The synchronous event eviction stays the fast path on the writing node; tests (`spring.cache.type=none`) are untouched since the customizer only applies to Caffeine.
- **Where:** `currency/internal/queries/CurrencyDetailCache.java:35-36`; `currency/internal/queries/CurrencyCacheEvictionListener.java:34-41`; `src/main/resources/application.properties:28` (`expireAfterWrite=30m`)
- **Problem:** Two windows, both feeding the same cache the *charge path* reads (Q1 call sites): (a) eviction is node-local by design, so on any second app instance an updated exchange rate keeps being served from the old cached list for up to the 30-minute TTL — acknowledged for reference data generally (`CacheConfig.java:13-16`), but FX rates price real charges; (b) even single-node, a `details()` cache-miss that reads the DB just before an admin write commits can insert its pre-commit list *after* the `AFTER_COMMIT` clear, re-caching the old rates until the next currency event or the TTL (the same `@Cacheable`-vs-eviction race the excursionref review documented).
- **Fix:** Give `currency.details` its own short-TTL cache spec (Spring's Caffeine spec is per-manager, so register a dedicated `CaffeineCacheManager` customization or a manual `Caffeine` cache for this name with ~1m TTL) — currency reads are 4-row queries, so a cheap backstop closes both windows; alternatively re-read rates through `CurrencyAdminQueries.getAllInDb()`-style uncached access on the strict conversion path introduced in Q1.
- **Effort:** M

##### Q3 [MED] No rate timestamp anywhere in the read model — staleness is invisible ✅ Fixed 2026-08-03

> **What landed:** `AppCurrency.rateUpdatedAt` (on the entity, not the VO — a timestamp inside the VO would leak into its value equality), set on assignment, nulled on clear, untouched by no-op re-entry. Projected into `CurrencyView.Detail` and surfaced on `GET /api/admin/currencies`; migration `V3__currency_rate_updated_at.sql`. The admin table renders "set Nd ago", amber past 30 days. The Go-style revision history remains a separate decision.
- **Where:** `currency/CurrencyView.java:44-50` (no timestamp field); `currency/internal/queries/CurrencyReadRepository.java:21-24` (`updated_at` not projected)
- **Problem:** Rates are updated only by hand (`UpdateExchangeRateUseCase` — there is no external FX feed or scheduled refresh anywhere in the module), yet neither the admin view nor any consumer can see *when* a rate was last set: `AppCurrency.updatedAt` exists but is never projected, and it is overwritten by any flag toggle anyway. An admin screen showing months-old EUR/EGP rates as fresh numbers is the realistic failure mode of a manual-rate platform. The Go reference kept a full `ExchangeRateRevision` history with a listener and its own repository (`exchange_rate_revision.go`, `rate_history_listener.go`) — the Java port dropped it without replacement.
- **Fix:** Add `Instant rateUpdatedAt` to the `ExchangeRate` embeddable (set in the VO factory), project it into `CurrencyView.Detail`, and surface it on `GET /api/admin/currencies` so the admin UI can render rate age; a warning threshold (e.g. >30 days) is a frontend concern once the data exists. Re-introducing the Go-style revision history is a separate, larger decision (root-summary note).
- **Effort:** M

##### Q4 [LOW] The projection discards the base the rate was quoted against ✅ Fixed 2026-08-03

> **What landed:** `rateBaseCurrency` is projected into `CurrencyView.Detail`, and the converter treats a rate quoted against anything but the current base as missing — flowing into the strict/lenient handling, so mixed-base corruption fails the conversion instead of mixing regimes. Test: `aRateQuotedAgainstAnotherBaseCountsAsMissing`.
- **Where:** `currency/internal/queries/CurrencyReadRepository.java:21-24`; consumed at `currency/internal/queries/ExchangeRateConverter.java:40-50`
- **Problem:** The domain stores `rate_base_currency` inside the VO precisely "so a rate always carries the context needed to interpret it" (`ExchangeRate.java:16-19`), but the read side projects only `rateToBase` and the converter assumes every rate is quoted against the same current base. The domain's rebase-wipes-everything rule normally guarantees that — yet the one corruption this column exists to detect (mixed-base rows after a partial failure, a D2-style race, or a manual DB edit) sails through conversion undetected.
- **Fix:** Project `rate_base_currency` into `CurrencyView.Detail` and have `rateOf` treat a rate whose base differs from the current base as missing (which then flows into Q1's strict/lenient handling) — defense in depth at zero query cost.
- **Effort:** S

### Minor items (uncurated)

- `ExchangeRateConverter.rateOf` linearly scans the cached list, twice per `convert` (`ExchangeRateConverter.java:41-49`); at 4 enum values it is irrelevant, but an `EnumMap` snapshot would read better given cart views call `convert` per amount (~40 hops per cart per the cart review).
- `CurrencyQueriesHandler.defaultCurrency` hard-codes `Currency.EUR` as the last-resort default (`CurrencyQueriesHandler.java:84`) — fine as a bootstrap artifact, worth a constant with a comment tying it to the platform's expected base.
- `getAllCurrencies` builds a mutable list then `List.copyOf`s it (`CurrencyQueriesHandler.java:32-40`) — a stream filter + `toList()` would say the same thing shorter.

## Web

### What's already good

- **The best error mapping in the repo.** `CurrencyAdminController.onCurrencyError` exhaustively switches over the sealed `CurrencyException` set with distinct machine-readable codes and well-chosen statuses — 422 for the missing-rate precondition, 409 for state conflicts, 500 for the corrupt-data variant (`CurrencyAdminController.java:119-142`). No other module maps domain failures this precisely.
- **Thin, package-private controllers with derived display metadata.** Both controllers map enum-derived symbol/position/fraction digits into flat response records instead of persisting them (`CurrencyAdminController.java:148-152`, `CurrencyFrontendController.java:37-40`), so display data can never drift from the `Currency` vocabulary.
- **The no-principal decision is documented, not accidental** (`CurrencyAdminController.java:31-33`): registration carries no audit actor and `/api/admin/**` already gates the caller — an honest statement of the CC-1 reliance rather than silent omission.

### Findings

#### Logic & correctness

##### W1 [MED] The public switcher lists sales currencies the resolver refuses ✅ Fixed 2026-08-03

> **What landed:** the one-liner — the frontend controller filters `active(true).sales(true)`, sharing the resolver's definition of "sellable" — plus D4 upstream, so the state stops existing at all.
- **Where:** `currency/internal/web/CurrencyFrontendController.java:31` vs `currency/internal/queries/CurrencyQueriesHandler.java:65-67`
- **Problem:** The frontend endpoint filters `sales(true)` only, while `resolveSalesCurrency` requires `active && sales`. For a currency in the reachable `active=false, sales=true` state (root cause domain.md D4: `deactivate` keeps the sales flag), the storefront switcher offers it, the customer selects it, and the `SelectedCurrency` resolver silently snaps the cookie back to the default — a confusing dead option with no error anywhere.
- **Fix:** One line — `CurrencyQueryInput.builder().active(true).sales(true)` — so the switcher and the resolver share one definition of "sellable"; fix D4 as well so the state stops existing.
- **Effort:** S

#### Readability

##### W2 [LOW] The sealed-exception handler list must be maintained by hand ✅ Fixed 2026-08-03

> **What landed:** `CurrencyException` became an abstract sealed class extending `RuntimeException` (variants nested as before), so the controller declares a single `@ExceptionHandler(CurrencyException.class)` and the exhaustive switch keeps its compile-time guarantee — a seventh variant now fails compilation in the switch instead of bypassing an annotation list.
- **Where:** `currency/internal/web/CurrencyAdminController.java:119-125`
- **Problem:** The `@ExceptionHandler` enumerates all six `CurrencyException` classes, then casts and switches. The switch is compiler-checked against the sealed set, but the annotation's class list is not: a seventh variant added tomorrow makes the switch fail compilation *only after* someone also remembers to add it to the annotation — forget, and the new exception bypasses the handler entirely and surfaces as an unmapped 500.
- **Fix:** Give the variants a common sealed abstract base (`abstract sealed class CurrencyException.Base extends RuntimeException`) and handle that single type — one annotation entry, and the exhaustive switch keeps its compile-time guarantee.
- **Effort:** S

### Minor items (uncurated)

- `POST /api/admin/currencies` returns 201 CREATED even when the currency was already registered (idempotent domain no-op, `CurrencyAdminController.java:72-76` + `CurrencyCatalog.java:62-67`); 200/204 on the repeat would be more truthful.
- Request records carry no Bean Validation (`CurrencyAdminController.java:161-168`); null `code`/`rateToBase` happen to become 400s via downstream `IllegalArgumentException`s, but that is luck of the call graph, not contract (`@NotNull` would document it) — related to CC-2 (no `MethodArgumentNotValidException` handler exists either).
- Request/response records live nested in the controller rather than `web/inputs`/`web/views` sub-packages, and there are no `{admin,storefront}` audience packages — defensible cohesion for a 2-controller module, but it is a (silent) deviation from the stated web-layer convention the module otherwise anchors.
