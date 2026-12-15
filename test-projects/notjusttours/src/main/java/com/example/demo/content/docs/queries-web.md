# content — Queries & Web Review

_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 9 files reviewed (4 queries, 5 web) · docs-only review, no code changed_
_Scope: `content/internal/queries/**`, `content/internal/web/**`_

## Queries

### What's already good

- The read side is deliberately thin and that is the right call: a single-document `jsonb` aggregate gains nothing from jOOQ/JPQL projections, so reading through the domain port (`PageContentQueries.java:31-36`) mirrors the codebase's accepted single-row-aggregate exception rather than violating it.
- Hidden sections are filtered server-side (`PageContentQueries.java:35`), so `visible == false` content can never leak to the storefront — verified end-to-end by `PageContentIntegrationTest`.
- No Caffeine layer, on purpose: the SSR caches responses forever and the webhook busts them — the module documents this contract on every class it touches instead of adding a redundant second cache.
- `allPages()` (`PageContentQueries.java:44-50`) gives the frontend one cacheable call for the whole registered-page universe instead of N requests.

### Findings

#### Performance

##### Q1 [LOW] `allPages` issues one query per registered page
- **Where:** `content/internal/queries/PageContentQueries.java:44-50`
- **Problem:** The loop calls `sections(pageKey)` → `pages.findByKey` once per registered key (six today, growing with each new page) — six round trips for what one `SELECT` covers.
- **Fix:** Add `List<PageContent> findAll()` to `PageContentRepository` (trivial in the adapter), load once into a map, then overlay defaults per key. Low urgency: the SSR caches the response.
- **Effort:** S

##### Q2 [LOW] Built-in defaults are rebuilt on every read and every allowlist check
- **Where:** `content/internal/domain/pages/PageDefaults.java:26-37` (called from `PageContentQueries.java:34,47` and `SavePageContentUseCase.java:30`)
- **Problem:** `forKey`/`registeredKeys` walk `PAGES` and `sections()` reconstructs the full default tree — hundreds of `Translated` `EnumMap`s — on each call for any unsaved page; `isRegistered` also re-runs the stream filter per save.
- **Fix:** The pages and their section records are immutable — memoize per-key `List<Section>` (and a key set) in `PageDefaults` at class-init.
- **Effort:** S

#### Minor items (uncurated)

- The storefront FAQ endpoint reuses the admin `FaqView` including `active` — always `true` for the storefront (`FaqView.java:8-9`, asserted in `FaqAdminIntegrationTest`); a storefront view without the flag would be marginally tighter.
- `PageContent.updatedBy` is captured (`PageContent.java:49-50`) but never surfaced — `PageContentView.java:8` exposes only `updatedAt`, so the admin UI can't show who last edited; either surface it or note it as DB-audit-only.

## Web

### What's already good

- Every controller documents its trust zone precisely — the frontend endpoints spell out the shared-key mechanism and cite `FrontendApiRules`, and the tests assert the 401 (no key) and 403 (non-admin) paths (`PageContentIntegrationTest.theFrontendReadIsNotPublic`, `writingIsAdminOnly`).
- The image endpoint pair (`PageContentImageController`) is a small, uniform surface for arbitrarily nested slots — no per-section endpoint sprawl, and the 404-vs-400 split (unknown page vs unknown slot) is deliberate and tested.
- Controllers are package-private, use `@CurrentAdmin` (never `Principal`), and constructor injection throughout — fully on-convention there.

### Findings

#### Logic & correctness

##### W1 [MED] FAQ create request unvalidated — nulls become a 500
- **Where:** `content/internal/web/FaqAdminController.java:53-56` and `:82-83`; `content/internal/domain/faq/Faq.java:52-55`
- **Problem:** `CreateFaqRequest` has no `@Valid` and no constraints; a body missing `category`, `question` or `answer` reaches `Faq.create` where `Objects.requireNonNull` throws NPE → unhandled → empty 500. Nothing checks translation completeness or length, although the shared i18n constraints (`RequiredLanguages`, `NoBlankTranslations`, `TranslationLength`) exist and are used by catalog/geography admin inputs for exactly this shape.
- **Fix:** `@Valid @RequestBody` + `@NotNull` on all three components and the i18n constraints on the two `Translated` fields (English at minimum required; storefront falls back to English).
- **Effort:** S

##### W2 [MED] Optimistic-lock conflicts surface as empty 500s
- **Where:** `content/internal/web/PageContentAdminController.java:47-52` (write path); `content/internal/domain/PageContent.java:42-44` (the `@Version` that fires)
- **Problem:** The aggregate carries `@Version` precisely for concurrent admin edits, but no handler or advice maps `ObjectOptimisticLockingFailureException` (nor the first-save PK race, application.md A8) — the losing admin gets a bodiless 500 with no hint to reload and retry, and their edit is silently gone from their point of view.
- **Fix:** Add a module `@RestControllerAdvice` mapping `ObjectOptimisticLockingFailureException` → 409 with a short body ("page was modified concurrently — reload and re-apply"); fold the existing per-controller 404/400 handlers into it while there (see CC-2 in `README.md`).
- **Effort:** S

#### Organization

##### W3 [MED] Admin PUT binds the raw domain Section list
- **Where:** `content/internal/web/PageContentAdminController.java:49-52`
- **Problem:** `@RequestBody List<Section>` deserializes straight into domain records — no `web/inputs` request types, no `@Valid`, no payload-size cap on a body that lands verbatim in an unbounded `jsonb` column. This is the module's real enforcement-gap surface: everything application.md A5 accepts arrives through here, and a malformed `type` discriminator produces a bodiless 400 (CC-2). It also deviates from the convention every other admin write in the codebase follows (validated input records).
- **Fix:** Pragmatic path: keep the domain binding (it is what makes the polymorphic CMS cheap) but *say so* in a comment, add programmatic validation in the use case (A5), a `@Size`-style cap (reject > N sections / > M bytes), and a `HttpMessageNotReadableException` handler with a useful body. Purist path: mirror the `Section` hierarchy as input records — high cost, low gain; not recommended.
- **Effort:** M

#### Readability

##### W4 [LOW] Admin GET for an unknown page returns 204
- **Where:** `content/internal/web/PageContentAdminController.java:42-44`
- **Problem:** `queries.page()` is empty only when the key is *unregistered*, yet the admin endpoint answers 204 No Content — indistinguishable from a legitimate empty page and inconsistent with the same controller's own PUT, which answers 404 for the same condition. (The frontend controller's 204 is a documented, separate contract and can stay.)
- **Fix:** Return 404 from the admin GET when the key is unregistered.
- **Effort:** S

##### W5 [LOW] Blanket `IllegalArgumentException` handler discards precise slot errors
- **Where:** `content/internal/web/PageContentImageController.java:59-62`
- **Problem:** The catch-all maps *any* IAE from anywhere below (including future bugs, or the `UUID.fromString` in `PageSectionImages.imageId:129` on corrupt stored data) to a bodiless 400 — while `PageSectionImages` goes to the trouble of producing admin-actionable messages ("expected a list index but got 'x' in 'cards/x/background'") that are then thrown away.
- **Fix:** Return `ex.getMessage()` in a small error body, and prefer a dedicated exception type (e.g. `InvalidImageSlotException` from `PageSectionImages`) so the handler's scope is exact.
- **Effort:** S

#### Minor items (uncurated)

- The web package has no `{admin,storefront}` audience sub-packages although the module serves two audiences — five controllers is small enough that this is cosmetic, but it diverges from the documented layout (noted under CC-8 in `README.md`).
- Frontend responses set no `Cache-Control`/`ETag` headers — intentional (SSR caches forever, webhook revalidates); worth one comment on the controllers so nobody "fixes" it.
- `FaqAdminController`'s activate/deactivate as two POST endpoints (`:64-74`) instead of one `PUT {active}` — fine, just noting the asymmetry with `SetFaqActiveUseCase.setActive(id, boolean)` which already models it as one operation.
