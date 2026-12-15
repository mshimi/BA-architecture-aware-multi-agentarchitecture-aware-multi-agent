# favorites — Improvement Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 17 files reviewed (15 module + 2 tests) · docs-only review, no code changed_
_Scope: `favorites/**` (root API, internal/{application, domain, infrastructure, queries, web}) + `src/test/java/com/example/demo/favorites/**`_

## Purpose

Excursion "likes": one small, high-churn aggregate (`FavoriteExcursion` — visitor id ↔ excursion slug) open to *any* storefront visitor, guest or signed-in. Liking inserts a row, unliking deletes it; a per-visitor cached slug list feeds the storefront heart (consumed by catalog via `FavoritesGateway` → `FavoriteQueries`). On sign-in it reacts to `security`'s `GuestAuthenticated` to re-own a guest's likes onto the account (the cart-merge counterpart). Regarded as the textbook minimal module — and the structure, cache design, event handling and test shape largely earn that — but the one hard invariant its own docs state (`(user_id, excursion_id)` unique) is enforced nowhere (F1), and the web edge quietly abandons the codebase's principal-resolution convention (F4).

## Current-state map

```
favorites/
├─ FavoriteQueries.java             read API: likedExcursionSlugs(userId), cached
├─ FavoriteEvent.java               sealed; StateChanged(userId, slug, liked) on like/unlike/merge
└─ internal/
   ├─ application/FavoriteExcursionUseCase.java     like/unlike, idempotent by check-then-act
   │              MergeGuestFavoritesUseCase.java   guest → account re-owning, skip-on-clash
   │              FavoriteMergeListener.java        @ApplicationModuleListener on GuestAuthenticated
   ├─ domain/FavoriteExcursion.java                 aggregate; markUnliked/reassignTo event choreography
   │         LikerKind.java, FavoriteExcursionRepository (plain port)
   ├─ infrastructure/FavoriteExcursionJpaRepository (+ slug-only JPQL projection), adapter
   ├─ queries/FavoriteExcursionCache.java           separate @Cacheable bean (self-invocation-safe)
   │          FavoriteExcursionCacheEvictionListener (AFTER_COMMIT, per-user evict)
   │          FavoriteQueriesHandler.java
   └─ web/FavoriteExcursionController.java          PUT/DELETE /api/favorites/{slug}, raw Jwt principal
```

Tests: `MergeGuestFavoritesUseCaseTest` (Mockito unit) + `FavoriteMergeIntegrationTest` (`@SpringBootTest`, real DB).

## Top priorities

1. **F1 (HIGH)** — enforce the documented `(user_id, excursion_id)` uniqueness in the database; today a concurrent double-like creates duplicate rows that make every later like/unlike of that pair throw.
2. **F2 (MED)** — the guest merge hard-codes `LikerKind.CUSTOMER` although `GuestAuthenticated` fires for any role's sign-in.
3. **F3 (MED)** — ✅ resolved 2026-09-05: the catalog's slug-change use case now calls the public `FavoriteRemap` port in the same transaction (bulk re-key + collision cleanup + full cache clear); see below.
4. **F4 (MED)** — the controller bypasses the `@CurrentUser` convention and hand-parses the raw `Jwt`, on a rationale its own dependency graph contradicts.

## What's already good

- The cache design is genuinely textbook: a separate `@Cacheable` bean with the self-invocation trap documented (`internal/queries/FavoriteExcursionCache.java:15-17`), immutable cached values via `List.copyOf`, and per-user `AFTER_COMMIT` eviction that deliberately avoids `@ApplicationModuleListener` so cache housekeeping adds no `event_publication` rows (`FavoriteExcursionCacheEvictionListener.java:14-18`) — with the node-local limitation honestly documented and actually bounded by the global Caffeine spec (`application.properties:28`, maximumSize=512/30m).
- Event choreography around deletion is done right: `markUnliked()` registers the event before `delete()` because Spring Data publishes aggregate events on delete (`internal/domain/FavoriteExcursion.java:65-71`), and `reassignTo` fires both the loser's and the gainer's `StateChanged` so both cache entries refresh (`:78-84`).
- The merge is idempotent by construction (guest ends with no likes → redelivery no-ops) and is tested at *both* levels — Mockito unit (`MergeGuestFavoritesUseCaseTest`) and full-context DB integration (`FavoriteMergeIntegrationTest`) — a better test story than most larger modules here.
- The slug-only JPQL projection (`internal/infrastructure/FavoriteExcursionJpaRepository.java:23-24`) keeps the hot heart-list read from hydrating entities.

## Findings

### Logic & correctness

#### F1 [HIGH] The documented `(user_id, excursion_id)` uniqueness is enforced nowhere — a race creates duplicates, after which every like/unlike of that pair throws ✅ Fixed 2026-07-26

> **What landed:** the `` mapping now declares `uniqueConstraints = @UniqueConstraint({"user_id", "excursion_id"})` instead of a plain index, backed by migration `V8`, which **deduplicates first** (keeping the earliest like, then the lowest id, so the choice is deterministic) and drops the now-redundant non-unique index. The check-then-act guard in `like()` stays as the fast path; the constraint is what actually holds.
>
> The loser of a race gets a constraint violation, which the controller maps to the same `204` the already-liked path returns — the row exists and the winner published the like event, so there is nothing for the caller to act on. It is deliberately not caught inside the use case: the violation surfaces when that transaction flushes, and Postgres has aborted it by then, so swallowing it there would only produce a rollback failure a moment later.
>
> Tests: the duplicate insert is refused by name (`uq_customer_favorites_user_excursion` — asserted on the constraint rather than the exception type, since a direct flush yields Hibernate's exception while a commit-time violation yields Spring's translated one), and liking twice through the use case stays a silent no-op.
- **Where:** `favorites/internal/domain/FavoriteExcursion.java:26` and `favorites/package-info.java:6` (both state "the `(user_id, excursion_id)` pair is unique"); `FavoriteExcursion.java:31-32` (`@Table` declares only a NON-unique `@Index`); `src/main/resources/db/create.sql:14` (`customer_favorites` — primary key on `id` only, no unique constraint); `favorites/internal/application/FavoriteExcursionUseCase.java:28-31` (check-then-act existence guard is the sole protection); `src/test/java/com/example/demo/favorites/FavoriteMergeIntegrationTest.java:17` (Javadoc says "no unique-constraint violation" — the constraint it credits does not exist).
- **Problem:** Two concurrent likes of the same slug (a double-click, or a like racing the guest merge) both pass the `findByUserAndExcursion` check and insert two rows. From then on `findByUserIdAndExcursionSlug` — declared `Optional` (`internal/infrastructure/FavoriteExcursionJpaRepository.java:18`) — throws `IncorrectResultSizeDataAccessException`, so *both* like and unlike of that pair 500 permanently until manual cleanup, and the merge's clash check dies on the same query. The module's own documentation and its integration test both assume a constraint the schema never got.
- **Fix:** make the index unique (`@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "excursion_id"}))`), hand-add it to `db/create.sql` and as an idempotent `CREATE UNIQUE INDEX IF NOT EXISTS` in dev `schema.sql` after deduplicating existing rows (CC-4); in `like()`, treat `DataIntegrityViolationException` as the already-liked no-op so the endpoint stays idempotent under race.
- **Effort:** M

#### F2 [MED] The guest merge stamps every re-owned like `LikerKind.CUSTOMER`, but `GuestAuthenticated` fires for any role's sign-in
- **Where:** `favorites/internal/application/MergeGuestFavoritesUseCase.java:43` (`like.reassignTo(command.userId(), LikerKind.CUSTOMER)`); `security/GuestAuthenticated.java:7-8` ("when a visitor who carried a guest token signs in or registers" — no role restriction, and the event carries no role).
- **Problem:** A supplier or admin who browsed as a guest and then signs in gets their merged likes recorded with `kind = CUSTOMER` — wrong attribution in a column whose whole purpose is recording who liked (`LikerKind.java:4-6`). Recoverable data, but every merge for a non-customer principal writes it wrong, and the `user_role` CHECK constraint happily accepts it.
- **Fix:** the event has no role, so either resolve the account's actual role at merge time (an `iam`/`security` gateway lookup), or — cleaner — have `security` enrich `GuestAuthenticated` with the authenticated role (see Notes) and map it to `LikerKind`.
- **Effort:** M

#### F3 [MED] Likes are keyed on the mutable catalog slug — a title/slug edit silently orphans every heart on that excursion
- **Where:** `favorites/internal/domain/FavoriteExcursion.java:47-48` (`excursion_id` column stores the storefront slug); slug mutability: `catalog/internal/domain/excursion/Excursion.java:431` (`changeSlug`), invoked from `catalog/internal/application/usecases/excursion/content/EditExcursionTitleUseCase.java:49`; no favorites listener for any catalog event exists.
- **Problem:** The module deliberately stores the slug to avoid a lookup (`internal/web/FavoriteExcursionController.java:22-23` — fine), but there is no FK, no remap listener and no cleanup: after a slug change, every existing like points at a slug the storefront no longer serves. Hearts silently un-fill for all likers, and the stale rows also permanently occupy the (to-be-unique) `(user_id, old_slug)` key.
- **Fix:** catalog currently publishes no slug-change signal (noted for the root summary); once one exists, add an idempotent listener that rewrites `excursion_id` from old to new slug (a single bulk `UPDATE` + full cache clear). Alternative: key favorites on the excursion id and resolve slugs at read time — larger change, touches the catalog read path.
- **Effort:** M
- **✅ Resolved (2026-09-05):** implemented as a synchronous public port rather than an event (a two-slug payload can exceed the 255-char `event_publication` cap, and the same-transaction call moves the hearts atomically with the slug): `favorites/FavoriteRemap` → `FavoriteSlugRemapHandler` (collision delete + bulk re-key + `favorites.likedExcursions` full eviction), called from `EditExcursionTitleUseCase` when the slug actually changes. Covered by `FavoriteSlugRemapIntegrationTest`.

### Organization

#### F4 [MED] The controller abandons the `@CurrentUser` convention and hand-parses the raw `Jwt` — on a decoupling rationale its own module already violates
- **Where:** `favorites/internal/web/FavoriteExcursionController.java:44,51` (`@AuthenticationPrincipal Jwt visitor`), `:56-75` (`principalId`/`kind` hand-parse subject + `authorities` claim with hand-rolled role precedence); the justifying Javadoc `:26-29` claims this avoids a dependency on the `security` module — but `favorites` already imports it (`internal/application/FavoriteMergeListener.java:3`, `com.example.demo.security.GuestAuthenticated`).
- **Problem:** Conventions say principals come via `@CurrentUser`-family resolvers, never raw framework types; this is the only controller in scope that deviates. The stated benefit (no extra module edge) is factually void, and the cost is real: duplicated role-precedence logic that will drift from `security`'s mapping, and a raw claim-shape dependency (`"authorities"`, subject format) the security review flags as fragile.
- **Fix:** inject the resolved principal via the standard resolver (the guest-capable variant `security` provides for cart-style endpoints) and derive `LikerKind` from the resolved role in one small mapper; delete `principalId`/`kind`.
- **Effort:** S

### Performance

#### F5 [LOW] Guest merge is N+1 and permanently strands skipped guest rows
- **Where:** `favorites/internal/application/MergeGuestFavoritesUseCase.java:36-45` (one `findByUserAndExcursion` per guest like), `:41` (clashing rows "left behind with the abandoned guest id" — by design, but forever).
- **Problem:** Per-like clash probes are an avoidable query storm (one `findSlugsByUser(userId)` into a `Set` would do), and the leftovers accumulate: with non-expiring guest tokens (CC-5) nothing ever deletes a dead guest's rows, so `customer_favorites` grows monotonically with abandoned-guest and skipped-merge rows.
- **Fix:** load the account's slugs once before the loop; add the leftover guest rows to whatever sweeper story the platform adopts (delete rows `WHERE user_id = :guestId` at the end of a successful merge would already do it — the guest id is dead after the event).
- **Effort:** S

### Security

#### F6 [LOW] Web edge has no error contract or input bounds: non-UUID subject → raw 500, >255-char slug → constraint-violation 500, likes per visitor uncapped
- **Where:** `favorites/internal/web/FavoriteExcursionController.java:56-58` (`UUID.fromString(visitor.getSubject())` — unhandled `IllegalArgumentException`); no `@RestControllerAdvice` anywhere in the module (CC-2); slug is an unvalidated `@PathVariable` against `excursion_id varchar(255)` (`create.sql:14`); no per-visitor cap on rows.
- **Problem:** Any principal whose subject is not a UUID (the security docs note frontend-key principals have exactly this shape) gets a Boot default 500 instead of a 4xx; an oversized slug becomes a `DataIntegrityViolationException` 500; and since guest tokens are free to mint, one scripted guest can insert unbounded rows (each also fattening its cached slug list).
- **Fix:** small module advice mapping `IllegalArgumentException`→400 and `DataIntegrityViolationException`→422/409; validate slug length (≤255) and charset at the edge; consider a sanity cap (e.g. reject likes beyond a few hundred per visitor with 429/409).
- **Effort:** S

## Minor items (uncurated)

- `FavoriteExcursion.excursionId()` returns the *slug* (`internal/domain/FavoriteExcursion.java:98-100`) — rename to `excursionSlug()` to match the field and the repository port's `findSlugsByUser`.
- Legacy naming (`customer_favorites` table, `user_role` column for a `LikerKind`, `excursion_id` column for a slug) is at least documented at each site — fine, but worth folding into any future migration.
- `FavoriteQueries.likedExcursionSlugs` returns the full list per visitor with no bound — acceptable while the storefront needs all hearts, but it compounds with the missing like-cap in F6.

## Cross-cutting items affecting this module

- **CC-1:** `/api/favorites/**` is authorized only by the guest-satisfiable `anyRequest().authenticated()` catch-all — deliberate and documented (`internal/web/FavoriteExcursionController.java:18-21`), and ownership is inherent (rows are keyed by the verified token subject), so no ownership check is missing; an explicit path rule would still make the exposure declarative (security review F7).
- **CC-2:** no module advice; every failure surfaces as Boot's default error body (see F6) — 204-or-500 is the module's entire de-facto contract.
- **CC-4:** the module already needs a dev-only `schema.sql` patch to widen the `user_role` CHECK for GUEST (`src/main/resources/schema.sql:30-32`), the `@Table` index is absent from hand-maintained `create.sql:14`, and the F1 unique index will require the same dual hand-edit — three separate schema truths for one 5-column table.
- **CC-5:** non-expiring guest tokens make guest ids immortal, so the merge's left-behind rows (F5) and never-merged guest likes have no natural expiry.
- **CC-7:** 2 test classes — one proper unit test plus one `@SpringBootTest` (the register's heavyweight shape, though here it genuinely exercises DB semantics); no web-layer test, and the integration test's Javadoc asserts the nonexistent unique constraint (F1).
- **CC-8:** `package-info.java` is otherwise accurate (guest merge, dependency direction, API list all verified) — its one false statement is the uniqueness claim, treated as F1 evidence rather than doc drift.

_CC-3, CC-6, CC-9 do not manifest: no paginated/admin list endpoints, no secrets, nothing dead — everything wired is reachable._

## Notes for the root summary

- Catalog publishes no slug-change event although `Excursion.changeSlug` is a live feature — favorites (F3) is the first consumer that needs one; storefront SEO/redirect handling likely wants it too.
- `security.GuestAuthenticated` carries no authenticated-role information, forcing consumers to guess (favorites F2 hard-codes CUSTOMER; worth checking whether cart's merge assumes the same) — enriching the event is a one-line contract change in `security`.
- Verdict on the "textbook module" reputation: earned for structure, caching, event choreography and test shape; the misses are enforcement (F1) and the web-edge convention break (F4), not design.
