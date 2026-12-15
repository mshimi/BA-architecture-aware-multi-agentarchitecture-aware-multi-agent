# currency — Application Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 5 files reviewed (+5 matching unit tests) · docs-only review, no code changed_
_Scope: `currency/internal/application`_

## What's already good

- **Uniformly thin handlers with zero logic leakage.** All five handlers are the same three lines — `repository.load()` → one aggregate call → `repository.save(catalog)` — inside `@Transactional` (`RegisterCurrencyHandler.java:22-28`, `UpdateExchangeRateHandler.java:23-29`, `DesignateBaseCurrencyHandler.java:23-29`, and the two switch handlers). Every rule lives in the aggregate; the application layer is pure orchestration, exactly what the house convention asks of the root-interface + internal `…Handler` style.
- **Sealed commands make the dispatch total.** `ManageActivationHandler.java:27-30` and `ManageSalesHandler.java:27-30` switch over sealed `Command` hierarchies with no `default` branch — adding a command variant is a compile error until every handler dispatches it.
- **Package-private classes, constructor injection, `@UseCase` stereotype** — full conformance, no Lombok, no `@Autowired`.
- **Each handler has a real unit test** driving a live in-memory catalog against a mocked repository port and asserting the no-save-on-failure contract (`UpdateExchangeRateHandlerTest.java:44-56` verifies `save` is never called when the domain rejects) — the best application-layer test discipline in the repo.

## Findings

### Logic & correctness

#### A1 [MED] Base-currency change is instant and uncoordinated with in-flight carts and orders ✅ Fixed 2026-08-03

> **What landed:** step (1) was Q1's strict split (already in). Step (2): `DesignateBaseCurrencyUseCase.Command` gained an optional `Map<Currency, BigDecimal> newRates` — replacement quotes against the new base applied in the same commit, so members with a rate never see a rate-less instant; members without one are deactivated (D3) instead of silently unconvertible. `PUT /{code}/base` takes the optional `{"rates": ...}` body; the admin UI's re-base flow is a dialog collecting the rates.
- **Where:** `currency/internal/application/DesignateBaseCurrencyHandler.java:23-29`
- **Problem:** One admin PUT wipes every exchange rate and drops every currency from sales in a single commit (`CurrencyCatalog.java:124-137`). From that instant until an admin manually re-enters each rate, every cross-currency conversion in the platform hits the missing-rate path: in-flight carts and CHECKOUT orders whose line breakdowns are priced in a now-rate-less currency get silently unconverted amounts on the Stripe charge path (`cart/internal/order/application/InitiatePaymentUseCase.java:89-97` — the order-shared review's A4), storefront prices and EUR sort keys degrade, and nothing pauses or warns. The domain Javadoc honestly says "Admins must re-enter the other rates … afterwards" (`CurrencyCatalog.java:119-120`), but no application-level safeguard covers the gap between wipe and re-entry on money-moving paths.
- **Fix:** Two complementary steps: (1) the strict-conversion split in queries-web.md Q1, so checkout fails loudly instead of mischarging during the gap; (2) make re-basing deliberate — e.g. accept the full replacement rate set in the same command (`DesignateBaseCurrencyUseCase.Command(code, Map<Currency,BigDecimal> newRates)`) so the catalog is never rate-less between commits, which also removes the manual re-entry window entirely.
- **Effort:** M

### Organization

#### A2 [LOW] Sealed exceptions instead of the house Result error channel ✅ Fixed 2026-08-03

> **What landed:** the previously-missing module `package-info.java` (CC-8) now declares the throw-and-map style a deliberate deviation and tells new modules to prefer `Result` unless they share this module's profile.
- **Where:** all five handlers (e.g. `RegisterCurrencyHandler.java:22-28`); `currency/CurrencyException.java:15`
- **Problem:** The stated house convention uses `shared/domain/Result` (sealed Success/Failure) as the use-case error channel; currency instead throws its sealed `CurrencyException` variants across the use-case boundary and maps them in the controller. The design is internally coherent (the sealed set + exhaustive switch in `CurrencyAdminController.java:128-141` gives the same totality guarantees), but a module held up as the reference implementation should either match the Result convention or be the documented exception to it — right now new modules can copy either pattern from "the clean module".
- **Fix:** No code change urged; add one sentence to the (missing — CC-8) module package-info declaring the throw-and-map style as this module's deliberate choice, or migrate `execute` to `Result<Void, CurrencyException>` if repo-wide uniformity is preferred.
- **Effort:** S

### Readability

#### A3 [LOW] Inconsistent switch style between the two sealed-command handlers ✅ Fixed 2026-08-03

> **What landed:** `ManageSalesHandler` binds and uses the pattern variable, matching its sibling.
- **Where:** `currency/internal/application/ManageSalesHandler.java:28-29` vs `currency/internal/application/ManageActivationHandler.java:28-29`
- **Problem:** `ManageActivationHandler` binds the pattern variable and uses it (`case Activate c -> catalog.activate(c.code())`); `ManageSalesHandler` binds `ignored` and reaches back to `command.code()` — same shape, two idioms, in adjacent files that are otherwise copies.
- **Fix:** Use the bound pattern variable in `ManageSalesHandler` to match its sibling.
- **Effort:** S
