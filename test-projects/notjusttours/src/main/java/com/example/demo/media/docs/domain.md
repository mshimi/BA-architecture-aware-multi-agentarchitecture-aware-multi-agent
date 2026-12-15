# media — Domain Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 18 files reviewed · docs-only review, no code changed_
_Scope: module root API (`media/*.java` — 6 files) + `media/internal/domain` (12 files)_

## What's already good

- `Media` is a textbook aggregate for this codebase's conventions: static factories per kind (`image`/`video`/`file`), type-guarded operations (`addRendition` / `attachPoster` throw `IllegalStateException` on the wrong kind), record-style accessors, `@NoArgsConstructor(access = PROTECTED)` as the only Lombok, events registered in the constructor and on `markDeleted()` so persistence publishes them atomically.
- `MediaAccess` makes the privacy/owner contradiction unrepresentable in its compact constructor (PRIVATE ⇒ owner set, PUBLIC ⇒ owner null), and `MediaOwner` enforces the polymorphic ID-reference (never a JPA relation) with blank-checks — exactly the inter-module decoupling rule.
- The four ports (`MediaStorage`, `MediaStagingStore`, `ImageProcessor`, `VideoPosterExtractor`) are small, framework-free and honestly documented: `openRange` spells out its `[start, endInclusive]` contract and who clamps, `VideoPosterExtractor` documents best-effort semantics, and `MediaStorage`'s Javadoc correctly describes the one-class cloud swap.
- `DeleteMediaUseCase.Command` and `MediaEvent` are sealed, so `DeleteMediaHandler` and `MediaDeletionListener` switch exhaustively — adding a delete mode is a compile-error-driven change.

## Findings

### Logic & correctness

#### D1 [LOW] `addRendition` accepts duplicate variants
- **Where:** `media/internal/domain/Media.java:120-128`
- **Problem:** Nothing prevents two `Rendition`s with the same `ImageVariant` on one media, and the `media_rendition` table has no primary key or unique constraint (`src/main/resources/db/create.sql:40`). Today only one `Created` event triggers one generation pass, but the planned rendition-retry job (see application.md A3) or a concurrent duplicate trigger would run `generateRenditions` twice past its `renditions().isEmpty()` check-then-act, persisting 6 rows and orphaning 3 files. `MediaContentResolver.pick` uses `findFirst`, so serving silently hides the duplicates.
- **Fix:** In `addRendition`, reject (or replace) an existing rendition of the same variant; add a unique `(media_id, variant)` to the hand-maintained `create.sql`.
- **Effort:** S

#### D2 [LOW] `StagedUpload.of` validates only `mediaId`
- **Where:** `media/internal/domain/StagedUpload.java:60-72`
- **Problem:** Unlike every other domain type in this module (`MediaOwner`, `MediaAccess`, `StoredFile` all validate in constructors), `StagedUpload.of` null-checks only `mediaId`; `entityType`, `entityId`, `type`, `privacy` and `staged` ride on `nullable = false` columns, so a bad caller fails at flush time with a constraint violation instead of a clear message at the call site.
- **Fix:** Add the same `Objects.requireNonNull` / blank-checks the sibling factories use.
- **Effort:** S

### Readability

#### D3 [LOW] `ImageVariant` Javadoc claims WebP renditions; the encoder emits JPEG
- **Where:** `media/ImageVariant.java:10-11`
- **Problem:** The module-root (public API) Javadoc states "every rendition is WebP-encoded", but `ThumbnailatorImageProcessor` deliberately encodes JPEG (`OUTPUT_MIME = "image/jpeg"`, documented there as avoiding a native WebP dependency). Consumers reading the public enum are told the wrong format.
- **Fix:** Reword to "the encoding format is carried by each rendition's `mimeType` (currently JPEG)" so the API doc stays true if the encoder changes.
- **Effort:** S

#### D4 [LOW] `Rendition` Javadoc references a nonexistent `Image` aggregate (and WebP again)
- **Where:** `media/internal/domain/Rendition.java:11-13`
- **Problem:** "A derived, WebP-encoded size of an `{@link Image}`" — there is no `Image` type (the aggregate is `Media`), so the `{@link}` doesn't resolve, and the WebP claim has the same drift as D3. Same stale `Image` wording appears in `ImageProcessor.java:7` ("turns a source image…" is fine, but `Rendition`'s owner reference is wrong).
- **Fix:** Point the Javadoc at `Media` and drop the format claim.
- **Effort:** S
