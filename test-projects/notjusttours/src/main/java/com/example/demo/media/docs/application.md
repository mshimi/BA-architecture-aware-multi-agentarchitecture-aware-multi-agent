# media — Application Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 12 files reviewed · docs-only review, no code changed_
_Scope: `media/internal/application` (upload/delete handlers, content resolver, post-processors, triggers, sweepers)_

## What's already good

- The staged-upload design is a genuinely crash-safe pattern: durable bytes (`MediaStagingStore`) + a durable `StagedUpload` row, an idempotent `StagedUploadProcessor` (media-exists short-circuit, row-create + staging-row-delete in one `TransactionTemplate`, staged bytes deleted only after commit), and a recovery job that retries stragglers.
- `MediaRenditionTrigger` / `VideoPosterTrigger` react to `MediaEvent.Created` with `@TransactionalEventListener(AFTER_COMMIT)`, which correctly solves the nested-transaction visibility race for the synchronous `execute()` path (media uploaded inside e.g. register-excursion only becomes processable once the outer transaction commits) — and both processors are idempotent no-ops, so duplicate triggering is harmless.
- `UploadMediaHandler` is deliberately *not* `@Transactional`, with the reasoning documented (streaming to storage must not pin a pooled connection) and a compensation path that deletes written objects on failure.
- `MediaContentResolver` centralizes access decisions for all three serve paths (media, video stream, video cover) — an actual, working private-media ownership check (owner or admin), which is rarer in this codebase than it should be (CC-1).

## Findings

### Logic & correctness

#### A1 [HIGH] `stageAsync` kicks off processing before the caller's transaction commits ✅ Fixed 2026-07-26
- **Where:** `media/internal/application/UploadMediaHandler.java:117-121`; `media/internal/application/StagedUploadProcessor.java:55-58`
- **Problem:** `stageAsync` saves the `StagedUpload` row and immediately submits `stagedUploadProcessor.process(mediaId)` to the `TaskExecutor`. When the caller runs inside its own `@Transactional` — the exact scenario this API exists for (caller supplies the `mediaId` so its aggregate can reference it; `catalog/docs/application-excursion.md:85` recommends `RegisterExcursionUseCase`, which is transactional, adopt it) — the row save joins the outer transaction and is not yet visible to the worker thread; `process()` finds no staging row and silently returns. The safety net, `StagedUploadRecoveryJob`, is disabled by default (`media.sweepers.enabled`, CC-9), so the upload is never materialised: staging bytes and row linger forever while the caller's aggregate references a media id that never exists. This is the same race `MediaRenditionTrigger`'s Javadoc explicitly warns about — solved for `execute()`, reintroduced for `stageAsync`.
- **Fix:** When a transaction is active, defer the submit via `TransactionSynchronizationManager.registerSynchronization(afterCommit(...))` (or publish an internal event handled `AFTER_COMMIT`, mirroring the rendition trigger); submit directly only when no transaction is active. Document that enabling the recovery job is mandatory wherever `stageAsync` is used.
- **Effort:** S

#### A2 [HIGH] Delete flow removes storage objects inside the open transaction — rollback loses the bytes ✅ Fixed 2026-07-26
- **Where:** `media/internal/application/DeleteMediaHandler.java:43-53` (with `@Transactional` at :31-32); `media/internal/application/SetVideoCoverUseCase.java:61-63`
- **Problem:** `deleteAll` interleaves `repository.delete(media)` (transactional, only real at commit) with `storage.delete(...)` (immediate, irreversible). If the transaction rolls back after some files were deleted — an exception on a later item of a `ByParent`/`ByOwner` batch, or a commit failure — the rows come back but their bytes are gone: media that 500s on serve, forever. The Javadoc's claim that "the DB row is authoritative, so it is deleted first" doesn't hold inside one transaction. `SetVideoCoverUseCase` has the same shape: the old poster's files are deleted (via `DeleteMediaUseCase.ById`) inside its `@Transactional`, so a rollback of the cover swap destroys the still-referenced old cover.
- **Fix:** Collect storage keys during the transaction and delete files after commit — either a `TransactionSynchronization.afterCommit`, or move file cleanup into a listener on `MediaEvent.Deleted` (already published per media; an `@ApplicationModuleListener` would add at-least-once retry for free). A failed post-commit delete then leaves only a sweepable orphan, matching the documented intent.
- **Effort:** M

#### A3 [MED] Rendition / poster generation is fire-and-forget with no retry ✅ Fixed 2026-07-26
- **Where:** `media/internal/application/MediaPostProcessor.java:64-72` (acknowledged in the TODO at :67-69); `media/internal/application/MediaRenditionTrigger.java:31-35`; `media/internal/application/VideoPosterTrigger.java:31-35`
- **Problem:** Both triggers are plain `@TransactionalEventListener`s (not registry-backed `@ApplicationModuleListener`s), and the work is handed to a `TaskExecutor` with no completion tracking: a crash between commit and task completion, an executor rejection, or any processing failure leaves an IMAGE permanently without renditions or a VIDEO without a cover — nothing ever re-runs it. The impact is amplified by web-layer caching (web.md W1): the full-size original then gets immutably cached under the variant URL, so even a later manual fix won't reach clients.
- **Fix:** Add the reconcile job the TODO sketches (scheduled: IMAGE media older than N minutes with empty renditions → `generateRenditions`; VIDEO with null `posterImageId` and a decodable mime → `generatePoster`), or route the triggers through `@ApplicationModuleListener` so the event publication registry redelivers after crashes. Both processors are already idempotent, so retry is safe.
- **Effort:** M

#### A4 [LOW] `ByOwner` delete processes a private video's poster twice
- **Where:** `media/internal/application/DeleteMediaHandler.java:37` and `:48-51`; poster inherits the owner at `media/internal/application/VideoPosterProcessor.java:73`
- **Problem:** A private video's poster carries the same `access.owner`, so `findByOwnerUser` returns both the video and its poster. If the video is processed first, the cascade deletes the poster; when the outer loop then reaches the poster entity, `markDeleted()` registers a second `Deleted` event which `repository.delete` publishes even though the row removal itself no-ops — consumers see a duplicate `MediaEvent.Deleted` for the poster.
- **Fix:** Track already-processed ids in `deleteAll` (a `Set<UUID>`) and skip repeats.
- **Effort:** S

#### A5 [LOW] Failure-path cleanup can mask the original exception
- **Where:** `media/internal/application/MediaPostProcessor.java:66`; `media/internal/application/VideoPosterProcessor.java:80`
- **Problem:** Inside the `catch` blocks, `renditionKeys.forEach(storage::delete)` / `storage.delete(posterKey)` run unguarded; `LocalFileSystemMediaStorage.delete` throws `UncheckedIOException` on I/O failure, which would replace the root cause and (in the forEach) skip remaining cleanup. `DeleteMediaHandler.safeDelete` already models the right pattern.
- **Fix:** Wrap the cleanup deletes in the same swallow-and-log guard.
- **Effort:** S

### Performance

#### A6 [LOW] `SetVideoCoverUseCase` streams the upload to storage inside `@Transactional`
- **Where:** `media/internal/application/SetVideoCoverUseCase.java:41-56`
- **Problem:** The multipart cover image is read and written to storage while a transaction (and its pooled connection) is open — exactly the cost `UploadMediaHandler`'s design note (:33-36) exists to avoid. Admin-only and ≤15MB, so impact is modest today.
- **Fix:** Upload before opening the transaction (compensating delete on failure), and defer the old-poster file deletes to after commit (falls out of the A2 fix).
- **Effort:** M

### Security

#### A7 [MED] Upload validation trusts the client-declared Content-Type; no magic-byte check ✅ Direct-upload path covered 2026-07-30
- **Where:** `media/internal/application/UploadMediaHandler.java:69`, `:102`, `:149-156`
- **Problem:** `validate` checks `file.getContentType()` — a client-controlled header — against the allowlists. Any bytes whatsoever can be stored as `image/jpeg` / `video/mp4` / `application/pdf`; the declared type is persisted on `StoredFile` and later drives both processing (ImageIO/JCodec fail on mismatch → permanently unprocessed media, see A3) and the public serve-time `Content-Type` on the permit-all `GET /api/media/**`. The allowlist does keep executable types (HTML/SVG) out of the serve path, and Spring Security's default `X-Content-Type-Options: nosniff` applies, so this is not directly stored XSS — but it allows hosting arbitrary mislabeled bytes on public URLs and produces confusing downstream failures.
- **Fix:** Sniff the leading bytes (JPEG/PNG/GIF/PDF/MP4/WebM signatures — a ~20-line helper, or Apache Tika) and reject on mismatch with the declared type before storing; for images, optionally require a successful bounded decode (pairs with infrastructure.md I2).
- **Effort:** M
- **2026-07-30 — closed on the direct-upload path**, which is where it became urgent: those bytes reach storage without anything having looked at them, so the recorded content type is purely the client's claim, and the object would be published at a permanent public URL under it. `ContentSignatures` checks the leading bytes against the declared format when the upload is completed; a mismatch deletes the staged object instead of promoting it. **The multipart path still trusts the label** — an image there at least has to survive being decoded (renditions are synchronous now, so a renamed archive fails the upload), but a mislabelled PDF or video would still be stored. Same helper, one call site, whenever that is worth closing.
