# content — Application Review

_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 7 files reviewed · docs-only review, no code changed_
_Scope: `content/internal/application/**`_

## What's already good

- `PageSectionImages` is a genuinely elegant piece of design: one generic JSON-tree slot editor covers *every* image in *every* current and future section with zero per-section code, preserves alt text across swaps, reports the displaced media id for cleanup, and is unit-tested including the rejection paths (`PageSectionImagesTest`).
- `SavePageContentUseCase` keeps the aggregate contract honest: the `PageDefaults.isRegistered` allowlist means a typo'd key can never mint a junk row, and the wholesale-replace upsert exactly matches the aggregate's design.
- The media handshake is admin-friendly and correctly layered: the admin uploads a *file* and never touches media ids; the id lands in the page via the slot editor (`UploadPageImageUseCase.java:42-54`).
- The FAQ use cases are small and idempotent where it matters: delete is a no-op when already gone (`DeleteFaqUseCase.java:24-26`), and `SetFaqActiveUseCase.java:27-29` short-circuits no-change calls so the storefront cache isn't busted gratuitously.

## Findings

### Logic & correctness

#### A1 [HIGH] Replaced media is destroyed inside the open transaction ✅ Fixed 2026-07-26
- **Where:** `content/internal/application/UploadPageImageUseCase.java:51-53`; `content/internal/application/RemovePageImageUseCase.java:37-38`
- **Problem:** `DeleteMediaUseCase` deletes the DB row transactionally but the storage objects *immediately* (media's `DeleteMediaHandler` deletes the row first, then `storage.delete` best-effort — non-transactional). Both content use cases call it before their own transaction commits. If the commit then fails — most plausibly an `ObjectOptimisticLockingFailureException` on `page_contents.version` when two admins edit the same page, or any flush/connection failure — the page save and the media *row* delete roll back, but the old image's bytes (original + renditions) are already gone: the still-current page now references media whose objects no longer exist. Irrecoverable data loss on a race.
- **Fix:** Defer the `deleteMedia.execute(...)` to after-commit: register a `TransactionSynchronization` (afterCommit), or publish a small internal event handled by an `@ApplicationModuleListener` (which is after-commit by construction, like the revalidation listeners). A rollback then leaves the old image fully intact.
- **Effort:** M

#### A2 [MED] Upload stores the file before validating the slot
- **Where:** `content/internal/application/UploadPageImageUseCase.java:42-49`
- **Problem:** `uploadMedia.execute` streams the original to storage synchronously (deliberately outside any transaction, per media's `UploadMediaHandler`) at line 44-46; only then does `PageSectionImages.setImage` (line 48) discover that the section or path is invalid and throw `IllegalArgumentException` (→ 400). The rollback removes the media *row* but not the stored object — every failed attempt leaves an unreferenced, row-less blob. The integration test `anUnknownSlotIsBadRequest` exercises exactly this path without noticing the leak.
- **Fix:** Validate before storing: run `PageSectionImages.setImage(sections, sectionKey, path, placeholderId)` (or extract a `validateSlot` that walks the path) *first*, then upload, then apply the edit with the real id.
- **Effort:** S

#### A3 [MED] Wholesale PUT leaks media
- **Where:** `content/internal/application/SavePageContentUseCase.java:29-40`
- **Problem:** Only the image endpoints manage the media lifecycle. `replaceSections` never diffs image ids, so replacing a page via `PUT /api/admin/pages/{key}` with a list that omits or overwrites ids — deleting a service card with a background, pasting older JSON, clearing an `Image` to null in the editor — drops the reference without deleting the media. Rows and storage objects accumulate forever; nothing ever calls `DeleteMediaUseCase.ByParent("content_image", pageKey)`.
- **Fix:** In `replaceSections`, collect media ids from old vs new sections (a small recursive walk over the JSON form, reusing `PageSectionImages`' machinery) and delete the removed ones after commit (same mechanism as A1). Alternative: a periodic reconciliation that deletes `content_image` media not referenced by any page.
- **Effort:** M

#### A4 [MED] No way to edit or reorder a FAQ
- **Where:** `content/internal/domain/faq/Faq.java:72-78` (only `activate`/`deactivate` mutators); `content/internal/web/FaqAdminController.java:46-74` (no update endpoint); `content/internal/domain/pages/homepage/FaqSection.java:18` (pages pin by id)
- **Problem:** The admin surface supports create / delete / (de)activate only. Fixing a typo in a question or answer requires delete + recreate — which mints a **new UUID**, so any saved page's `FaqSection.faqIds` still points at the dead id and the question silently disappears from that page. `sortOrder` can only ever append (`CreateFaqUseCase.java:27`), so display order is effectively frozen at creation order.
- **Fix:** Add `UpdateFaqUseCase` (category/question/answer, keeping the id) and a reorder operation (accept an ordered id list, reindex `sortOrder`), both publishing `FaqEvent.Changed`; expose as `PUT /api/admin/faqs/{id}` and `PUT /api/admin/faqs/order`.
- **Effort:** M

#### A5 [MED] Save accepts structurally invalid pages
- **Where:** `content/internal/application/SavePageContentUseCase.java:29-40`
- **Problem:** The only validation is that `pageKey` is registered. Accepted today: duplicate section keys (the image editor then always edits the first match — `PageSectionImages.java:78-83`); blank/missing keys (unaddressable sections, dropped silently by nothing); section types belonging to another page (an `authAside` on `home`); and sparse payloads — the integration test's own `HOME_SECTIONS` fixture shows a hero with only `headline` set, which permanently nulls `eyebrow`, `subheadline` and all `highlights` in 12 languages. Since no delete/reset endpoint exists, once a row is created the rich built-in defaults are unreachable forever.
- **Fix:** In the use case: reject blank/duplicate keys; optionally restrict incoming section *types* to the page's default set; add a reset operation (`DELETE /api/admin/pages/{key}` → drop the row so defaults return). Translation-completeness warnings belong to the web layer (queries-web.md W1/W3).
- **Effort:** M

#### A6 [MED] The slot editor never checks the target is an image slot
- **Where:** `content/internal/application/PageSectionImages.java:105-117` (`setChild`), `:127-132` (`imageId`)
- **Problem:** Any path an admin supplies that *exists* is overwritten with an `{id, alt}` map — pointing `path=link` at a service card replaces the CTA `Link`, `path=headline` replaces a `Translated`. Depending on the target type the rebuild in `toSections` then either fails late (Jackson error → bare 500, *after* the file was stored, compounding A2) or — because Jackson 3 ignores unknown properties by default — **silently succeeds with the target's fields nulled** (e.g. `Link` binds `{id, alt}` to `label=null, href=null`). The existing guard only validates that the path is navigable, not that it addresses an `Image`.
- **Fix:** In `edit()`, before `setChild`, require the existing value to be `null` or a map containing only `id`/`alt` keys; otherwise throw `IllegalArgumentException("path does not address an image slot")` so the controller's 400 mapping applies.
- **Effort:** S

#### A7 [LOW] Deleting a FAQ leaves dangling ids in saved pages
- **Where:** `content/internal/application/DeleteFaqUseCase.java:23-29`; `content/internal/domain/pages/homepage/FaqSection.java:18-24`
- **Problem:** No cleanup of `FaqSection.faqIds` referencing the deleted id. The frontend degrades gracefully (unresolvable ids just don't render), but dead ids accumulate, count against `MAX_QUESTIONS = 10`, and make the admin editor show pins that resolve to nothing.
- **Fix:** On delete, load the registered pages (there are six), strip the id from any `FaqSection`, and save touched pages (which also busts the content cache correctly). Defaults pinning seeded ids can't be stripped — acceptable, they only apply while unsaved.
- **Effort:** S

#### A8 [LOW] First-save race on a page ends in a 500
- **Where:** `content/internal/application/SavePageContentUseCase.java:33-39`
- **Problem:** Two concurrent first saves both see `findByKey` empty and both insert; the loser hits the `page_key` PK at flush → `DataIntegrityViolationException` → bare 500. `@Version` only guards the update path.
- **Fix:** Catch the constraint violation and retry once as an update (or accept and map to 409 alongside queries-web.md W2).
- **Effort:** S

#### A9 [LOW] `maxSortOrder() + 1` is not concurrency-safe
- **Where:** `content/internal/application/CreateFaqUseCase.java:27`
- **Problem:** Concurrent admin creates can share a `sortOrder`; ordering then falls back to the id tiebreak in `findAllByOrderBySortOrderAscIdAsc`. Harmless at admin cardinality — recording so it isn't "discovered" later.
- **Fix:** None needed now; a reorder use case (A4) would make explicit ordering authoritative anyway.
- **Effort:** S

### Organization

#### A10 [LOW] `currentSections` duplicated across the two image use cases
- **Where:** `content/internal/application/UploadPageImageUseCase.java:57-61`; `content/internal/application/RemovePageImageUseCase.java:41-45`
- **Problem:** Identical private helper (saved-or-default sections with `UnknownPageException`), and the two classes share all collaborators and one Javadoc story.
- **Fix:** Merge into a single `PageImageUseCase` with `upload(...)`/`remove(...)`, or extract the helper into `PageSectionImages`.
- **Effort:** S

### Readability

#### A11 [LOW] Inline `java.util.UUID` in a public signature
- **Where:** `content/internal/application/RemovePageImageUseCase.java:31`
- **Problem:** `public void remove(String pageKey, String sectionKey, String path, java.util.UUID updatedBy)` — the only fully-qualified type in the module; every sibling imports `UUID`.
- **Fix:** Import it.
- **Effort:** S

## Minor items (uncurated)

- `PageSectionImages.toMaps`/`toSections` (`PageSectionImages.java:70-76`) round-trip via `writeValueAsString` + `readValue`; `MAPPER.convertValue`-style tree conversion would skip the intermediate string (micro, admin-only path).
- Content use cases throw exceptions rather than returning `shared/domain/Result` — one of the two accepted styles, but worth noting the module is exception-only while the brief names `Result` as the default error channel; consistent *within* the module, so no change urged.
- Cross-module note: `UploadPageImageUseCase`/`RemovePageImageUseCase` import media root-API use cases directly rather than via an `internal/external` Gateway — this matches what catalog/supplier/geography already do, so it is recorded as a root-summary item in `README.md`, not a finding here.
