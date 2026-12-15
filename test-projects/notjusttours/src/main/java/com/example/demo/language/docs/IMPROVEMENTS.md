# language — Module Improvement Review

_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 35 files reviewed (25 main + 10 test) · docs-only review, no code changed_
_Scope: `language/**` (root API, internal/{application, domain, infrastructure, queries, web}) plus verification reads of the repo-wide consumers in `shared/domain/i18n` and the annotated web inputs._

## Purpose

The supported-languages registry. Identity is the closed `Language` enum (12 ISO-coded constants); the `AppLanguage` aggregate persists only per-deployment state (service/web activation, `required`, sort order). Written by four admin use cases behind `/api/admin/languages`; read by the cached `LanguageQueries` (hot path) and the uncached `LanguageAdminQueries` (admin screen). Repo-wide it underpins the `Translated` i18n model: `shared/domain/i18n` (`SupportedLanguages`, `RequiredLanguages` via `LanguageSets`) resolves the live language sets from `LanguageQueries` at validation time, and 40+ files across catalog, geography, excursionref, customer, content and cart use the `Language` enum directly. `LanguageEvent`s drive the in-memory cache eviction and a frontend SSR revalidation webhook.

## Current-state map

```
language/
├─ Language (enum, identity + descriptive attrs)   LanguageCommands / LanguageEvent (sealed)
├─ LanguageView (sealed, attrs derived from enum)  LanguageQueries / LanguageAdminQueries / 4 UseCase interfaces
└─ internal/
   ├─ application/   4 package-private @UseCase handlers (root-interface + Handler style, @Transactional)
   ├─ domain/        AppLanguage (@Id = Language enum) + plain AppLanguageRepository port
   ├─ infrastructure/ JPA adapter + LanguageCacheRevalidationListener (frontend webhook)
   ├─ queries/       LanguageQueriesHandler (hand-rolled volatile cache, pads all enum values),
   │                 LanguageAdminQueriesHandler (uncached), JPQL constructor projection
   └─ web/           LanguageAdminController (/api/admin/languages), LanguageFrontendController (/api/frontend/languages)
```
No module-level `package-info.java`. Tests: 10 classes (aggregate unit, handler unit, `@ApplicationModuleTest` integration, two `@SpringBootTest` controller tests).

## Top priorities

1. **F1 [HIGH]** Re-registering an existing language silently resets it (web off, flags/timestamps wiped) — guard the register path.
2. **F2 [MED]** Invariant violations (`IllegalStateException`) return 500 although the endpoint Javadoc promises 400 — add the handler.
3. **F3 [MED]** Registration enables `enabledForService` while Javadoc/event docs say "inactive until explicitly activated" — pick one and align code, docs and events.
4. **F5 [MED]** Web-activating a language instantly hardens `@RequiredLanguages` validation on every admin content edit repo-wide, with no content-readiness check or gap report.
5. **F4/F6 [MED]** Query-cache invalidation race can pin a stale snapshot indefinitely; the revalidation `RestClient` has no timeouts.

## What's already good

- Textbook hexagonal split: plain `AppLanguageRepository` port in domain, package-private JPA adapter, and a genuinely framework-free aggregate with invariants (`web ⇒ service`, `web ⇒ required`, cascading deactivation) enforced in one place (`AppLanguage`).
- The derived-view design in `LanguageView` — persisting only `code` + state and deriving name/locale/flag/direction from the enum — removes a whole class of drift, and the JPQL constructor projection (`LanguageReadRepository.findAllDetails`, with `coalesce(l.required, false)`) is null-safe against the documented ddl-auto backfill trap.
- The cached-vs-uncached read split is deliberate and honestly documented: `LanguageAdminQueries` explains exactly why the admin side bypasses the padded cache (`LanguageAdminQueries.java:9-14`).
- `LanguageAdminController`'s Javadoc documents why it reads the framework `Jwt` instead of `@CurrentAdmin` (security→language module cycle) — a conscious, explained deviation rather than an accident.
- Test coverage is comparatively strong for a small module (10 classes incl. Modulith `@ApplicationModuleTest` with `AssertablePublishedEvents`), directly exercising the cache-eviction and cascade behaviours.

## Findings

### Logic & correctness

#### F1 [HIGH] `POST /api/admin/languages` on an already-registered code silently overwrites and resets the row ✅ Fixed 2026-07-26

> **What landed:** `RegisterLanguageHandler` checks `findByCode` first and throws `LanguageAlreadyRegistered`, mapped to **409 `LANGUAGE_ALREADY_REGISTERED`** by the admin controller. A conflict rather than the finding's suggested 400: the code itself is perfectly valid, it simply already has a row. The exception lives in `internal.domain` rather than nested in the handler — the handler is package-private, so a nested type would be unreachable from the web package.
>
> Test: registering a language, enabling it for web, then re-registering it with a different sort order is refused **and leaves `enabledForWeb` and `sortOrder` untouched** — the actual damage the finding describes, not just the rejection.
>
> Recorded in `docs/improvements/API-CHANGES-FOR-FRONTEND.md`; impact on the admin UI is low, since its "add language" screen is driven by `/registerable`, which already excludes registered codes.
- **Where:** `language/internal/application/RegisterLanguageHandler.java:25-28`; endpoint `language/internal/web/LanguageAdminController.java:72-78`
- **Problem:** The handler builds a fresh `AppLanguage` and saves it with no existence check. The `@Id` is the enum (always non-null), so Spring Data treats the entity as not-new and `save` merges — an existing row is UPDATED to the constructor defaults (`AppLanguage.java:83-92`): `enabledForWeb=false`, `required=false`, `createdAt`/`sortOrder` reset. Re-posting `en` for a live web language silently drops it from the storefront switcher, and only a `Registered` event is emitted (no `DisabledForWeb`), so consumers cannot even tell.
- **Fix:** In `RegisterLanguageHandler.execute`, `repository.findByCode(...).ifPresent(l -> throw new IllegalStateException("already registered"))` (or a dedicated exception) and map it to 409 in the controller. The admin UI's `/registerable` list makes duplicates unlikely, but the API must not rely on it.
- **Effort:** S

#### F2 [MED] Aggregate invariant violations surface as 500, contradicting the endpoint's documented 400 ✅ Fixed 2026-08-03

> **What landed:** `@ExceptionHandler(IllegalStateException.class)` on the admin controller → **409 `LANGUAGE_RULE_VIOLATION`** (state conflict, matching the register-duplicate 409), Javadoc updated to say 409. MockMvc test drives register → immediate web activation and asserts the 409 + code.
- **Where:** `language/internal/web/LanguageAdminController.java:106-110` (Javadoc: "a violation maps to 400") vs `:121-124` (only `IllegalArgumentException` is handled); throws at `language/internal/domain/AppLanguage.java:118-121` (web while service off), `:172-175` (required while service off), `:191-194` (unmark while web on)
- **Problem:** All three business-rule rejections are `IllegalStateException`, which no handler in this module (nor any module advice) maps — the admin gets a generic 500 for a perfectly ordinary rule violation, and the `setRequired` Javadoc is factually wrong. (CC-2 flavour, but this is a concrete Javadoc/behaviour drift on this controller.)
- **Fix:** Add `@ExceptionHandler(IllegalStateException.class)` returning 409 (or 400 to match the Javadoc) with the existing `ErrorResponse` shape; fix the Javadoc to whichever status is chosen.
- **Effort:** S

#### F3 [MED] Registration silently turns `enabledForService` ON while every doc says languages start inactive ✅ Fixed 2026-08-03

> **What landed:** the docs' truth won — the constructor now seeds `enabledForService = false`, matching the factory Javadoc, the `Registered` event contract and the Go migrations. Tests updated (unit + module integration, which now also asserts the inactive seed); the admin flow is register → enable service → enable web, and skipping a step 409s (F2). Recorded in `API-CHANGES-FOR-FRONTEND.md`.
- **Where:** `language/internal/domain/AppLanguage.java:89` (`this.enabledForService = true;`) vs the factory Javadoc `:72-75` ("inactive everywhere until an admin activates it — mirrors the Go migrations that seed new languages as inactive") and `language/LanguageEvent.java:21` ("Registered … inactive until explicitly activated")
- **Problem:** A freshly registered language is immediately live for service-side flows — `LanguageScope.SERVICE` validators (`shared/domain/i18n/LanguageSets`) and any consumer filtering `enabledForService=true` see it at once — without an `EnabledForService` event ever being published for that implicit activation. `AppLanguageTest.java:20-21` codifies the current behaviour ("register() enables service"), so code and tests contradict the Javadoc and the event contract.
- **Fix:** Decide the truth. If the Go-reference "seed inactive" semantics are intended: set `enabledForService = false` in the private constructor and keep the docs. If service-on-registration is intended: fix both Javadocs and additionally `registerEvent(new LanguageEvent.EnabledForService(code))` in `register(...)` so consumers see the activation.
- **Effort:** S

#### F5 [MED] Web activation instantly hardens `@RequiredLanguages` validation repo-wide with no content-readiness check ✅ Step 1 done 2026-08-03

> **What landed:** the operational order is documented on `ManageWebActivationUseCase` / `ManageRequiredUseCase` ("backfill first, then activate"), and the admin UI now confirms before the web/required toggles, spelling out the blast radius. The cross-module translation-gap report (step 2) remains open — it needs per-module queries and belongs to a platform decision.
- **Where:** `language/internal/domain/AppLanguage.java:112-126` (`activateForWeb` forces `required` on at `:125`); consumed by `shared/domain/i18n/RequiredLanguages.java:89-91` (dynamic required set) via `LanguageScope.WEB`/`REQUIRED`; used on every translated admin input, e.g. `geography/internal/web/CountryAdminController.java:148`, `excursionref/internal/web/CategoryAdminController.java:132`, `transferref/internal/web/TransferExtraAdminController.java:108`
- **Problem:** The moment an admin flips a language to web (or marks it required), every subsequent save of any entity with a `@RequiredLanguages(scope=WEB/REQUIRED)` field starts failing 400 (`VALIDATION_FAILED`) until that translation is supplied — including edits that don't touch the translated field, because the inputs are wholesale replacements. Existing rows stay readable (the constraints are input-side only, and stored `Translated` JSON is keyed by enum constants, unaffected by activation), but content that was fine yesterday becomes uneditable today. Nothing in this module warns about, reports, or sequences this: there is no "which entities lack translations for X" query and no readiness gate on `activateForWeb`/`markRequired`.
- **Fix:** Module-side, two cheap steps: (1) document the operational order on `ManageWebActivationUseCase`/`ManageRequiredUseCase` ("backfill translations before activating; activation immediately hardens validation platform-wide"); (2) longer term, expose a translation-gap report (per-module counts of entities missing the language) the admin UI can show before the toggle. The alternative — only warn-not-fail for freshly activated languages — belongs in `shared/i18n`, not here.
- **Effort:** M

#### F6 [LOW] Padded `getAllLanguages` makes the default `@SupportedLanguages` scope (`ANY`) validate nothing ✅ Doc note landed 2026-08-03

> **What landed:** the module-side action — an explicit contract note on `LanguageQueries.getAllLanguages` ("an unfiltered query includes never-registered languages"). The `ANY` → `SERVICE` default change stays a `shared/i18n` decision.
- **Where:** `language/internal/queries/LanguageQueriesHandler.java:65-76` (every enum value is padded into the cache, disabled rows included); `shared/domain/i18n/SupportedLanguages.java:42` (default `scope = ANY`); used with the default on `catalog/internal/web/inputs/TitleInput.java:18` and the three other catalog inputs
- **Problem:** With `ANY` (no filter) the "supported" set is always all 12 enum constants — and Jackson already rejects unknown `Translated` map keys during binding — so the annotation's promise ("stops … a language the platform does not (or no longer) supports", `SupportedLanguages.java:26-28`) is only true for the `WEB`/`SERVICE` scopes nobody uses. The padding itself is deliberate and documented; the vacuous combination is the trap.
- **Fix:** In this module: nothing to change, but note the contract explicitly on `LanguageQueries.getAllLanguages` ("an unfiltered query includes never-registered languages"). The annotation-default change (`ANY` → `SERVICE`) is a `shared/i18n` decision — see Notes for the root summary.
- **Effort:** S

### Readability

#### F8 [LOW] `lastActivityAt` is dead — never written by anything — and its Javadoc invents a writer ✅ Fixed 2026-08-03

> **What landed:** field deleted; migration `V4__drop_languages_last_activity_at.sql` + the `create.sql` hand-edit drop the column.
- **Where:** `language/internal/domain/AppLanguage.java:55-56`
- **Problem:** "Updated on every translation save; null until first activity" — no code path in the repository assigns `lastActivityAt` (a repo-wide grep finds only this declaration). The column exists in `db/create.sql:35` and will stay eternally NULL.
- **Fix:** Delete the field (and hand-edit `create.sql` per the schema convention), or wire it up if translation activity tracking is still planned — in which case a `TODO` is more honest than the current Javadoc.
- **Effort:** S

#### F9 [LOW] Unused production overloads and stray formatting in the aggregate/view ✅ Fixed 2026-08-03

> **What landed:** the 2-arg `register` overload and the actor-less `Registered` constructor are gone (tests carry an explicit audit actor); blank-line noise removed; `isRightToLeft` documented.
- **Where:** `language/internal/domain/AppLanguage.java:65-70` (2-arg `register` — used only by tests) and `language/LanguageEvent.java:27-29` (1-arg `Registered` ctor — only reachable via that overload); formatting: `AppLanguage.java:27` (blank line splitting the annotations from the class), `:58-62` (stray blank lines around `updatedAt`), `language/LanguageView.java:46-53` (`isRightToLeft` missing Javadoc, stray space before `;`, four consecutive blank lines)
- **Problem:** The convenience overload silently drops the `createdBy` audit field, so keeping it invites production use that loses audit data; the formatting nits are beneath the module's otherwise high polish.
- **Fix:** Fold the 2-arg overload into the tests (or delegate with an explicit `null` and a comment), remove the blank-line noise, add the missing Javadoc.
- **Effort:** S

### Performance

#### F4 [MED] Check-then-act race can pin a stale language snapshot in the query cache indefinitely ✅ Fixed 2026-08-03

> **What landed:** the suggested generation counter — the listener bumps an `AtomicLong`; a loaded snapshot is published only when the generation observed before the DB read is still current. A stale load may still be *returned* (it was consistent when read) but can no longer be *pinned*.
- **Where:** `language/internal/queries/LanguageQueriesHandler.java:51-58` (`snapshot()` loads then assigns `cache`) vs `:84-87` (after-commit listener nulls `cache`)
- **Problem:** Thread A sees `cache == null` and starts `loadAll()` reading pre-change data; the admin transaction commits; the async listener sets `cache = null`; thread A then stores its stale list. Because the cache has no TTL, the stale set survives until the *next* language event — and this cache feeds not just `/api/frontend/languages` but the `SupportedLanguages`/`RequiredLanguages` validators, so saves can be validated against an outdated language set for an unbounded time.
- **Fix:** Guard with a generation counter (increment in the listener; only publish the loaded snapshot if the generation observed before the DB read is still current), or replace the hand-rolled field with a Caffeine cache using `expireAfterWrite(~1m)` plus the existing event eviction as a fast path.
- **Effort:** S

#### F7 [MED] Frontend revalidation uses a default `RestClient` with no timeouts, and fires once per event ✅ Fixed 2026-08-03

> **What landed:** the webhook moved into `LanguageFrontendRevalidator` (2s connect / 5s read timeouts), shared by the async listener and the admin's manual `POST /revalidate-frontend` endpoint. Duplicate POSTs per multi-event action remain accepted-and-idempotent.
- **Where:** `language/internal/infrastructure/LanguageCacheRevalidationListener.java:26` (`RestClient.create()`), `:36-50` (listener per `LanguageEvent`)
- **Problem:** `RestClient.create()` has no connect/read timeout configuration; an unresponsive frontend blocks the async `@ApplicationModuleListener` executor thread for the platform default (potentially minutes), and since one admin action can emit up to three events (`deactivateService` → `DisabledForWeb` + `UnmarkedRequired` + `DisabledForService`, `AppLanguage.java:147-160`) the module can tie up several threads per click while also POSTing the same webhook redundantly.
- **Fix:** Build the client with explicit timeouts (e.g. `ClientHttpRequestFactorySettings` with 2s connect / 5s read) injected via the constructor; optionally debounce by listening once and ignoring the event subtype (it already does the latter — a comment that duplicate POSTs are accepted-and-idempotent would do).
- **Effort:** S

## Cross-cutting items affecting this module

- **CC-2:** Another module-local `ErrorResponse` record (`language/internal/web/LanguageAdminController.java:147`), no shared error shape, no `MethodArgumentNotValidException` handler (currently moot — no `@Valid` inputs); the unmapped `IllegalStateException` gap is written up as F2.
- **CC-4:** `db/create.sql:35` hard-codes the 12 enum names in the `languages.code` check constraint — adding a `Language` constant requires the hand-edit of `create.sql` (jOOQ source) plus that constraint; `required` stays nullable by design for the ddl-auto backfill trap (`AppLanguage.java:42-50`).
- **CC-6:** The dual-use frontend/revalidate secret committed at `src/main/resources/application-dev.properties:28` is consumed by this module's `LanguageCacheRevalidationListener.java:30-34`.
- **CC-7:** Comparatively strong coverage (10 test classes incl. unit-level aggregate and queries-handler tests), but the two controller tests are full `@SpringBootTest` per the repo-wide pattern; no test covers F1's duplicate-registration path.
- **CC-8:** No module-level `package-info.java` at `language/` (the only doc of module scope is scattered class Javadoc); confirmed gap.

## Notes for the root summary

- `shared/domain/i18n`: consider defaulting `@SupportedLanguages` to `scope = SERVICE` (its default `ANY` is vacuous given the padded language cache — see F6); `RequiredLanguages`' fallback-to-ENGLISH vs dynamic-set mismatch with slug derivation is already covered in `excursionref/docs/application.md`.
- Platform operations: a language web-activation runbook (backfill → activate) or a cross-module translation-gap report would defuse F5 more thoroughly than anything the language module can do alone.
