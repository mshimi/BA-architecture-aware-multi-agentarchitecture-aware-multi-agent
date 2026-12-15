# analytics — Module Improvement Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 15 files reviewed (13 main + 2 tests) · docs-only review, no code changed_
_Scope: `analytics/` root (AnalyticsEvent, package-info) + `analytics/internal/{application,domain,infrastructure,queries,web}` + `src/test/java/com/example/demo/analytics/`. The ingestion beacon itself lives in catalog (`catalog/internal/web/storefront/StorefrontTrackingController.java`, `StorefrontVisitTrackingAdvice.java`) — reviewed for context, findings written only against analytics files._

## Purpose

Analytics is a passive, event-only module: producers (the catalog storefront — the `/api/track/excursion-view` beacon and a response-body advice on the excursion detail endpoint) publish `AnalyticsEvent.ExcursionViewed`; `VisitRecorder` persists each as an append-only `excursion_visits` row; an admin-only read surface (`GET /api/admin/analytics/excursion-visits`, ROLE_ADMIN via the global path rule) folds the rows into a total + per-excursion ranking via jOOQ. It depends on nothing but `shared` and publishes nothing.

## Current-state map

```
analytics/
├─ AnalyticsEvent.java        — sealed contract: ExcursionViewed (consumer-owns-the-contract pattern)
├─ package-info.java          — accurate module doc
└─ internal/
   ├─ application/VisitRecorder.java            — @ApplicationModuleListener → save row (sole behaviour)
   ├─ domain/ExcursionVisit.java                — append-only entity; 3 single-column indexes
   ├─ domain/ExcursionVisitRepository.java      — plain port (save + countByExcursion)
   ├─ infrastructure/{ExcursionVisitJpaRepository, ExcursionVisitRepositoryAdapter} — package-private Spring Data + @Repository adapter
   ├─ queries/AnalyticsQueries.java             — @Queries facade (no cache)
   ├─ queries/AnalyticsFilter.java              — builder, all-optional AND criteria
   ├─ queries/AnalyticsVisitJooqRepository.java — plain-SQL jOOQ: total + grouped counts
   ├─ queries/views/{ExcursionVisitCount, ExcursionVisitReport}
   └─ web/AnalyticsAdminController.java         — /api/admin/analytics/excursion-visits (returns queries view directly)
Tests: VisitRecorderTest (real unit test), AnalyticsAdminControllerTest (@SpringBootTest + MockMvc, incl. admin-only check).
```

## Top priorities

1. **F5 [MED]** Ingestion stores whatever the client sent — any UUID, no dedup, no rate cap anywhere in the chain — so the visits table and the "most viewed" ranking are trivially poisonable.
2. **F4 [MED]** `excursion_visits` grows forever (one row per page view) and every admin report is two full aggregations over the whole table, uncached.
3. **F1 [MED]** An over-long `language`/`country` value makes the insert fail after commit, leaving a poison event publication that is retried on every restart.
4. **F6 [MED]** Visit rows tie `user_id` to browsing history indefinitely — no retention window and no erasure when a user is deleted.
5. **CC-3** The admin `limit` parameter is unbounded (see Cross-cutting).

## What's already good

- **Textbook module layering** in miniature: plain repository port in `domain` (`ExcursionVisitRepository`), package-private Spring Data + `@Repository` adapter in `infrastructure`, `@Queries` facade over a self-contained jOOQ repository, package-private `@RestController` — exactly the house conventions, at the right size.
- **The date range is done correctly**: inclusive days become a half-open UTC interval (`AnalyticsVisitJooqRepository.java:66-71`, `to().plusDays(1)` + `lt`) — the classic timestamp off-by-one avoided, and Javadoc (`AnalyticsFilter.java:9-11`) matches the code.
- **Injection-safe read side**: all filters go through jOOQ bind values (`conditions`, `AnalyticsVisitJooqRepository.java:61-82`); enums are mapped via `.name()`, never string-concatenated.
- **`package-info.java` is accurate** (event-only, admin-read-only, depends only on shared — all verified true), a counterexample to the stale-docs pattern (CC-8), and `VisitRecorderTest` is a genuine unit test with a hand-rolled capturing repository.

## Findings

### Logic & correctness

#### F1 [MED] Unvalidated string lengths can turn a visit event into a poison publication
- **Where:** `analytics/internal/domain/ExcursionVisit.java:43-51`, `analytics/internal/application/VisitRecorder.java:23-26`
- **Problem:** `language` and `country` are persisted as-is into default `varchar(255)` columns (`db/create.sql:30`). Both originate from client-controlled input (the beacon request body's free-form `language`, the `lang` cookie, the spoofable `CF-IPCountry` header — see the catalog producers). A value over 255 chars makes `VisitRecorder`'s insert throw *after* the producing transaction committed; `@ApplicationModuleListener` leaves the event publication incomplete, and the deterministic failure is re-attempted on every restart/resubmission — a permanently stuck poison event per bad beacon.
- **Fix:** normalize in `ExcursionVisit.from(...)`: truncate `language` to a BCP-47-sized cap (~35 chars), `country` to 2 chars (or null when not exactly ISO-3166 alpha-2), and declare matching `@Column(length = …)`.
- **Effort:** S

### Organization

#### F2 [LOW] `countByExcursion` is a dead port method
- **Where:** `analytics/internal/domain/ExcursionVisitRepository.java:11`, `analytics/internal/infrastructure/ExcursionVisitRepositoryAdapter.java:24-26`, `analytics/internal/infrastructure/ExcursionVisitJpaRepository.java:10`
- **Problem:** `countByExcursion` has zero production callers (only the adapter chain and a test double implement/exercise it). It looks pre-built for the catalog social-proof counts, which are currently placeholders (CC-9) — until that consumer exists it's speculative API in three files.
- **Fix:** delete the method from port, adapter and JPA repository (trivially re-added when a consumer arrives), or wire the catalog social-proof to it and remove the placeholder.
- **Effort:** S

#### F3 [LOW] Controller returns the queries-layer view directly
- **Where:** `analytics/internal/web/AnalyticsAdminController.java:35-51`
- **Problem:** the endpoint returns `internal.queries.views.ExcursionVisitReport` straight from the read side; the house convention is response records + mappers in `web/views`, keeping the HTTP contract decoupled from the query row shape. Harmless at one endpoint, but the first divergence (e.g. adding excursion titles to the response) forces either a breaking change or the missing mapper anyway.
- **Fix:** accept the shortcut consciously (a one-line note in the class Javadoc), or add a thin `web/views` record when the surface grows.
- **Effort:** S

### Performance

#### F4 [MED] Append-only visits table with no retention story, full-scan aggregation and no cache
- **Where:** `analytics/internal/queries/AnalyticsVisitJooqRepository.java:42-59`, `analytics/internal/domain/ExcursionVisit.java:23-26`
- **Problem:** every storefront excursion view (beacon *and* SSR advice — two producers can fire for one page view) appends a row forever; there is no rollup, partitioning, archival or TTL. Each admin report runs two aggregations over the whole table (`totalVisits` + `countsByExcursion`) with no Caffeine cache, unlike the module's read-side siblings. The three single-column indexes don't serve the natural query (per-excursion counts over a date range → composite `(excursion_id, viewed_at)`), and `visitor_type`/`device`/`country` filters always scan. At storefront traffic volumes this is millions of rows per year and a seq-scan-per-dashboard-load.
- **Fix:** short term: composite index `(excursion_id, viewed_at)` + a short-TTL cache on `AnalyticsQueries.excursionVisits` (admin dashboards tolerate minutes-stale data); medium term: a daily rollup table (excursion_id, day, visitor_type, device, country, count) written by a scheduled fold, with raw rows pruned after a retention window (which also resolves F6).
- **Effort:** M

### Security

#### F5 [MED] Ingestion persists unvalidated client claims — visit data is trivially poisonable and unbounded
- **Where:** `analytics/internal/application/VisitRecorder.java:23-26`, `analytics/AnalyticsEvent.java:31-38`
- **Problem:** `VisitRecorder` saves every `ExcursionViewed` verbatim: no check that `excursionId` references any excursion (any random UUID creates rows — unbounded cardinality), no dedup (the same visitor refreshing produces unlimited rows), and no rate limiting anywhere in the chain (the catalog beacon is open to every guest-token holder, and guest tokens never expire — CC-5). A trivial script can fabricate arbitrary "most viewed" rankings — the exact numbers this module exists to make admin decisions from — or bloat the table at will. Throttling belongs at the web edge (catalog), but analytics is the module that chooses to persist blindly and is where the damage lands.
- **Fix:** in `VisitRecorder`: (a) drop events whose `excursionId` is unknown — either via a lightweight existence check through an SPI port (keeps the no-foreign-module rule) or by validating against a cached id set; (b) cheap dedup, e.g. skip when the same `(userId, excursionId)` already has a visit in the last few minutes. Flag the missing edge throttle to the catalog module (see Notes).
- **Effort:** M

#### F6 [MED] Per-user browsing history retained forever with no erasure path
- **Where:** `analytics/internal/domain/ExcursionVisit.java:36-37` and `:43-51`
- **Problem:** each row links `user_id` to what was viewed, when, from which country/device — personal data under GDPR-style rules. There is no retention limit, and when a user is deleted in iam (the `DELETED` user state exists), their visit rows remain attached to their id indefinitely; nothing in analytics listens for user deletion.
- **Fix:** add a retention/anonymization job (null out `user_id` after N months — the reports only group by excursion/visitor_type, so aggregates survive), and an `@ApplicationModuleListener` on the iam user-deletion event that nulls `user_id` for that user. Pairs naturally with F4's rollup+prune.
- **Effort:** M

## Minor items (uncurated)

- `VisitRecorder.on` is not strictly idempotent: `ExcursionVisit.from` mints a fresh UUID per attempt, so a listener re-execution after an insert-that-committed-but-wasn't-acked duplicates a row (`analytics/internal/domain/ExcursionVisit.java:68-70`). Tolerable for analytics; a deterministic id (hash of event fields) would close it.
- `AnalyticsQueries.excursionVisits` issues two separate statements (`AnalyticsQueries.java:20-22`); a single grouped query with a window/`GROUPING SETS` total would halve the scan cost — subsumed by F4's rollup if taken.
- `AnalyticsVisitJooqRepository.countsByExcursion` selects `count()` as `Field<Integer>` then reads it back as `Long` (`AnalyticsVisitJooqRepository.java:44-52`) — works via jOOQ conversion, but declaring the field as `Long` says what's meant.
- `AnalyticsFilter.country` is compared exactly (`AnalyticsVisitJooqRepository.java:78-80`) while stored values come from a spoofable header with no case normalization — filters can silently miss rows (fold into F1's normalization).

## Cross-cutting items affecting this module

- **CC-2 (error contract):** analytics has no module `@RestControllerAdvice`; a malformed `excursionId`/`visitorType`/`from` query param on `AnalyticsAdminController.java:36-42` surfaces as the default Spring error body, unlike modules with scoped advices.
- **CC-3 (unbounded pagination):** `limit` is passed through with no upper bound — `AnalyticsAdminController.java:42` → `AnalyticsVisitJooqRepository.java:43` guards only null/≤0, so `limit=2000000000` is accepted verbatim into the SQL `LIMIT`.
- **CC-4 (schema management):** `excursion_visits` sits in hand-maintained `db/create.sql:30` (jOOQ codegen source) with everything defaulted to `varchar(255)` — any column added for F1/F3 must be hand-edited there, and the F3 composite index exists today only as JPA `@Index` metadata under `ddl-auto`.
- **CC-5 (token lifecycle):** non-expiring guest tokens amplify F4 — a single harvested guest token feeds the beacon indefinitely (evidence local to F4; token issue owned by security/iam).
- **CC-7 (test shape):** 2 test classes — `VisitRecorderTest` is a real unit test (positive deviation); `AnalyticsAdminControllerTest` is `@SpringBootTest`+MockMvc and does cover admin-only access, but nothing tests the jOOQ date-range boundaries, the limit default, or country/language edge values.
- **CC-8 (stale docs):** does **not** manifest — `analytics/package-info.java` was verified accurate against the implementation.

## Notes for the root summary

- The ingestion edge lives in catalog and is where rate limiting / header trust belongs: `catalog/internal/web/storefront/StorefrontTrackingController.java` (no throttle, free-form `language`, spoofable `CF-IPCountry`) and `StorefrontVisitTrackingAdvice.java` (same, plus double-count with the beacon for one page view) — catalog-module findings, listed here only as producers of the data analytics stores.
