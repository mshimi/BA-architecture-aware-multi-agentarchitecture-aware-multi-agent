# catalog — Application Review: Commercial & Live use cases, listeners
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 41 files reviewed · docs-only review, no code changed_
_Scope: `catalog/internal/application/usecases/commercial/**` (17), `catalog/internal/application/usecases/live/` (7), `catalog/internal/application/listeners/**` (8), `catalog/internal/application/live/` (6), root-level `catalog/internal/application/*.java` (2), plus `usecases/package-info.java`. Excursion use cases, domain, infrastructure/queries and web are covered by other reviews; files outside this scope were opened only to verify facts._

## What's already good

- **The `CommercialsUseCase` / `QuotingQueries` template pair** is a genuinely clean design: the ten commercial write use cases are ~40-line shells whose invariants live in the domain (`ExcursionCommercials`), every write goes through one `save()` that publishes `CommercialsEvent.Changed` for cache eviction and projection recompute, and the read side is segregated behind the narrow `Quoting` view so storefront code physically cannot reach the editing API (`usecases/commercial/CommercialsUseCase.java`, `usecases/commercial/QuotingQueries.java`).
- **`CommercialsEvent.Changed` is deliberately id-only** — sized for the Modulith `event_publication` column and forcing consumers to re-derive from authoritative state, which makes the cache-eviction and recompute listeners naturally idempotent and reorder-safe (`../../CommercialsEvent.java:15-18`).
- **The reconciliation listeners re-read instead of trusting payloads**: `ExcursionRefDeactivationListener` and `TransferAreaDeactivationListener` re-check `active()` through the anti-corruption gateways before acting, and defer the jsonb affected-excursion lookup behind a `Supplier` so it only runs when actually needed (`listeners/excursion/referance/ExcursionRefDeactivationListener.java:69-76`).
- **`LiveExcursionRecomputeJob` is a well-built safety net**: pages through published excursions (bounded memory), isolates per-row failures, and reuses the exact same idempotent `RecalculateUseCase` the event listener uses so the two paths cannot diverge (`live/LiveExcursionRecomputeJob.java:52-72`).
- **This slice has real test coverage** (unlike much of the codebase): `Commercials{Schedule,StopSale,PriceRule,Offer}EditsIntegrationTest`, `BookingQuoteUseCaseIntegrationTest`, and dedicated listener tests for supplier/ref/transfer-area deactivation and both policy logs.

## Findings

### Logic & correctness

#### A1 [HIGH] The publication gate on quoting is documented everywhere and enforced nowhere — unpublished excursions can be quoted into carts ✅ Fixed 2026-07-26

> **What landed:** `Quoting` exposes `isPublished()` (satisfied as-is by `ExcursionCommercials`), and all three quoting use cases refuse an unpublished excursion after `load(...)`, returning `QuotingException.NotPublished` — which brings the previously-dead `QuotingExceptionAdvice` (404) and `BookingPricingAdapter` (`Failure.NOT_PUBLISHED`) mappings to life.
>
> **`BookingQuoteUseCase` got an `ignorePublished` flag rather than always enforcing**, contrary to the finding's suggestion: `POST /api/admin/excursions/{id}/quoting/price` calls it too, and always enforcing would have blocked admins from pricing a draft — the very thing `QuotingRules.ignorePublished` exists for on the other two endpoints. The admin endpoint now takes the same `ignorePublished` request param (default `false`); the slug-based command, i.e. the cart pricing path, has no way to set it.
>
> **The test fixtures were the finding in miniature.** They wrote a `live_excursions` row (or none at all) and quoted, never publishing the aggregate — which only worked because nothing checked. 48 tests failed with `NOT_PRICEABLE: NOT_PUBLISHED` until the fixtures walked the real lifecycle (`submitForReview()` → `publish()`). Two catalog edits — assigning a transfer area and setting booking fields — turned out to auto-demote a published excursion, so the fixtures re-publish after those; that behaviour is real and worth knowing.
>
> Test: an unpublished excursion cannot be quoted (`NotPublished`), while the admin preview path with `ignorePublished` still prices it.
- **Where:** `catalog/internal/application/usecases/commercial/quoting/BookingQuoteUseCase.java:69-80`, `quoting/RatesForPeriodUseCase.java:72-81`, `quoting/QuotingException.java:31-39`, `catalog/internal/application/BookingPricingAdapter.java:51,157`
- **Problem:** `QuotingException.NotPublished` is defined, mapped by `QuotingExceptionAdvice` (404) and by `BookingPricingAdapter.toFailure` (`Failure.NOT_PUBLISHED`) — but it is **never thrown**. The domain explicitly delegates the check upward: `ExcursionCommercials.ratesForPeriod` says "the publication / 'ignorePublished' gate is applied upstream by the quoting use case" (`catalog/internal/domain/commercials/ExcursionCommercials.java:194`), yet none of the three quoting use cases reads `rules.ignorePublished()` or checks `isPublished()`. The storefront calendar happens to be gated because the controller resolves the slug through the live projection first (`catalog/internal/web/storefront/LiveExcursionStorefrontController.java:149-151`), but the **cart pricing path is not**: `BookingPricingAdapter.quote` goes `slug → ExcursionCommercialsRepository.findBySlug → bookingQuote`, and `findBySlug` has no status filter (`catalog/internal/infrastructure/excursion/ExcursionJpaRepository.java:22-23`). Anyone who knows or guesses a slug (e.g. an excursion that was later unpublished but whose URL circulated) can price and add an unpublished excursion to a cart.
- **Fix:** expose `isPublished()` on the `Quoting` view (it already exists on `ExcursionCommercials:81`) and, in all three quoting use cases after `load(...)`, return `Result.failure(new QuotingException.NotPublished(id))` when `!quoting.isPublished() && !rules.ignorePublished()` (for `BookingQuoteUseCase`, which has no rules, always enforce). This also brings the dead `NotPublished` advice/adapter mappings to life.
- **Effort:** M

#### A2 [HIGH] Live-projection recompute reads through the commercials cache with no ordering guarantee against eviction — stale prices, and a publish that can silently never go live ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/application/usecases/live/MakeExcursionLiveUseCase.java:58`, `usecases/live/RecalculateUseCase.java:47`, `catalog/internal/application/listeners/live/LiveExcursionListener.java:58,63`, `catalog/internal/infrastructure/commercials/CommercialsCacheEvictionListener.java:26-29,46-54`
- **Problem:** Both live use cases load via `commercials.findById(...)` — the `@Cacheable` read (`CachingExcursionCommercialsRepository.java:47-50`). Cache eviction happens in a *separate* synchronous `AFTER_COMMIT` listener, while `LiveExcursionListener` is an async `@ApplicationModuleListener` on the *same* events; the two have no `@Order`, so the async recompute task can start before the eviction runs and read the **pre-write** cached aggregate. Consequences: (a) after a price/schedule change the live row is refreshed with the *old* from-price and stays wrong until the next event or the 01:00 sweep; (b) on `ExcursionPublished`, `MakeExcursionLiveUseCase` can read a stale still-unpublished aggregate, return `ExcursionNotPublished` — and the listener discards that `Result` without a log (see A9), so the excursion **never goes live** until some other event fires. `CommercialsCacheEvictionListener`'s own Javadoc (lines 26-29) admits make-live correctness depends on eviction having happened first, but nothing enforces that ordering. An in-flight concurrent customer read can also repopulate the cache with a pre-write snapshot right after eviction, hitting the same window.
- **Fix:** in `MakeExcursionLiveUseCase` and `RecalculateUseCase`, load via `findByIdForEdit` (always-fresh assembly; recompute is rare so losing the cache costs nothing), or add a `findByIdFresh` alias if "ForEdit" reads wrong in a projection context. Additionally have the listener log-and-rethrow on a `NotPublished`/`NotFound` failure from a `Published` event so Modulith's incomplete-publication retry gets a second chance.
- **Effort:** S

#### A3 [HIGH] `MakeExcursionLiveUseCase` has no `@Transactional` and the "one LIVE row" invariant has no database guard — concurrent listeners can mint duplicate LIVE rows and poison `findLive` ✅ Fixed 2026-07-26

> **What landed:** `@Transactional` on both `MakeExcursionLiveUseCase.execute` and `TakeExcursionOfflineUseCase.execute` (house convention regardless), plus `uq_live_excursions_live_excursion` — the partial unique index `(excursion_id) WHERE state = .LIVE.` the domain Javadoc already called "the intended database guard" — in migration `V13`, with a dedupe keeping the most recently gone-live row. The second concurrent insert now fails instead of poisoning `findLive`.
- **Where:** `catalog/internal/application/usecases/live/MakeExcursionLiveUseCase.java:47-55` (no `@Transactional`; check-then-mint), `usecases/live/TakeExcursionOfflineUseCase.java:25-29` (also unannotated), `usecases/live/RecalculateUseCase.java:42-44` (has it — the inconsistency proves the omission)
- **Problem:** `MakeExcursionLiveUseCase.execute` does `findLive → (absent) → save` with no transaction. `LiveExcursion`'s Javadoc says the one-LIVE rule "is enforced by the application; a partial unique index on `(excursion_id) WHERE state = 'LIVE'` is the intended database guard" (`catalog/internal/domain/live/LiveExcursion.java:30-33`) — but that index exists in **neither** `src/main/resources/schema.sql` (only the gin index on `sellable_dates`, line 34) **nor** `src/main/resources/db/create.sql:36`. An `ExcursionPublished` listener invocation racing a `CommercialsEvent` recompute (both async, both able to mint via `save(liveExcursionFactory.create(...))` — `RecalculateUseCase.java:70-73`) can therefore create two LIVE rows. Once that happens, `repo.findLive` (an `Optional` lookup) will break on the non-unique result, which makes every subsequent recompute/take-offline for that excursion fail — a poisoned projection needing manual cleanup.
- **Fix:** add `@Transactional` to both unannotated `execute` methods (house convention regardless), and add the partial unique index to `schema.sql` + `db/create.sql` so the second concurrent insert fails instead of succeeding; treat the constraint violation in `MakeExcursionLiveUseCase` as "already live". (Schema part is CC-4 territory — see cross-cutting section.)
- **Effort:** S

#### A4 [MED] `LiveExcursionListener` routes 11 of 13 excursion event types to a no-op stub — live-row card fields go permanently stale ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/application/listeners/live/LiveExcursionListener.java:46-52` (default branch → `recompute.recompute(...)`), `catalog/internal/application/live/LiveRecomputeStub.java:22-25` (logs and ignores), `catalog/internal/domain/live/LiveExcursion.java:150-154` (`refresh` touches only price + dates)
- **Problem:** Only `ExcursionPublished`/`ExcursionUnpublished` do real work; every other `ExcursionEvent` — `ContentChanged` (slug can be re-derived from a title edit), `ExcursionTypeChanged` (no publication guard on `Excursion.changeType`, verified at `catalog/internal/domain/excursion/Excursion.java:362-370`), `TransferRequirementChanged`, policy events — lands in `LiveRecomputeStub`, which does nothing. The daily sweep does not help: it goes through `RecalculateUseCase`, whose refresh path never touches `slug` / `excursionType` / `transferRequirement`. So editing the type, transfer requirement, or slug of a *published* excursion leaves the storefront card (and its type/transfer filters and URL key) stale until the excursion is unpublished and republished. The listener's Javadoc ("keeps the projection in step … every other excursion event recomputes it") describes intent, not behaviour.
- **Fix:** route the default branch to `RecalculateUseCase` and extend it to refresh the card fields (add them to `LiveExcursion.refresh`, or take-off-sale + remint when a card field changed). Then delete `LiveRecompute`/`LiveRecomputeStub` (see A10).
- **Effort:** M

#### A5 [MED] `CheapestRateUseCase` accepts `QuotingRules` in its command and silently drops them
- **Where:** `catalog/internal/application/usecases/commercial/quoting/CheapestRateUseCase.java:32-65` (Command carries `rules`), `:67-74` (`execute` calls `cheapestRate(command.from())` only); `catalog/internal/domain/commercials/Quoting.java:48` (`cheapestRate(LocalDate)` has no rules parameters)
- **Problem:** The Command Javadoc says it is "built via a factory so a command always carries resolved `QuotingRules`", and `QuotingAdminController` dutifully builds `forAdmin(applyOffer, applyRelease, ignorePublished, bookingDate)` and passes it (`catalog/internal/web/admin/QuotingAdminController.java:63-72`) — but `execute` never reads `command.rules()`. `ExcursionCommercials.cheapestRate` internally delegates to the *customer-default* `ratesForPeriod(from, end)` (`ExcursionCommercials.java:292-298`). An admin previewing "raw list price, offers off" or "as of a future booking date" gets an answer computed with offers **on**, release **on**, booking date **today** — a wrong price for the requested parameters, with no error.
- **Fix:** add `Optional<RateCalendar.Departure> cheapestRate(LocalDate from, boolean applyOffer, boolean applyRelease, LocalDate bookingDate)` to `Quoting` (the default keeps the current signature), and pass `command.rules()` through in `execute`. `ignorePublished` is handled by A1's gate.
- **Effort:** S

#### A6 [MED] Two different definitions of the "from" price: config rate window (default 30 days) vs hard-coded 90-day horizon
- **Where:** `catalog/internal/application/live/LiveFromPriceResolver.java:49` (`HORIZON_DAYS = 90`), `:64-71`; vs `catalog/internal/domain/commercials/ExcursionCommercials.java:292-293` (`cheapestRate` uses `config.rateWindowDays()`, default 30 — `config/CommercialConfig.java:37`)
- **Problem:** The showcase endpoint (`CheapestRateUseCase`) computes the "from" price over the excursion's configured rolling rate window; the live card's stored `fromPrice` is the cheapest over a fixed 90-day horizon. For any excursion whose cheapest departure lies beyond its rate window (e.g. a cheap late-season rate 60 days out with a 30-day window), the storefront card shows a lower "from …" price than the excursion's own showcase/cheapest-rate quote — a customer-visible price inconsistency. The admin knob `rateWindowDays` (settable via `AdjustCommercialConfigUseCase`) silently has no effect on the card.
- **Fix:** in `LiveFromPriceResolver.resolve`, derive the cheapest price from the first `config.rateWindowDays()` days of the calendar (the commercials instance is already in hand) while still materialising `sellableDates` over the longer horizon; or, if the 90-day card price is intentional, document the divergence on both sides.
- **Effort:** S

#### A7 [MED] `ExcursionContentLogListener` is the only non-idempotent log listener — event redelivery appends duplicate content versions
- **Where:** `catalog/internal/application/listeners/logs/ExcursionContentLogListener.java:23-26`; contrast `logs/AreaTransferLogListener.java:32-37`, `logs/ChildrenPolicyLogListener.java:33-39`, `logs/CancellationPolicyLogListener.java:32-38`
- **Problem:** Its three siblings all guard against redelivery (`findById(...).isPresent() → return`) and say so in their Javadoc. `ExcursionContentLogListener.on` unconditionally `log.save(ExcursionContentLogEntry.of(...))` — under Modulith at-least-once delivery (incomplete-publication resubmission after a crash/restart), a redelivered `ContentChanged` appends a duplicate version snapshot, corrupting the version history the admin UI shows.
- **Fix:** make `ContentChanged` carry a deterministic version/event id and key the log entry by it, or cheaper: skip the save when the latest entry for the excursion equals the event's content snapshot.
- **Effort:** S

#### A8 [MED] The documented markup resweep does not exist — no catalog listener consumes `MarkupEvent`, and `LiveRecompute.recomputeAll` has no caller
- **Where:** `catalog/internal/application/listeners/live/LiveExcursionListener.java:22-23` ("Markup change — … all published excursions are reswept"), `catalog/internal/application/live/LiveRecompute.java:9-11,27-28`; `markup/MarkupEvent.java:21` (the event exists)
- **Problem:** The listener has handlers for `ExcursionEvent` and `CommercialsEvent` only; a grep of the catalog module finds zero references to `MarkupEvent`. `recomputeAll` is declared on the port and stubbed, never invoked. Today this is *probably* harmless — the row stores supplier-NET and the storefront applies markup at read time — but then the Javadoc on two classes documents machinery that neither exists nor is needed, and a future maintainer adding a markup-dependent stored figure (e.g. a retail sort key) will wrongly assume the resweep is wired.
- **Fix:** decide: if no stored figure depends on markup, delete the markup bullets from both Javadocs and drop `recomputeAll` from the port; otherwise add an `@ApplicationModuleListener on(MarkupEvent.Changed)` that triggers the sweep (the daily job's loop is reusable).
- **Effort:** S

#### A9 [MED] All four reconciliation/live listeners silently discard `Result` failures ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/application/listeners/live/LiveExcursionListener.java:58,63,68`, `listeners/excursion/supplier/SupplierDeactivationListener.java:51-53`, `listeners/excursion/referance/ExcursionRefDeactivationListener.java:73-75`, `listeners/excursion/transferareas/TransferAreaDeactivationListener.java:44-46`
- **Problem:** Every `useCase.execute(...)` return value is dropped. Because failures travel inside `Result` (not exceptions), the Modulith publication completes successfully and there is **no log line, no retry** — a failed auto-unpublish after a supplier suspension, a failed unassign, or the never-went-live case from A2 all vanish without trace. (Benign expected failures like `InvalidPublication` on an already-unpublished excursion make blanket rethrowing wrong, which is presumably why the values were dropped — but that is an argument for logging, not for silence.)
- **Fix:** fold every result: success → no-op; failure → `log.warn("<action> failed for {}: {}", id, failure)` and, for the live listener's publish path, rethrow so the registry retries (A2).
- **Effort:** S

### Organization

#### A10 [MED] Two parallel mechanisms maintain the same projection: the `LiveRecompute` port (stubbed) and the live use cases ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/application/live/LiveRecompute.java:13` ("Implemented by an application service (to be added)"), `live/LiveRecomputeStub.java:17-18`, vs `usecases/live/{MakeExcursionLive,TakeExcursionOffline,Recalculate}UseCase.java`; `LiveExcursionListener.java:32-35` injects **both**
- **Problem:** The listener dispatches some events through the port (no-op stub) and others through the use cases, which already implement exactly what the port promises (`recompute` ≈ `RecalculateUseCase`, `remove` ≈ `TakeExcursionOfflineUseCase`). The sibling transfers module resolved the same split by implementing its port for real (`transfers/internal/application/live/TransferLiveRecomputeService.java`); catalog instead kept both halves. Any reader must reverse-engineer which path is live for which event — and A4 shows the split already caused a functional hole.
- **Fix:** pick one shape: either implement `LiveRecompute` as a thin service delegating to the use cases and route *all* listener traffic through it (transfers pattern), or delete port + stub and let the listener call the use cases for every event. Either way `LiveRecomputeStub`'s "Replace me" contract stops silently absorbing events.
- **Effort:** M

#### A11 [LOW] ✅ Resolved by deletion (verified 2026-09-05: `Update{FromPrice,BookingCount,ReviewStats}UseCase` and `LiveRecomputeStub` no longer exist in the tree; `usecases/live/` holds only the four real use cases) — kept as the decision record.

#### A11 (original) Three live use cases were unreachable `UnsupportedOperationException` scaffolding
- **Where:** `catalog/internal/application/usecases/live/UpdateFromPriceUseCase.java:28-31`, `usecases/live/UpdateBookingCountUseCase.java:28-31`, `usecases/live/UpdateReviewStatsUseCase.java:29-32`
- **Problem:** All three throw `UnsupportedOperationException` from `execute` and have no callers anywhere (verified module-wide). `UpdateFromPriceUseCase` is additionally redundant by design now — `RecalculateUseCase` owns from-price refresh. They are registered Spring beans that can only blow up if ever wired.
- **Fix:** delete `UpdateFromPriceUseCase`; keep (or delete and re-add later) the booking-count/review-stats pair only when the feeding modules exist — a `// wired by the future review module` comment beats a live bean that throws.
- **Effort:** S

### Readability

#### A12 [LOW] `QuotingQueries` upcasts with an identity lambda and its `loadBySlug` Javadoc claims a cache that does not exist
- **Where:** `catalog/internal/application/usecases/commercial/QuotingQueries.java:28-36`
- **Problem:** `.map(commercial -> commercial)` (twice) is an obscure way to spell the `ExcursionCommercials → Quoting` upcast — it reads like a mistake. Worse, both methods' Javadoc says "(cached) commercials", but only `findById` is `@Cacheable`; `findBySlug` delegates straight to the assembling adapter (`catalog/internal/infrastructure/commercials/CachingExcursionCommercialsRepository.java:58-61`) — see A15 for the performance half of this.
- **Fix:** `.map(Quoting.class::cast)` with a one-line "upcast to the read view" comment, and fix the `loadBySlug` Javadoc (or make it true per A15).
- **Effort:** S

#### A13 [LOW] `CommercialsUseCase` class Javadoc is structurally malformed — the behaviour `<ul>` is attached to the `@param` tag
- **Where:** `catalog/internal/application/usecases/commercial/CommercialsUseCase.java:20-32`
- **Problem:** The comment interleaves prose → `@param I` / `@param S` → a `<ul>` describing `getById`/`save` → another `<p>`. Everything after the first block tag belongs to the tag section, so generated Javadoc renders the method list and the ownership warning as part of `@param S`. The identical layout is copy-pasted into `LiveExcursionUseCase.java:20-28`.
- **Fix:** move the `<ul>` and the "No supplier-ownership guard yet" paragraph above the `@param` tags in both files.
- **Effort:** S

#### A14 [LOW] `usecases/package-info.java` says the package is "Empty for now"
- **Where:** `catalog/internal/application/usecases/package-info.java:3`
- **Problem:** "Empty for now; the per-platform use cases will be (re)introduced here as the write side is rebuilt" — the package tree now holds ~60 use cases across `excursion/`, `commercial/` and `live/`. Actively misleading for newcomers (also logged under CC-8).
- **Fix:** rewrite to describe the three sub-trees and the two base-class patterns.
- **Effort:** S

### Performance

#### A15 [MED] Every cart quote assembles the commercials aggregate from scratch — the slug path bypasses the cache the id path relies on
- **Where:** `catalog/internal/application/BookingPricingAdapter.java:51` (always quotes by slug), `usecases/commercial/QuotingQueries.java:33-36`, `catalog/internal/infrastructure/commercials/CachingExcursionCommercialsRepository.java:58-61` (uncached delegate)
- **Problem:** The caching layer exists precisely because "the storefront reads a hot excursion's commercials on every quote" (its own Javadoc) — but the hottest caller, the booking/cart SPI, quotes by slug, and `findBySlug` is a straight pass-through to the assembling adapter (excursion + price rules + schedules + stop-sales + offers + config: ~6 queries per add-to-cart / cart reprice). The Caffeine cache only ever serves the id path.
- **Fix:** resolve slug → excursion id (small, separately cacheable lookup or reuse `ExcursionQueries`), then call the cached `findById`; or make the adapter pass the excursion id it often already has. Keep A1 in mind — the same seam is where the published gate belongs.
- **Effort:** M

#### A16 [LOW] `RatesForPeriodUseCase` accepts an unbounded date range; only the storefront controller caps it
- **Where:** `catalog/internal/application/usecases/commercial/quoting/RatesForPeriodUseCase.java:72-81`; capped caller `catalog/internal/web/storefront/LiveExcursionStorefrontController.java:158-161` (3 months), uncapped caller `catalog/internal/web/admin/QuotingAdminController.java:50-61`
- **Problem:** The calendar walk is per-day with per-departure pricing; an admin request for a 50-year range walks ~18k days on one thread. The domain only guards inversion, not size, so every new caller must remember its own cap (the admin one already forgot).
- **Fix:** clamp `to` to `from + N` (e.g. 366 days) inside the use case — a use-case-level policy every caller inherits — and document it.
- **Effort:** S

#### A17 [LOW] `BookingPricingAdapter.bookingFields` does a full read-model row load plus one gateway call per booking field on every quote
- **Where:** `catalog/internal/application/BookingPricingAdapter.java:102-123`
- **Problem:** Each quote loads the entire `ExcursionRow` via `excursionQueries.byId` just for its `bookingFields`, then resolves each assignment with an individual `excursionRefs.bookingField(...)` lookup — an N+1 across the module seam, repeated on every cart reprice. Bounded (a handful of fields) but pure overhead on the hot path; the excursionref gateway definitions are ideal cache candidates.
- **Fix:** add a batch `bookingFields(Collection<UUID>)` to `ExcursionRefGateway` (or cache single lookups), and expose a narrow "booking fields by excursion" query instead of the whole row.
- **Effort:** M

## Minor items (uncurated)

- Package name typo: `listeners/excursion/referance/` → "reference" (`ExcursionRefDeactivationListener`'s package); test package repeats the typo, so renaming touches both.
- `live/LiveExcursionFactory.java:43-44` passes `reviews.average()` as **both** the fake and the real average rating, and the provider feeds `BigDecimal.ZERO` rather than the `null` that `SocialProof`'s Javadoc promises ("rating null until fed") — live rows show a 0.00 rating instead of "no rating". Will matter the moment the provider goes real (CC-9).
- `quoting/QuotingRules.java:34` null-defaults `bookingDate` in the private constructor and `CheapestRateUseCase.Command`/`RatesForPeriodUseCase.Command` null-default `rules` again (`CheapestRateUseCase.java:41`) — dead belt-and-braces given all factories already pass non-null; one canonical defaulting spot would do.
- `live/LiveExcursionRecomputeJob.java:59` pages with no explicit sort; rows published mid-sweep can shift pages. Harmless for a safety net (next night catches strays) but worth a sort-by-id for determinism.
- `../../CommercialsEvent.java:11-14` says the event's consumer "today" is only the commercials cache — `LiveExcursionListener` and `LiveCardCacheEvictionListener` also consume it (Javadoc drift, CC-8).
- `application/ExcursionReferenceValidator.java` is public with public methods (needed: used from `usecases/excursion/*` sub-packages) — fine, but its non-throwing half (`findInactiveReferences`) fires up to 5 gateway round-trips per referenced id on every publish-readiness check; same batching remark as A17.

## Cross-cutting items affecting this module

- **CC-1** ✅ **Guard added 2026-07-26** — `CommercialsUseCase.getOwnedBy(excursionId, requesterSupplierId)` is the commercials counterpart of `ExcursionUseCase.getOwnedBy`, with the same 404-not-403 semantics, plus `ExcursionCommercials.supplierId()`. The banner that used to say the guard was blocked on the domain exposing the supplier is corrected — that had stopped being true. All ten writes are still admin-path-gated only and still load through `getById`, so the guard has **no production caller yet**: it landed ahead of the first supplier-facing commercials endpoint because that is when its absence becomes a cross-tenant write, and its semantics are pinned by `CommercialsOwnershipGuardTest` in the meantime. The null-means-admin convention is copied deliberately (one shape for the module) rather than improved — that is application-excursion A12's job, for both halves at once.
- **CC-4** — three local manifestations: (1) the one-LIVE-row partial unique index is documented as "intended" (`catalog/internal/domain/live/LiveExcursion.java:33`) but absent from both `src/main/resources/schema.sql` and `src/main/resources/db/create.sql:36` (see A3); (2) the snapshot-carrying events this scope's log listeners depend on (`../../ExcursionEvent.java:93` `ContentChanged` full `ExcursionContent`; `:62,153,168` whole policy/transfer VOs) only fit `event_publication.serialized_event` because dev-only `schema.sql:7-8` widens it to `text` — `db/create.sql:17` still says `varchar(255)`, so a fresh non-dev schema breaks every content/policy event publish; (3) the gin index the live storefront filter needs is likewise `schema.sql`-only (`schema.sql:34`).
- **CC-7** — this slice is *better*-tested than the codebase norm (`src/test/java/com/example/demo/catalog/internal/application/Commercials*IntegrationTest`, `BookingQuoteUseCaseIntegrationTest`, five listener tests) — all `@SpringBootTest`-style, consistent with the global pattern. Untested: `LiveExcursionListener`, `MakeExcursionLiveUseCase`, `RecalculateUseCase`, `LiveExcursionRecomputeJob`, `ExcursionContentLogListener`, `AreaTransferLogListener`, `BookingPricingAdapter`.
- **CC-8** — partly stale by 2026-09-05: `usecases/package-info.java` no longer says "Empty for now", and `LiveRecomputeStub` is deleted; re-verify the `CommercialsEvent` consumer list and the markup-resweep javadocs before acting.
- **CC-9** — `application/live/ExcursionSocialProofProvider.java` placeholder zero counts (the known TODOs — the still-real half; the curation store + fulfilment count source are planned); the stub/scaffolding halves (`LiveRecomputeStub`, `Update*UseCase`) are deleted (see A11).

## Notes for the root summary

- A1 is cross-module in blast radius: the booking/cart module trusts `BookingPricing.quote` to refuse unsellable excursions; until the published gate lands in catalog quoting, cart/order flows can reference unpublished products — worth tracking as one item with the booking review.
- `catalog/internal/external/CurrencyGateway.convert` (per its Javadoc) returns the amount **unchanged when a rate is missing** — `LiveFromPriceResolver.sortAmount` then stores a non-EUR figure in the EUR sort key, silently mis-sorting price-ordered listings; the silent-fallback contract belongs to the currency module review.
- The transfers module already implements the live-recompute port pattern catalog stubs (`transfers/internal/application/live/TransferLiveRecomputeService.java`) — a good template for closing A4/A10.
