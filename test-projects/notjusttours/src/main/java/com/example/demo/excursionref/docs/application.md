# excursionref — Application Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 6 files reviewed · docs-only review, no code changed_
_Scope: `excursionref/internal/application` — `CategoryHandler`, `TagHandler`, `InfoItemHandler`, `ReviewPointHandler`, `BookingFieldHandler`, `CoverImages` (plus their public `*UseCase` root interfaces where the finding is an API gap)_

## What's already good
- All five handlers are the sanctioned root-interface + internal `…Handler` style: package-private `@UseCase` classes, constructor injection, `@Transactional` on every public method, and typed `ExcursionRefException` variants instead of bare `IllegalStateException`s.
- `CoverImages` (`CoverImages.java:17-49`) cleanly encapsulates the media flow — synchronous upload returning the id to store, asynchronous `MediaEvent.DeleteRequested` for cleanup — and is reused by both cover-image paths; the media deletion listener is `@ApplicationModuleListener`, so deletes only happen after this module's commit.
- `TagHandler.updateName` (`TagHandler.java:38`) correctly excludes the tag itself from the uniqueness re-check (`!slug.equals(tag.slug()) && existsBySlug(slug)`), avoiding a false 409 on a same-slug rename.
- The `require(id)` → typed `…NotFound` pattern is identical in all five handlers — easy to audit.

## Findings

### Logic & correctness

#### A1 [MED] Missing English translation causes an unmapped 500 ✅ Fixed 2026-08-03

> **What landed:** the three slug-deriving handlers resolve English through `RequiredEnglish.of(...)` (exact lookup + blank guard) and throw `IllegalArgumentException` — the shared advice's 400 — naming the rule ("an English name is required — the slug is derived from it"). Unit test: `CategoryHandlerTest`.
- **Where:** `excursionref/internal/application/CategoryHandler.java:30`, `excursionref/internal/application/ReviewPointHandler.java:26`, `excursionref/internal/application/BookingFieldHandler.java:26`
- **Problem:** slug/code derivation calls `command.name().get(Language.ENGLISH)`; `Translated.get` throws `IllegalStateException` when English is absent (`shared/domain/i18n/Translated.java:30-36`). The controllers only enforce `@RequiredLanguages(scope = REQUIRED)` — a live, admin-configurable language set (`language` module) that is not structurally guaranteed to contain `ENGLISH` — and no controller maps `IllegalStateException`, so the request dies as a 500 instead of a 400.
- **Fix:** in the three handlers, resolve via `name.getExact(Language.ENGLISH)` and throw `IllegalArgumentException("an English name is required to derive the slug")` (already mapped to 400); alternatively pin English in the request constraint (`@RequiredLanguages({ENGLISH})` alongside the dynamic one).
- **Effort:** S

#### A2 [MED] Synchronous media upload inside the write transaction; orphaned bytes on rollback ✅ Fixed 2026-08-04 (orphan half)

> **What landed:** `CoverImages.upload` registers a `TransactionSynchronization` — on rollback the just-uploaded media id is delete-requested from a fresh `REQUIRES_NEW` transaction (same compensation shape as the supplier logo / transferref image flows), so the slug-race rollback no longer leaks orphans. The connection-pinning half (upload running inside the write transaction) is accepted as-is: admin-frequency writes, and splitting the handlers into non-transactional orchestration was judged not worth the churn.
- **Where:** `excursionref/internal/application/CategoryHandler.java:36` (create), `:66` (setCoverImage); `excursionref/internal/application/CoverImages.java:33-41`
- **Problem:** `UploadMediaUseCase` is deliberately not transactional — "storing the original is a slow, connection-free operation that must not pin a connection" (`media/internal/application/UploadMediaHandler.java:33`) — but both call sites invoke it from inside the category `@Transactional` method, so the slow file store runs with this transaction's connection pinned. And if `categories.save(...)` subsequently fails (e.g. a slug-uniqueness race at flush), the already-stored bytes/media row are orphaned: no `DeleteRequested` compensation is published, and the media sweepers are disabled by default (CC-9).
- **Fix:** perform the upload before entering the transactional write (split the handler into a non-transactional orchestration + transactional persist), and/or `coverImages.requestDelete(newId)` in a catch around the save.
- **Effort:** M

#### A3 [MED] Use-case command constraints are decorative and disagree with the web layer's scope ✅ Fixed 2026-08-04

> **What landed:** the drift is gone — all use-case command records now carry `@RequiredLanguages(scope = REQUIRED)` matching the web request records, and every interface states that input validation is enforced at the web edge (the annotations document the contract for non-web callers). No `@Validated` was added — the hard guards non-web callers rely on live in the handlers/domain (English-derivation, option rules).
- **Where:** `excursionref/CategoryUseCase.java:37` (`@RequiredLanguages`, default scope `WEB`) vs `excursionref/internal/web/CategoryAdminController.java:132` (`scope = REQUIRED`); `shared/annotations/UseCase.java` (plain `@Service`, no `@Validated`)
- **Problem:** nothing enforces the `@NotNull`/`@RequiredLanguages`/`@NoBlankTranslations` annotations on the command records — the handlers carry no `@Validated` and `@UseCase` adds none — so the only validation that actually runs is on the controllers' request records, which use a *different* language scope (`REQUIRED`) than the interfaces advertise (`WEB` default). Any future non-web caller (another module, a seeder) gets no protection while the API implies it. Same pattern on all five use-case interfaces.
- **Fix:** either add `@Validated` to the handlers (jakarta method validation on the command parameters) or remove the constraint annotations from the commands and state in the interface Javadoc that input validation is a web-layer concern; align the `RequiredLanguages` scope either way.
- **Effort:** S

#### A4 [MED] sortOrder is write-once — no use case can re-order reference lists ✅ Fixed 2026-08-03

> **What landed:** `changeSortOrder` on all four ordered aggregates (one-line setter + `touch()`), a `ChangeSortOrder` command per use case, and `sortOrder` on every PATCH endpoint. The admin dialogs now edit it in place, and the new Excel import applies it in bulk — re-ordering no longer means delete-and-recreate (which was impossible anyway).
>
> **2026-08-17 — the bulk `reorder` landed too** (categories, info items per type, review points): `Reorder(ids)` /
> `Reorder(type, ids)` commands, `PUT /api/admin/{categories|review-points}/order` and `PUT /api/admin/info-items/order`,
> with `GET …/order` returning the whole list unpaged for the console's Arrange view. The list must be a permutation of
> every row (`Reorders.requireComplete` → 422 `InvalidReorder`); positions are the list indexes, written through
> `reposition()` — which registers NO per-row event — and announced by ONE batch `…Reordered` event (N `StateChanged`
> would have meant N event_publication rows and N no-op catalog reconciliations). `Create.sortOrder` is now nullable:
> omitted = append after the current last (`nextSortOrder()`, the FAQ idiom) instead of jumping to the front, and an
> info item that changes type joins its new type at the end. `Summary` views carry `sortOrder` so catalog can order
> an excursion's assigned refs by it.
- **Where:** `excursionref/CategoryUseCase.java:19-53`, `excursionref/InfoItemUseCase.java:14-39`, `excursionref/ReviewPointUseCase.java:17-41`, `excursionref/BookingFieldUseCase.java:20-56`
- **Problem:** all four ordered aggregates accept `sortOrder` only at create; there is no update command (and no admin endpoint — `CategoryAdminController.UpdateRequest` at `CategoryAdminController.java:136-139` has no `sortOrder`) that can change it. Yet `sortOrder` is the default admin sort and the storefront ordering — an admin who wants to re-order must delete-and-recreate (and there is no delete either, so in practice the order is frozen forever).
- **Fix:** add a `changeSortOrder` (or bulk `reorder`) command per ordered aggregate plus PATCH support; the domain change is a one-line setter + `touch()`.
- **Effort:** M

#### A5 [LOW] Slug uniqueness is check-then-act — a concurrent duplicate becomes a 500 ✅ Fixed 2026-08-03

> **What landed:** module advice maps `DataIntegrityViolationException` → **409 `ALREADY_EXISTS`** ("just taken by a concurrent change — reload and try again"). Mapped at the advice, not caught per handler: the violation surfaces at commit-time flush, outside the handler's try scope, and every unique constraint in this module is a slug/code.
- **Where:** `excursionref/internal/application/CategoryHandler.java:31`, `TagHandler.java:26`, `ReviewPointHandler.java:27`, `BookingFieldHandler.java:27`
- **Problem:** `existsBySlug` then `save`; under concurrent creates the DB unique constraint fires at flush as `DataIntegrityViolationException` (unmapped → 500) instead of the 409 the pre-check produces. Admin-only traffic makes the race unlikely, but the failure mode is ugly.
- **Fix:** catch `DataIntegrityViolationException` around the save and rethrow `ExcursionRefException.SlugAlreadyExists`.
- **Effort:** S

## Minor items (uncurated)
- `CategoryUseCase.Create.image` is never supplied by the web layer (`CategoryAdminController.java:77` always passes `null`); the one-call create-with-image path is exercised only by the integration test — either wire a multipart create endpoint or drop the parameter.
- `TagHandler.create` derives the slug from the untrimmed name but registers `name.trim()` (`TagHandler.java:25-29`) — harmless (the normalizer collapses whitespace), just asymmetric.
- `CategoryHandler.ENTITY_TYPE = "excursion_category"` (`CategoryHandler.java:17`) is the only handler with a media entity type; if other reference types ever gain images, hoist the naming convention into `CoverImages`.
