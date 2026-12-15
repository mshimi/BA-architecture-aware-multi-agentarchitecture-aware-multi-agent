# media — Web Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 3 files reviewed · docs-only review, no code changed_
_Scope: `media/internal/web` (`MediaController`, `MediaVideoController`, `AdminMediaVideoController`)_

## What's already good

- Hand-rolled `Range` negotiation in `MediaVideoController` is correct where it matters: clamping via `HttpRange.getRangeStart/End(total)`, `206` with `Content-Range` + `Accept-Ranges`, `416` with `bytes */total` for unsatisfiable ranges, and a documented single-range simplification — backed by a streaming range reader, so no buffering of 100MB videos.
- The public/private cache split is deliberate and consistent across all three serve endpoints: `noStore()` for private media, long-lived public caching for public media — private bytes never land in shared caches.
- Controllers are thin HTTP adapters: every access decision lives in `MediaContentResolver`, anonymous access is modeled explicitly (`Requester.anonymous()`), and admin write endpoints sit under `/api/admin/**` where the global `ROLE_ADMIN` rule applies (`security/internal/authorization/api/AdminApiRules.java:16`).

## Findings

### Logic & correctness

#### W1 [MED] `immutable` 365-day caching on URLs whose bytes legitimately change ✅ Fixed 2026-07-30
- **Where:** `media/internal/web/MediaController.java:49-57`; `media/internal/web/MediaVideoController.java:99-106`; fallback at `media/internal/application/MediaContentResolver.java:112-121`
- **Problem:** Two mutable responses are served with `max-age=365d, public, immutable`. (a) `GET /api/media/{id}?variant=THUMBNAIL` falls back to the **original** while renditions are still generating (deliberately forgiving), but the fallback is cached immutably — browsers and any CDN pin the full-size original under the variant URL for a year, so the rendition never reaches returning clients and the thumbnail URL permanently costs original-sized bytes. (b) `GET /api/media/videos/{id}/cover` serves whatever poster is *currently* linked, and `SetVideoCoverUseCase` exists precisely to replace it — a replaced cover stays invisible to anyone who cached the old one. If rendition generation fails permanently (application.md A3), (a) is not even self-healing.
- **Fix:** Send `immutable` only when the response really is immutable: in `resolve`, surface whether the requested variant was served or fell back, and use a short `max-age` (or `no-cache` + `ETag` on the storage key) for fallback responses; for `/cover`, drop `immutable` and use `ETag`/`Last-Modified` on the poster id so replacement propagates on revalidation.
- **Effort:** M
- **Fixed as described**, plus the underlying cause of (a): `MediaContentResolver.Content` now carries `exactVariant`, and `MediaCachePolicy` is the single place that turns it into a header — immutable for an exact answer, a 1-minute `public` TTL for a substitution. `/cover` returns `CoverContent(posterId, content)`, is cached `public, max-age=300` with **no** `immutable`, and revalidates against an ETag derived from the poster id (so a replaced cover propagates and an unchanged one costs a 304, not a payload). Separately, (a) now barely arises at all: renditions are generated **synchronously** during upload (`UploadMediaHandler.execute`), because a client composes `.../{id}/medium` from the media id alone and must not race the generator. The fallback stays as a safety net for staged uploads and pre-existing rows.

#### W2 [LOW] Malformed-`Range` fallback is unreachable — Spring MVC intercepts 200 + `Resource` + `Range`
- **Where:** `media/internal/web/MediaVideoController.java:109-119` (and the range-less 200 at :64-72)
- **Problem:** `parseRanges` maps a malformed `Range` header to "no range → serve whole object", but when a controller returns a 200 `ResponseEntity<Resource>` and the request carries a `Range` header, Spring MVC's `HttpEntityMethodProcessor` applies its own range handling to the response: it re-parses the raw header and answers `416` on `IllegalArgumentException`. So the documented lenient fallback never executes (a valid `Range` never reaches the 200 branch — the controller answers 206 itself — but a malformed one yields Spring's 416, not the intended full body). Same mechanism silently auto-206s ranged requests against the image endpoint (`MediaController.get`), which happens to be harmless.
- **Fix:** Either accept the framework behavior and fix the comment/Javadoc (416 on malformed range is RFC-acceptable), or return the full body with status set via a different path. Verify with a MockMvc test sending `Range: bytes=abc`.
- **Effort:** S

#### W3 [LOW] Missing storage object surfaces as 500 instead of 404
- **Where:** `media/internal/web/MediaController.java:57`; `media/internal/web/MediaVideoController.java:71`, `:91`, `:106`
- **Problem:** `content.body().get()` opens the file lazily; if the DB row exists but the object is gone (possible via the delete-flow rollback in application.md A2, a failed sweep, or manual file loss), `LocalFileSystemMediaStorage.open` throws `UncheckedIOException`, which no handler maps — the client gets a 500 mid-request.
- **Fix:** Catch the open failure (or a dedicated `StorageObjectMissing` exception from the adapter) and map to 404/410 in the controllers' `@ExceptionHandler` set.
- **Effort:** S

### Organization

#### W4 [MED] Duplicated principal mapping + exception handlers; convention says advice + argument resolver ✅ Fixed 2026-07-30
- **Where:** `media/internal/web/MediaController.java:61-78` and `media/internal/web/MediaVideoController.java:122-139` (identical `requester(Jwt)` helpers and identical `NotFound`/`AccessDenied` handlers); `media/internal/web/AdminMediaVideoController.java:65-73`
- **Problem:** Three controllers carry copy-pasted cross-cutting code, and the module bypasses both codebase conventions: principals are read via raw `@AuthenticationPrincipal Jwt` plus hand-parsing of the `authorities` claim (`MediaController.java:65-67`) instead of the `@CurrentUser`-style argument resolvers used elsewhere, and there is no module-scoped `@RestControllerAdvice` (the error records/handlers are per-controller, all returning empty bodies — see CC-2 in README). A change to the admin-claim convention would need three edits here.
- **Fix:** One package-private `MediaWebAdvice` for `NotFound`/`AccessDenied`/`IllegalArgumentException`, and a small `Requester` argument resolver (or reuse the security module's resolvers) so the claim-parsing lives once.
- **Effort:** S
- **Fixed as described**, with `MediaRequesters.from(Jwt)` rather than an argument resolver — one static call site each, and nothing else in the module needs a principal. `MediaWebAdvice` is `@Order(Ordered.HIGHEST_PRECEDENCE)` and package-scoped, per `ApiErrorAdviceOrderingTest`. This also closes half of **CC-2**: the advice's `IllegalArgumentException` handler returns the validation sentence, so an admin whose upload is rejected is now told why instead of getting an empty 400.

### Security

#### W5 [LOW] No `Content-Disposition` on served bytes; FILE media renders inline on the app origin ✅ Fixed 2026-07-30
- **Where:** `media/internal/web/MediaController.java:53-57`
- **Problem:** Responses carry only `Content-Type` (from the upload-time allowlist, which itself trusts the client mime — application.md A7). PDFs (`MediaType.FILE`, e.g. customer support attachments) therefore render inline in the browser on the API origin. Spring Security's default `X-Content-Type-Options: nosniff` is active (no `headers()` customization in `ApiSecurityConfig`), which blocks sniffing, so residual risk is low — but inline PDF on the app origin is unnecessary surface.
- **Fix:** Add `Content-Disposition: inline; filename="<id>.<ext>"` for images/videos and `attachment` for FILE media; consider `Content-Security-Policy: sandbox` on FILE responses as belt-and-braces.
- **Effort:** S
- **Fixed**, driven by a second requirement: once a browser fetches the object straight from storage there is no response of ours to add a header to, so the name has to be decided at upload time. `Media.downloadFilename` (nullable, documents only — not on `StoredFile`, which is embedded in renditions too) is set from `MultipartFile.getOriginalFilename()`, sanitised by `ContentDispositions.sanitise` (path separators and control chars stripped, length capped). `ContentDispositions.forObject` builds the one string used two ways: emitted as a response header by `MediaController`, and written as GCS object metadata by `GcsMediaStorage`. Both `filename` and RFC 5987 `filename*` are sent, which matters for the Arabic/Cyrillic/German names this actually sees. Images and video get no disposition at all — they are meant to render in place.
