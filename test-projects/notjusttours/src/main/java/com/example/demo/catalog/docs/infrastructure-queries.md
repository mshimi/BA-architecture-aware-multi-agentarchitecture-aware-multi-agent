# catalog — Infrastructure & Queries/External Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 57 files reviewed · docs-only review, no code changed_
_Scope: `catalog/internal/infrastructure/**` (commercials 9, excursion 2, live 2, logs 8), `catalog/internal/queries/**` (root 14, inputs 5, views 11), `catalog/internal/external/*` (6 gateways). Generated jOOQ code in `target/generated-sources` excluded per brief._

## Infrastructure

### What's already good

- **The commercials caching stack is a textbook decorator**: `CachingExcursionCommercialsRepository` (`@Primary`, `@Cacheable` keyed by excursion id, `unless = "#result == null"` correctly relying on Spring's `Optional` unwrapping so empty results are never cached) + `CommercialsCacheEvictionListener` evicting a *single key* `AFTER_COMMIT` — and the shared-cached-instance hazard is explicitly designed around via the separate `findByIdForEdit` fresh-load path, documented in both the decorator and the domain port. The eviction listener subscribing to *both* `CommercialsEvent` and `ExcursionEvent` (because the aggregate embeds the excursion's publish flag) shows real cause-and-effect thinking, and it has its own test (`CommercialsCacheEvictionListenerTest`).
- **Eviction completeness holds for commercials**: the only writer of the commercial parts is `ExcursionCommercialsRepositoryAdapter.save`, reached exclusively through `CommercialsUseCase.save` which always publishes `CommercialsEvent.Changed` — no write path bypasses the eviction event.
- **Adapters are faithful, thin, and correctly layered**: package-private `XJpaRepository` + `@Repository` adapter implementing the plain domain port, exactly per house convention, across excursion, live and all four log sub-packages. The JPA "current as of today" filters (`PriceRuleJpaRepository.findActiveCurrentByExcursion` etc.) push retirement filtering into SQL with clear Javadoc on the window semantics.
- **`ExcursionJpaRepository`'s jsonb reference lookups** (`jsonb_exists(category_ids, :refId)`, the `jsonb_array_elements` scans for booking fields / transfer areas) are tidy, parameterised native queries returning only ids — no string concatenation, no entity hydration for what is an id-sweep.

### Findings

### Logic & correctness

#### I1 [HIGH] `save()` rewrites every loaded part with no optimistic locking — concurrent commercials edits silently revert each other ✅ Fixed 2026-07-26

> **What landed:** `@Version Long version` on `PriceRule`, `Schedule`, `StopSale` and `Offer` (migration `V14`), so the stale write fails with an optimistic-lock exception instead of silently reverting a colleague. `Long` rather than `long` because the existing rows load as null. `CommercialConfig` was left alone — it is a single row per excursion, not part of the saveAll rewrite that causes the lost update. The alternative fix (track which parts a command touched and save only those) remains the better long-term shape; this makes the loss loud rather than silent.
- **Where:** `catalog/internal/infrastructure/commercials/ExcursionCommercialsRepositoryAdapter.java:55-64`
- **Problem:** `save` does `saveAll` of *all* price rules, schedules, stop-sales and offers held by the aggregate, and no catalog entity carries `@Version` (grep: zero hits in the module). Two admins editing the same excursion concurrently each load the full part set via `findByIdForEdit`; whoever saves second writes back their *stale copies of the parts they didn't touch*, overwriting the first admin's committed change (classic lost update — e.g. A deactivates rule R1, B edits rule R2, B's save re-persists the still-ACTIVE stale R1).
- **Fix:** add `@Version` to `PriceRule`, `Schedule`, `StopSale`, `Offer`, `CommercialConfig` so the stale write fails with an optimistic-lock exception (surface it as a `CommercialsException` retry hint); alternatively have the aggregate track which parts a command actually touched and save only those.
- **Effort:** M

#### I2 [MED] The *edit* load is as-of-today filtered — expired-but-ACTIVE rows are unmanageable through the aggregate
- **Where:** `catalog/internal/infrastructure/commercials/ExcursionCommercialsRepositoryAdapter.java:71-75` and `:104-118`
- **Problem:** `findByIdForEdit` assembles through the same `findActiveCurrentByExcursion(…, LocalDate.now())` fetches as the quote path, so a rule/schedule/offer whose window already ended never enters the aggregate. The admin listing (jOOQ, `active=null`) still shows those rows, but any management command targeting one (deactivate, correct a mistake) resolves to not-found inside the aggregate — a row you can see but cannot act on. It also means domain invariant checks during edits run against a partial part set.
- **Fix:** give the ForEdit path unfiltered fetches (`findByExcursionIdOrderByCreatedAtDesc` already exists on every JPA repo); keep the as-of-today filter for the read/quote assembly only.
- **Effort:** S

#### I3 [MED] "At most one LIVE row" is app-level only — a duplicate breaks every storefront read of that excursion ✅ Fixed 2026-07-26
- **Where:** `catalog/internal/infrastructure/live/LiveExcursionJpaRepository.java:16-17`, `catalog/internal/infrastructure/live/LiveExcursionRepositoryAdapter.java:29-32`
- **Problem:** the "at most one for `State#LIVE`" invariant has no database backing: no partial unique index in `schema.sql` (which is dev-only anyway) nor `db/create.sql`, and ddl-auto cannot express one. The live row is minted by *two* independent async `@ApplicationModuleListener` paths (`ExcursionPublished` → `MakeExcursionLiveUseCase`; any `CommercialsEvent` → `RecalculateUseCase`, see `LiveExcursionListener.java:45-59`) whose check-then-insert can interleave and insert two LIVE rows. From then on `findByExcursionIdAndState` (returning `Optional`) throws `IncorrectResultSizeDataAccessException` — the excursion's detail page, card and cart validation all 500 until manual cleanup. Cites CC-4.
- **Fix:** `CREATE UNIQUE INDEX ... ON live_excursions (excursion_id) WHERE state = 'LIVE'` in the real schema source, and let the minting path treat the constraint violation as "already live" (idempotent).
- **Effort:** M

#### I4 [LOW] "Today" comes from `LocalDate.now()` in server-default timezone, uninjected
- **Where:** `catalog/internal/infrastructure/commercials/ExcursionCommercialsRepositoryAdapter.java:105-117`; also `queries/ScheduleViewJooqRepository.java:90`, `queries/PriceViewJooqRepository.java:80`, `queries/OfferViewJooqRepository.java:81`, `queries/StopSaleViewJooqRepository.java:81`
- **Problem:** every "current as of today" boundary (which rules quote, which offers show as bookable) flips at the *host's* midnight, not the business timezone; the day boundary silently moves if the deployment TZ changes, and none of it is testable without a real clock.
- **Fix:** inject a `Clock` (or a module-level `today()` supplier pinned to the business zone) into the adapter and the four jOOQ repos.
- **Effort:** S

### Readability

#### I5 [LOW] Adapter Javadoc describes a construction phase that is long over
- **Where:** `catalog/internal/infrastructure/commercials/ExcursionCommercialsRepositoryAdapter.java:25-26`
- **Problem:** "those are being filled in one at a time, so for now they throw `UnsupportedOperationException`" — every fetch method has been implemented for some time. (Related: the domain port `ExcursionCommercialsRepository.java:8-9` still claims the assembly includes "the resolved markup", which the adapter never assembles — noted for the domain reviewer.)
- **Fix:** delete the sentence; describe the actual per-part fetch strategy (active-current filter + config default fallback).
- **Effort:** S

## Queries & External

### What's already good

- **The jOOQ read side is disciplined**: typed dynamic `WHERE` built from `noCondition()` (never `:p is null or …` strings), whitelisted sort columns (no SQL injection via `?sort`), stable `created_at desc, id` tiebreakers on every listing so pagination is deterministic, `PageableExecutionUtils.getPage` so the count query is skipped when the page proves it unnecessary, and DB→domain mapping concentrated in exactly one `toRow`/`toView` per table — `LiveExcursionViewJooqRepository.toDetail` even reuses `ExcursionViewJooqRepository.toView` via `Record.into(Table)` so the excursion mapping exists once.
- **`StopSaleViewJooqRepository` avoids the classic N+1 and the join-fanout trap**: parents are paged first, then periods for the whole page batch-loaded with one `IN` query and grouped (`assemble`/`fetchPeriods`, `StopSaleViewJooqRepository.java:95-112`) — exactly the right shape for a paged parent+children read.
- **The six anti-corruption gateways genuinely confine foreign types**: every one maps to catalog-owned records (`SupplierSummaryInfo`, `CityInfo`, `BookingFieldDetailInfo`) and even re-declares enums (`ExcursionRefGateway.FieldType`/`Prefill`) so an upstream enum change becomes a compile error at the boundary, not silent drift. Batch shapes exist where a page needs them (`MarkupGateway.excursionMarkupPercents` — one call, positional order per the documented `MarkupProvider.resolve` contract; `SupplierGateway.summariesByIds`; `GeographyGateway.cities`), and all three logic-bearing gateways have tests.
- **`CachingExcursionCardQueries` gets the negative-caching question right**: an absent card is deliberately *not* cached (documented reasoning at `CachingExcursionCardQueries.java:17-21`), so a newly-live excursion appears immediately.
- Catalog does **not** exhibit the "load whole aggregate, filter in memory" read pattern seen elsewhere — all listing filters (including jsonb membership) execute in SQL.

### Findings

### Logic & correctness

#### Q6 [HIGH] "Active" filter for schedules and price rules tests the window *start*, not the *end* — currently-selling rows are classified inactive ✅ Fixed 2026-07-26
- **Where:** `catalog/internal/queries/ScheduleViewJooqRepository.java:85-98`, `catalog/internal/queries/PriceViewJooqRepository.java:75-87` (facade docs repeating it: `CommercialsQueries.java:37-55`)
- **Problem:** `active=true` requires `SEASON_FROM >= today` / `DEPARTURE_FROM >= today`. A schedule mid-season or a price rule whose departure window opened last month and runs for months — i.e. *the rows currently powering quotes* — fail that test and land in the `active=false` ("the rest") bucket. This contradicts (a) the repos' own Javadoc ("currently live"), (b) the sibling repos which correctly test the end bound (`OfferViewJooqRepository.java:76-86` uses `BOOKING_TILL >= today`, `StopSaleViewJooqRepository.java:76-90` uses `PERIOD_TO >= today`), and (c) the write/quote-side JPA filters (`ScheduleJpaRepository.java:21-29` — `season.until >= today`; `PriceRuleJpaRepository.java:21-30` — `departure.till`/`booking.till >= today`). This is the concrete drift cost of maintaining the same lifecycle predicate twice (JPQL for quoting, jOOQ for listing).
- **Fix:** flip to the end bounds: `SEASON_UNTIL.isNull().or(SEASON_UNTIL.ge(today))` and `DEPARTURE_TILL.isNull().or(DEPARTURE_TILL.ge(today))` (mirror the booking window too if parity with the quote filter is wanted), and negate for the complement. Add a repo-level test asserting the jOOQ "active" set equals the JPA "current" set on a mid-window fixture.
- **Effort:** S

#### Q7 [MED] Admin title search scans the raw JSON document — `"english"` or `"value"` matches every excursion ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/queries/ExcursionViewJooqRepository.java:181-186`
- **Problem:** `titleMatches` runs `jsonb_each_text(content_title)` over the *whole* Title document, whose only top-level entry is `text` → the nested translations object. So `v` is the serialized JSON `{"ENGLISH": {"value": "Felucca ride"}}` and the `ilike` matches JSON keys and language names as well as title text: searching "value", "english", or `{"` returns the entire catalog. The live repo already implements the correct shape (`LiveExcursionViewJooqRepository.java:193-203` — `jsonb_each({0} -> 'text') … t.v ->> 'value'`).
- **Fix:** replace with the live repo's `-> 'text'`-scoped form (or extract that condition into a shared helper used by both repos).
- **Effort:** S

#### Q8 [MED] Live-card cache can re-cache a stale "still live" card in the eviction/projection race window
- **Where:** `catalog/internal/queries/LiveCardCacheEvictionListener.java:43-51`, `catalog/internal/queries/CachingExcursionCardQueries.java:32-35`
- **Problem:** eviction runs synchronously `AFTER_COMMIT` of the *source* write, but the `live_excursions` row is only updated later by an async `@ApplicationModuleListener` in its own transaction (`LiveExcursionListener.java:45-59`), and that projection write publishes no event (`LiveExcursionUseCase.java:54-64`). Any card read landing between the eviction and the projection commit re-caches the *old* projection state — after an unpublish or an off-sale commercials change, a "still live" card can then be served for up to the 30-minute TTL (`application.properties:28`), directly contradicting the listener's "a cached 'still live' card must not outlive it" claim. Cart/booking validation via `ExcursionCardQueries.liveCard` consumes exactly this cache.
- **Fix:** evict from the projection write path as well — have `MakeExcursionLiveUseCase` / `TakeExcursionOfflineUseCase` / `RecalculateUseCase` publish a small internal `LiveRowChanged(excursionId)` event that the listener also handles (or call the `CacheManager` directly after the live-row save).
- **Effort:** S

### Organization

#### Q9 [LOW] `ExcursionRow`'s "JPQL boundary" constructor is vestigial — the catalog read side is jOOQ-only
- **Where:** `catalog/internal/queries/views/ExcursionRow.java:39-45` and `:114-175`
- **Problem:** the Javadoc sells the 44-parameter second constructor as the `select new ExcursionRow(…)` JPQL mapping point and tells consumers "of either repository (JPQL or jOOQ)" — but no JPQL projection exists anywhere (grep: the only caller is `ExcursionViewJooqRepository.toView:226`). The dual-read-repository story this row was designed for never materialised in catalog; the doc actively misleads about where mapping happens.
- **Fix:** reword both paragraphs to describe the jOOQ-only reality; consider narrowing the transforming constructor to a named static factory (`fromDomain(...)`) so the record has one obvious construction path.
- **Effort:** S

### Readability

#### Q10 [LOW] "Not in the generated meta-model" comments are stale — both columns are generated now ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/queries/LiveExcursionViewJooqRepository.java:247-255` (`sellableOn`) and `:326-333` (`sortPriceBase`)
- **Problem:** both comments justify stringly-typed `DSL.field(DSL.name(...))` references because the column is "not in the generated meta-model" — but `db/create.sql:36` includes `sellable_dates` and `from_price_base_amount`, and the generated `LiveExcursions` class contains `SELLABLE_DATES` / `FROM_PRICE_BASE_AMOUNT`. The by-name references silently bypass compile-time safety the project already paid for.
- **Fix:** use `LIVE_EXCURSIONS.SELLABLE_DATES` / `LIVE_EXCURSIONS.FROM_PRICE_BASE_AMOUNT` and delete the comments.
- **Effort:** S

#### Q11 [LOW] `ExcursionQueries.getPaginated` Javadoc says free-text is *not* applied — it is ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/queries/ExcursionQueries.java:35-38`
- **Problem:** "The search's free-text `name` is not applied (see `searchViews`)" — there is no `name` field on `ExcursionSearch` (it has `title` + `supplierName`), and `searchViews` *does* apply both via `textMatch` (`ExcursionViewJooqRepository.java:157-160`). A maintainer trusting this doc would re-implement text filtering in the caller.
- **Fix:** replace with a sentence describing the actual OR-combined `title`/`supplierName` matching.
- **Effort:** S

#### Q12 [LOW] `LiveExcursionSearch` class Javadoc omits two of its own filters ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/queries/inputs/LiveExcursionSearch.java:25-35`
- **Problem:** the "so far" filter inventory misses `durationRange` and `availableOn`, both implemented and wired into `conditions()`.
- **Fix:** add them to the list (or drop the exhaustive inventory, which will keep drifting).
- **Effort:** S

### Performance

#### Q13 [MED] The hot storefront quote-by-slug path bypasses the commercials cache entirely
- **Where:** `catalog/internal/infrastructure/commercials/CachingExcursionCommercialsRepository.java:58-61`; consumed by `catalog/internal/application/usecases/commercial/QuotingQueries.java:33-36`
- **Problem:** only `findById` is `@Cacheable`; `findBySlug` is a plain pass-through to the assembling adapter (6 queries per call). Public storefront URLs are slug-based, so every slug-routed quote/calendar request re-assembles the aggregate — the exact hot path the cache was built for — while `QuotingQueries.loadBySlug`'s Javadoc ("the excursion's *(cached)* commercials by slug") claims otherwise.
- **Fix:** resolve slug → excursion id first (a small `@Cacheable` slug→id lookup, or `ExcursionRepository.findBySlug` returning just the id) and delegate to the cached `findById`; that also keeps eviction single-keyed by excursion id.
- **Effort:** S

#### Q14 [MED] Every storefront listing row hydrates the *full* `ExcursionRow` — ~15 jsonb deserializations per card ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/queries/LiveExcursionViewJooqRepository.java:104-122` and `:345-350`
- **Problem:** `searchViews` selects all columns of `live_excursions ⋈ excursions` and maps each row through `ExcursionViewJooqRepository.toView` — deserializing long descriptions, full itineraries, highlights, booking fields, policies and media sets for every card on every grid/search page, when a card renders roughly title, cover, price, proof and transfer flags. Unlike the single-card path this listing has no cache in front of it.
- **Fix:** introduce a card-scoped projection (select the ~10 card columns, map to a slim `LiveCardRow`) for `searchViews`, keeping `LiveExcursionDetail` for the by-slug/by-id detail reads.
- **Effort:** M

#### Q15 [MED] `jsonb_exists(...)` function form cannot use the GIN index the schema creates for it ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/queries/LiveExcursionViewJooqRepository.java:252-265` (`sellableOn`, `jsonbExists`, `jsonbExistsAny`)
- **Problem:** Postgres matches indexes to *operators*, not their function equivalents: `jsonb_exists(sellable_dates, :date)` never uses `idx_live_excursions_sellable_dates` (created and documented as the point of the index at `schema.sql:34-40` — that comment's claim is wrong), so the `availableOn` filter seq-scans `live_excursions` per request. The other `jsonbExists*` filters (guide languages, categories) have no index either way today, but will hit the same wall when one is added. (Also CC-4: the index only exists in dev — `schema.sql` line 1.)
- **Fix:** use an indexable form — containment `sellable_dates @> to_jsonb(:date::text)` (the default `jsonb_ops` GIN opclass supports `@>`), or the `?` operator via jOOQ's `??` escaping in plain-SQL templates; create the index in the production schema source.
- **Effort:** S

### Security

#### Q16 [LOW] Unknown user-supplied sort property throws `IllegalArgumentException` → 500
- **Where:** `catalog/internal/queries/ExcursionViewJooqRepository.java:208-216`; same pattern `ScheduleViewJooqRepository.java:112-119`, `PriceViewJooqRepository.java:101-109`, `OfferViewJooqRepository.java:100-109`, `StopSaleViewJooqRepository.java:126-133`
- **Problem:** the whitelist is the right injection defence, but the `default -> throw new IllegalArgumentException` escapes to the caller for any `?sort=whatever` a client sends; no module advice maps `IllegalArgumentException`, so a trivially crafted query string produces 500s (noise, alert fatigue). Cites CC-2.
- **Fix:** ignore unknown properties (fall through to the default order) or translate to a 400 in the web layer.
- **Effort:** S

## Minor items (uncurated)

- `CommercialsQueries.config` (`CommercialsQueries.java:77-83`) returns a persisted row verbatim even when its status is INACTIVE, while the quote path substitutes defaults for inactive configs (`ExcursionCommercialsRepositoryAdapter.java:120-124`) — the row carries `status` so a careful UI can tell, but the two "effective config" answers differ.
- `PriceRow`/`ScheduleRow`/`OfferRow` carry domain types (`Money`, `GroupBracket`, domain enums) into the read layer — pragmatic, but bends the "flat read-side records" convention; a domain refactor now ripples into views.
- `new PageImpl<>(all)` for `active=true` (`ScheduleViewJooqRepository.java:66-70` and siblings) discards the caller's `Pageable` — the returned page metadata reports page 0 / size = total, surprising for API consumers even though the behavior is documented.
- `ExcursionViewJooqRepository.stats` issues 4 queries (3 GROUP BYs + 1 scalar row); a single pass with `FILTER` aggregates or grouping sets would do — micro-optimization, dashboard-only.
- `LogQueries.java:9-11` is an empty `@Queries` class ("read methods will be (re)introduced per platform") — dead weight until then.
- `MarkupGateway.excursionMarkupPercents` (`MarkupGateway.java:45-49`) keys results by excursion id — duplicate excursion ids in one batch would silently collapse (harmless today, worth an assert).
- Builder style is split: hand-rolled builder in `LiveExcursionSort` vs Lombok `@Builder` on `ExcursionSearch`/`LiveExcursionSearch` in the same package.
- `ExcursionCommercialsRepositoryAdapter.assemble` costs 6 sequential queries per aggregate — fine behind the cache, but note the markup-change resweep recomputes *every* published excursion through it (application-layer concern, flagged for that reviewer).

## Cross-cutting evidence

- **CC-3** — the queries layer applies `pageable.getPageSize()` uncapped (`ExcursionViewJooqRepository.java:91-92`, `ScheduleViewJooqRepository.java:71-74` and siblings); whatever size the admin/list endpoints pass through is executed verbatim.
- **CC-4** — live-projection invariants live outside any real migration: the `sellable_dates` GIN index is dev-only (`schema.sql:1`, `:39-40` — and its comment's "jsonb_exists can use the index" claim is wrong, see Q15); no partial unique index backs the single-LIVE-row invariant (I3); hand-maintained `db/create.sql:36` already carries `sellable_dates`/`from_price_base_amount` while code comments claim the meta-model lacks them (Q10); the `excursions` row is jsonb-heavy (`ExcursionViewJooqRepository.java:237-260` deserializes 15 JSON columns).
- **CC-7** — catalog's read side and gateways *are* tested (`internal/queries/ExcursionQueriesIntegrationTest`, `LiveExcursionQueriesIntegrationTest`, `LiveExcursionListingIntegrationTest`, `ExcursionCardQueriesIntegrationTest`, `internal/infrastructure/commercials/CommercialsCacheEvictionListenerTest`, `internal/external/*GatewayTest` — all under `src/test/java/com/example/demo/catalog/`), but all context-loading style; no fast unit test pins the four commercials repos' lifecycle predicates, which is exactly where Q6 hid.
- **CC-8** — `queries/inputs/package-info.java:2-4` and `queries/views/package-info.java:2-4` both still say "Empty for now; … will be (re)introduced" while the packages hold 5 and 11 substantive files.
- **CC-9** — the social-proof placeholders surface in this scope as first-class read columns: `LiveExcursionRow.java:41-47` (`fake*` vs `real*` fields), `LiveExcursionViewJooqRepository.java:57-58` ("the popularity columns are the displayed ('fake') figures") and `:311-313` (storefront sorts rank by `FAKE_BOOKING_COUNT`/`FAKE_REVIEW_COUNT`/`FAKE_AVERAGE_RATING`).

## Notes for the root summary

- Domain port `ExcursionCommercialsRepository.java:8-9` claims the assembled aggregate includes "the resolved markup" — nothing assembles markup; domain-doc drift for the catalog domain reviewer.
- `CurrencyConverter`'s documented "amount unchanged when a rate is missing" pass-through (surfaced at `catalog/internal/external/CurrencyGateway.java:23-26`) means cross-currency storefront prices/sort keys silently degrade to wrong-currency numbers instead of failing — a currency-module design decision worth revisiting globally.
- `schema.sql:34-36`'s claim that `jsonb_exists(...)` can use a GIN index is factually wrong for stock Postgres (operator vs function) — global schema doc. ✅ Resolved 2026-08-04: the read side now uses the `?` / `?|` / `@>` operator forms (Q15) and the indexes ship in V2 + V13; the stale claim itself lived in a comment now superseded.
- `CommercialsUseCase.java:30-33` self-documents "No supplier-ownership guard yet" on all commercials write commands — CC-1 evidence in the application layer for that reviewer.
