# currency — Domain Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 6 files reviewed (4 internal/domain + CurrencyEvent/CurrencyException at module root) · docs-only review, no code changed_
_Scope: `currency/internal/domain`, plus the domain-owned root types `CurrencyEvent`, `CurrencyException`_

## What's already good

- **The catalog-as-aggregate-root decision is modelled AND explained.** `CurrencyCatalog.java:14-27` states precisely *why* the collection, not the row, is the root (the set-wide "at most one base" invariant must live in one consistency boundary), contrasts it with `AppLanguage` where per-row roots suffice, and documents the reconstitute/save mechanics of a non-JPA root. This is the best aggregate-boundary justification in the repo — the paragraph teaches the pattern, not just the code.
- **Members are genuinely encapsulated.** Every `AppCurrency` mutator is package-private (`AppCurrency.java:88-89`), so the compiler enforces "only the catalog mutates members"; `AbstractAggregateRoot` is used *only* for save-time event mechanics and the Javadoc says so explicitly (`AppCurrency.java:28-32`) — no confusion about which object is the DDD root.
- **Events fire only on real state change.** Each mutator returns early on no-ops (`activate`/`deactivate`/`disableForSales`/`assignExchangeRate` all check current state first), so idempotent admin retries never emit phantom `CurrencyEvent`s or webhook/cache churn.
- **The bootstrap chicken-and-egg is solved and documented**: `assignBase` self-activates and mints the intrinsic 1-to-itself rate, with the reasoning ("otherwise the very first base could never be created") written at `AppCurrency.java:123-128`.
- **`ExchangeRate` can never exist invalid**: compact-constructor invariants (non-null, strictly positive, non-null base) in a record `@Embeddable` (`ExchangeRate.java:39-49`), with the quoting base stored *inside* the VO so a persisted rate is self-describing.

## Findings

### Logic & correctness

#### D1 [HIGH] ExchangeRate documents the FX-rate direction inverted ✅ Fixed 2026-08-03

> **What landed:** the VO Javadoc now states the converter's (and Go's) direction — 1 base unit = rateToBase units of the currency — with the worked example (base EUR, USD 1.08 ⇒ 1 EUR = 1.08 USD) repeated on the use-case command, the `ExchangeRateUpdated` event and the admin endpoint. The admin UI's rate input spells the direction out under the field.
- **Where:** `currency/internal/domain/ExchangeRate.java:18-19` — vs `currency/internal/queries/ExchangeRateConverter.java:12-14`
- **Problem:** The VO Javadoc defines the semantics as "1 unit of the owning currency = rateToBase units of baseCurrency". Every executable artifact uses the *opposite* direction: the converter documents "units of that currency per one unit of base" and computes `amount × rateTo ÷ rateFrom` (`ExchangeRateConverter.java:36`), its test encodes `USD rateToBase = 1.08` as "1 EUR = 1.08 USD" (`ExchangeRateConverterTest.java:38`), and the Go reference module states "1 unit of the base currency = RateToBaseMicros units of the owning currency" (`Go notjusttours internal/modules/currency/internal/domain/exchange_rate.go:16-19`). The rate is free-typed by an admin via `PUT /api/admin/currencies/{code}/rate`, and every other description of it (`UpdateExchangeRateUseCase.java:13-14`, `CurrencyEvent.java:81-87`, `CurrencyAdminController.java:105`) is direction-ambiguous ("rate against the base") — so the single *precise* statement in the codebase is the wrong one. An admin or admin-UI developer following the VO doc enters the reciprocal (e.g. 0.926 instead of 1.08), which inverts every price the platform converts — display, sort keys, promo eligibility, and the Stripe charge amount — and for EUR/USD/GBP the wrong numbers are plausible enough (all near 1) to survive a glance.
- **Fix:** Correct `ExchangeRate.java:18-19` to "1 unit of `baseCurrency` = `rateToBase` units of this currency", and put one worked example ("base EUR, USD rate 1.08 ⇒ 1 EUR = 1.08 USD") on the VO, the use-case command, the `ExchangeRateUpdated` event, and the admin endpoint Javadoc — the endpoint doc is what gets handed to the frontend as the API contract. (Side benefit: units-per-base is also the precision-friendly direction for small-unit currencies — large rates like 65, not 0.0153, under the `numeric(19,6)` column.)
- **Effort:** S

#### D2 [HIGH] Single-base invariant is unguarded against concurrent writes ✅ Fixed 2026-07-26

> **What landed:** `uq_currencies_single_base` (partial unique on the flag) in migration `V12`, so a second concurrent `designateBase` fails instead of leaving two base rows and bricking all currency administration. No dedupe step: the aggregate refuses to load while two bases exist, so a database in that state cannot have been reached through the application and needs a human to pick the right one. The optional `@Version` on `AppCurrency` was not added — the partial index closes the corruption path, and the entity is admin-write-only.
- **Where:** `currency/internal/domain/CurrencyCatalog.java:124-137`; `currency/internal/domain/AppCurrency.java:39-51` (no `@Version`); `src/main/resources/db/create.sql:13` (no unique index on `base`)
- **Problem:** The invariant the aggregate exists for is enforced purely in memory: `designateBase` clears the old base and sets the new one on entities loaded by `findAll()`, with no optimistic locking and no database constraint. Two concurrent `designateBase` calls (or a `designateBase` racing an `updateRate`/`activate`) each start from the same snapshot and commit disjoint row updates — the merged result can hold **two `base = true` rows** (tx1 promotes USD, tx2 promotes GBP, both demote the old EUR). From then on every command path throws `CurrencyException.MultipleBaseCurrencies` at `CurrencyCatalog.reconstitute` (`CurrencyCatalog.java:52-54`), bricking all currency administration until someone edits the table by hand. Likelihood is low (admin-only writes), but the failure is data corruption with no in-app recovery, and the fix is cheap. Weaker variants of the same race silently violate `BaseCurrencyRateIsFixed` (a rate-update committing after a re-base leaves the new base carrying a rate quoted against the *old* base).
- **Fix:** Add a partial unique index to the hand-maintained `db/create.sql` (Postgres: `create unique index uq_currencies_single_base on currencies (base) where base;`) so the second committer fails; optionally add a `@Version Long` to `AppCurrency` for lost-update protection generally (nullable `Long`, not a primitive — see the ddl-auto backfill trap). Cites CC-4: the constraint has no migration home other than the hand-edited `create.sql`.
- **Effort:** M

#### D3 [MED] Re-basing leaves currencies active without a rate ✅ Fixed 2026-08-03

> **What landed:** `clearExchangeRate` now also deactivates non-base members (registering `Deactivated`), mirroring Go's `invalidateForRebase`; the `designateBase` Javadoc documents the full cascade. Combined with A1's replacement rates, a member either swaps quotes seamlessly or is honestly inactive — the "active && rate == null" state is gone.
- **Where:** `currency/internal/domain/AppCurrency.java:154-167` (`clearExchangeRate`), vs the invariant at `AppCurrency.java:91-93` (`activate` requires a rate)
- **Problem:** `activate()` enforces "no activation without an exchange rate", but `designateBase` → `clearExchangeRate()` wipes every member's rate while only dropping the *sales* flag — `active` stays `true`. After any base change the catalog holds currencies in a state (`active && rate == null`) that its own guard says cannot exist. These rate-less actives are exactly what makes the converter's silent unconverted fallback reachable on live paths (queries-web.md Q1): supplier cost prices in such a currency keep flowing through `convert` and come back unconverted. The Go reference resolves this consistently — its `invalidateForRebase` also *deactivates* the member ("a currency cannot be active or sold without a rate", `supported_currency.go:151-176`).
- **Fix:** In `clearExchangeRate`, also clear `active` (registering `Deactivated`) for non-base members, mirroring Go — and update the `designateBase` Javadoc (`CurrencyCatalog.java:116-120`) which currently only mentions the sales drop. Alternatively, decide that "active without rate" is legal and remove the `activate()` precondition — but pick one rule; today the model contradicts itself.
- **Effort:** S

#### D4 [MED] Deactivation keeps the sales flag set ✅ Fixed 2026-08-03

> **What landed:** `deactivate()` now runs `disableForSales()` first (emitting `DisabledForSales`), so `active == false && sales == true` is unreachable; W1 closes the read-side half.
- **Where:** `currency/internal/domain/AppCurrency.java:99-105` (`deactivate`)
- **Problem:** `enableForSales` requires `active` (`AppCurrency.java:108`), but `deactivate` does not clear `sales`, so `active == false && sales == true` is a reachable persisted state (activate → enableForSales → deactivate). The two read paths then disagree about it: the public switcher endpoint filters on `sales` only (`CurrencyFrontendController.java:31`) and lists the currency, while `resolveSalesCurrency` requires `active && sales` (`CurrencyQueriesHandler.java:65-67`) and refuses it — a customer picks the currency and is silently snapped back to the default. See queries-web.md W1 for the symptom-side one-line mitigation.
- **Fix:** Have `deactivate()` also run the `disableForSales()` transition (emitting `DisabledForSales`) so the state space matches the "sales ⇒ active" rule the enable-side already enforces.
- **Effort:** S

#### D5 [LOW] Rate scale beyond 6 decimals is silently rounded by the column ✅ Fixed 2026-08-03

> **What landed:** the compact constructor normalizes to scale 6 (HALF_UP) and re-checks positivity afterwards — the VO, the event and the column always agree, and a rate that would round to zero is rejected upfront instead of bricking the row on reload.
- **Where:** `currency/internal/domain/ExchangeRate.java:32` (`precision = 19, scale = 6`) and `:39-49` (no scale normalization)
- **Problem:** The VO accepts a `BigDecimal` of any scale, but the column is `numeric(19,6)` (`db/create.sql:13`), so Postgres rounds on write. Consequences: (a) the `ExchangeRateUpdated` event and the pre-eviction cache carry the un-rounded value while the DB (and every post-eviction read) holds the rounded one — a tiny but real event-vs-state drift; (b) in the pathological corner, a positive rate `< 0.0000005` rounds to `0.000000`, and the record's compact constructor then throws on the next Hibernate instantiation, making the whole catalog unloadable. Unreachable with today's four currencies under the units-per-base direction (rates ~0.9–70), which is why this is LOW — it becomes real if small-unit currencies join.
- **Fix:** Normalize in the compact constructor: `rateToBase = rateToBase.setScale(6, RoundingMode.HALF_UP)` and re-check `signum() > 0` afterwards, so the VO, the event, and the column always agree.
- **Effort:** S

### Readability

#### D6 [LOW] Stale throws-clauses and a phantom pullEvents reference ✅ Fixed 2026-08-03

> **What landed:** the four `@throws` clauses name the concrete `CurrencyException` types; the repository doc describes member-level event publication instead of the nonexistent `pullEvents()`.
- **Where:** `currency/internal/domain/CurrencyCatalog.java:73,83,93,147`; `currency/internal/domain/CurrencyCatalogRepository.java:27`
- **Problem:** Four `@throws IllegalStateException` clauses survive from before the typed-exception refactor — the actual exceptions (`CurrencyException.ExchangeRateRequired`, `.BaseCurrencyCannotBeDeactivated`, `.CurrencyNotActive`, `.NoBaseCurrencyDesignated`) extend `RuntimeException` directly (`CurrencyException.java:18,25,32,46`), so a caller catching `IllegalStateException` as documented catches nothing. `CurrencyCatalogRepository.save`'s Javadoc points to `CurrencyCatalog#pullEvents()`, a method that does not exist (events ride on the members via `AbstractAggregateRoot`, as the adapter correctly documents).
- **Fix:** Replace the four clauses with the concrete `CurrencyException` types (the exception Javadoc itself says they are "the typed replacement for the bare IllegalStateExceptions" — the call sites just weren't updated), and reword the repository doc to describe member-level event publication.
- **Effort:** S

#### D7 [LOW] Registered.createdBy is never populated ✅ Fixed 2026-08-03

> **What landed:** the field and its constructor are gone; the event Javadoc records the no-audit-actor decision explicitly (matching the controller's documented no-principal choice).
- **Where:** `currency/CurrencyEvent.java:29-37`; `currency/internal/domain/AppCurrency.java:64`
- **Problem:** `CurrencyEvent.Registered` carries a `createdBy` field with a dedicated convenience constructor, but the only producer uses the actor-less overload, so every consumer sees `null` — dead API surface that promises audit information the module never records (the admin controller explicitly documents "registration carries no audit actor", `CurrencyAdminController.java:31`).
- **Fix:** Drop the field and the extra constructor, or actually thread the admin principal through `RegisterCurrencyUseCase.Command` — either is fine, but the current shape misleads event consumers.
- **Effort:** S

## Minor items (uncurated)

- `AppCurrency.touch()` returning a constant `true` "to cleanly exit mutators" (`AppCurrency.java:177-180`) trades a conventional `touch(); return true;` for a mildly surprising idiom.
- `CurrencyCatalog.designateBase` calls `base()` twice (`CurrencyCatalog.java:129-130`), streaming the member map both times — harmless at 4 members, trivially collapsible into one `Optional`.
- `CurrencyCatalog.register` silently no-ops on an already-registered code (`CurrencyCatalog.java:62-67`) — consistent with idempotency, but the admin gets 201 CREATED either way (see queries-web.md minor items).
