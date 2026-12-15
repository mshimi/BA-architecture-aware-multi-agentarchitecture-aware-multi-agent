# excursionref — Queries & Web Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 14 files reviewed · docs-only review, no code changed_
_Scope: `excursionref/internal/queries` (9 files) and `excursionref/internal/web` (5 admin controllers)_

## Queries

### What's already good
- `ExcursionRefDetailCache` is a model cache boundary: a separate bean with a documented self-invocation rationale, one entry per cache, immutable cached lists, and a single `clear()` as the whole eviction story (`ExcursionRefDetailCache.java:12-24`).
- The eviction listener is well-reasoned — `@TransactionalEventListener(AFTER_COMMIT)` for read-your-writes without registry rows, `ObjectProvider<CacheManager>` tolerance for sliced tests — and is properly unit-tested for all ten event variants (`ExcursionRefCacheEvictionListenerTest`).
- JPQL constructor projections straight into the public `*View.Detail` records (`CategoryReadRepository.java:16-20` et al.) match the codebase's read-side convention; deriving list/active/by-id/search in memory from one cached list is the right call for small reference data and is honestly documented on the handler.
- `page()` clamps the effective size to ≤100 (`ExcursionRefQueriesHandler.java:302-313`) — the reader itself defuses the unbounded-size problem (CC-3) rather than trusting the controllers.

### Findings

#### Organization

##### Q1 [MED] The read side is a five-way copy of one algorithm
- **Where:** `excursionref/internal/queries/ExcursionRefQueriesHandler.java:38-277` (five ~45-line blocks), the five `*ReadRepository` interfaces, `ExcursionRefDetailCache.java:42-65`, mirrored by the 25-method `excursionref/ExcursionRefQueries.java`
- **Problem:** filter (active/type/query) → sort (`switch` on a per-type enum) → `page()` is repeated per aggregate with only accessors changing; the null-criteria fallback and summariser mapping are quintuplicated too. Together with the 5× application/infrastructure/web copies, the module is one CRUD design hand-instantiated five times — every new reference type costs ~6 files and ~70 lines in this layer alone, and a fix (like the D4 prefill coalescing) must be applied five times.
- **Fix:** introduce a small internal descriptor per reference type (accessors for id/active/type/searchable texts + a map of sort comparators) and one generic derive/search engine the handler delegates to; keep the public per-type views and `ExcursionRefQueries` signatures unchanged. Consider whether the 18-file root API can shrink alongside (a single generic search record parameterized by a per-type sort enum would replace the five near-identical `ExcursionRefSearch` records).
- **Effort:** L

#### Performance

##### Q2 [LOW] Cache repopulation race can pin a stale list for up to the 30m TTL ✅ Fixed 2026-08-04

> **What landed:** `ExcursionRefCacheConfig` gives the five list caches their own one-minute Caffeine spec (mirroring the currency module), bounding both the local repopulation race and the cross-node staleness to 60s; the synchronous event eviction stays the fast path on the writing node.
- **Where:** `excursionref/internal/queries/ExcursionRefDetailCache.java:42-65`; `excursionref/internal/queries/ExcursionRefCacheEvictionListener.java:33-51`
- **Problem:** a `@Cacheable` load that reads the DB just before a write commits can insert its pre-commit list *after* the `AFTER_COMMIT` `clear()`. That stale full list then serves every read — including the catalog's publish-validation `active()` re-checks through its gateway — until the `expireAfterWrite=30m` backstop (`application.properties:28`) or the next write of that type. `CacheConfig`'s Javadoc documents the cross-node staleness but not this local race.
- **Fix:** accept and document it (reference data, admin-frequency writes, 30m bound), or use a version-stamped key / evict-then-preload if the window ever matters. Not worth machinery today.
- **Effort:** S

#### Readability

##### Q3 [LOW] Paging contract drift: "size to 1..100" vs actual 0 ⇒ 20 ✅ Fixed 2026-08-04

> **What landed:** the `ExcursionRefSearch` Javadoc now states the actual rule (size ≤ 0 ⇒ 20, capped at 100).
- **Where:** `excursionref/ExcursionRefSearch.java:8` vs `excursionref/internal/queries/ExcursionRefQueriesHandler.java:306`
- **Problem:** the search Javadoc promises "size to 1..100 by the reader", but `page()` maps `size <= 0` to the default 20, not to 1 — the null-criteria fallbacks (`ExcursionRefQueriesHandler.java:61-62` etc.) rely on exactly this 0 ⇒ 20 behaviour.
- **Fix:** reword the Javadoc ("size ≤ 0 ⇒ 20, capped at 100").
- **Effort:** S

## Web

### What's already good
- Every controller pairs `@Valid` request records with the shared i18n constraints (`@RequiredLanguages`/`@NoBlankTranslations`) and — unusually for this codebase — maps `MethodArgumentNotValidException` to a structured 400 (`CategoryAdminController.java:114-119`), exceeding the CC-2 baseline.
- The `?view=summary|detail` switch (Summary items on lists, Detail on single fetch) is implemented consistently across all five controllers and is covered end-to-end by `ExcursionRefAdminControllerTest`.
- `InfoItemAdminController` correctly omits the `SlugAlreadyExists` handler (info items have no slug) — the per-controller error plumbing is at least an accurate copy.

### Findings

#### Logic & correctness

##### W4 [HIGH] PATCH group-replace silently erases omitted fields ✅ Fixed 2026-07-26
- **Where:** `excursionref/internal/web/BookingFieldAdminController.java:86-98`; `excursionref/internal/web/ReviewPointAdminController.java:80-89`
- **Problem:** three concrete data-loss shapes, each answered with a clean 204:
  - `PATCH {"type":"SELECT"}` without `selectOptions` wipes an existing SELECT field's options (`configure` → `optionsFor(SELECT, null)` ⇒ `List.of()`, `BookingField.java:148-153`) — e.g. a UI that resends the unchanged type destroys the option list;
  - `PATCH {"label":…}` without `placeholder`/`helpText`/`prefillSource` nulls both texts and resets prefill to `NONE` (`BookingField.updateContent`, `BookingField.java:103-110`);
  - `PATCH {"label":…}` without `iconKey` clears a review point's icon (`ReviewPoint.update` → `normalize(null)`, `ReviewPoint.java:70-74,105-107`).
  The endpoint Javadoc only hints at the group semantics ("content (label/placeholder/help when label present)"); the Next.js frontend is written by a separate party against this contract.
- **Fix:** make the groups explicit — either reject partial groups (400 when `label` is present without its siblings / `type=SELECT` without options on a field that has them), or distinguish absent-from-null in the request DTO (e.g. `JsonNullable`) so omitted fields are left untouched.
- **Effort:** M

##### W5 [MED] PATCH fans out into several independent transactions — partial apply on failure ✅ Fixed 2026-08-04

> **What landed:** `ExcursionRefPatches` (internal/application) — one `@Transactional` per-aggregate patch method the five PATCH endpoints and the Excel importer route their composition through, joining the group commands into a single transaction (`REQUIRED` propagation): all supplied groups land or none. Group semantics unchanged.
- **Where:** `excursionref/internal/web/InfoItemAdminController.java:80-92` (up to three use-case calls), `BookingFieldAdminController.java:85-98`, `CategoryAdminController.java:81-90`, `TagAdminController.java:73-82`, `ReviewPointAdminController.java:80-89`
- **Problem:** each non-null group triggers a separate `@Transactional` use case. If a later call throws (validation `IllegalArgumentException`, a 409 on a tag rename), the earlier groups are already committed while the client receives an error status — the admin UI's state and the server diverge. Each commit also fires its own event pair and cache clear.
- **Fix:** add a per-aggregate `applyPatch`-style command executed in one transaction, or document explicitly that PATCH groups are independent operations applied in order.
- **Effort:** M

#### Organization

##### W6 [MED] Admin principal via raw @AuthenticationPrincipal Jwt instead of @CurrentAdmin
- **Where:** `excursionref/internal/web/CategoryAdminController.java:75,126-129` — and the identical `createdBy(Jwt)` helper in all five controllers
- **Problem:** the codebase convention is the `@CurrentAdmin` argument resolver (used by the content, notification, support, promocode and catalog admin controllers); these five bypass it, bind the raw `Jwt`, and duplicate the email-or-subject fallback five times.
- **Fix:** switch the create endpoints to `@CurrentAdmin` and take the display identity from the resolved principal; delete the five private helpers.
- **Effort:** S

#### Readability

##### W7 [LOW] view/dir are stringly-typed with opposite typo fallbacks ✅ Fixed 2026-08-04

> **What landed:** the shared `ListParams` strict parser — unknown `view`/`dir` values are an `IllegalArgumentException` → 400 naming the allowed values, while the documented lowercase values keep working. (Plain parsing rather than enum `@RequestParam` binding: Spring MVC's String→enum conversion is case-sensitive and the public contract is lowercase.)
- **Where:** `excursionref/internal/web/CategoryAdminController.java:57-58` (list) vs `:68-71` (get) — same in the other four controllers
- **Problem:** on the list, any value other than `"detail"` silently means summary; on GET-by-id, any value other than `"summary"` silently means detail — a typo (`?view=detials`) yields opposite shapes depending on the endpoint. `dir` likewise swallows typos as `asc`.
- **Fix:** bind small enums (Spring rejects unknown values with 400) or at least a shared parse helper with one fallback rule.
- **Effort:** S

##### W8 [LOW] No length guard for the 4000-char JSON translation columns ✅ Fixed 2026-08-04

> **What landed:** `@TranslationLength` on every translated request field — names/labels 150, placeholders 200, info texts/help 250 — budgeted so all 12 languages plus JSON overhead fit `varchar(4000)`; an oversized submission is now a structured 400 instead of a flush-time 500.
- **Where:** `excursionref/internal/web/CategoryAdminController.java:131-134` (and every `Translated<String>` request field in the five controllers); `db/create.sql:19` (`name varchar(4000)`)
- **Problem:** the serialized `{lang: text}` map must fit `varchar(4000)`; an oversized submission fails at flush as a `DataIntegrityViolationException` → unmapped 500. The shared `@TranslationLength` constraint exists precisely for this and is unused here.
- **Fix:** add `@TranslationLength(max = …)` to the translated request fields, budgeting for JSON overhead (keys, quotes, escapes).
- **Effort:** S
