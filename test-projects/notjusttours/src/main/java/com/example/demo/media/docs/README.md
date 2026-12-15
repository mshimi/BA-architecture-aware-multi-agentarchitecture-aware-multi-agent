# media — Module Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 41 main + 12 test files reviewed · docs-only review, no code changed_

## Purpose

The media module owns every uploaded binary in the system — images, videos and files (PDFs) — for all other modules, which reference media by raw UUID against a polymorphic `(entityType, entityId)` owner (excursions, supplier logos, content pages, support attachments, video posters). It exposes two module-root use cases (`UploadMediaUseCase` with a synchronous `execute` and a durable fire-and-forget `stageAsync`; `DeleteMediaUseCase`), consumes `MediaEvent.DeleteRequested` from other modules, and publishes `MediaEvent.Created`/`Deleted`. Bytes are served over `GET /api/media/**` (permit-all path rule; private media gated in-code to owner/admin), including byte-range video streaming and video covers. Derived artifacts — three JPEG renditions per image, a still-frame poster per video — are generated post-commit on background threads. Storage is a local-filesystem adapter under `${user.dir}/uploads` behind a swappable `MediaStorage` port.

## Current-state map

```
media/
├─ UploadMediaUseCase, DeleteMediaUseCase        root API: use-case interfaces (builder commands, sealed delete commands)
├─ MediaEvent (sealed), MediaType, MediaPrivacy, ImageVariant
├─ internal/application/                          @UseCase handlers (interface+Handler style) + @Component processors
│   ├─ UploadMediaHandler                         sync execute (non-transactional, compensating) + stageAsync (NO production callers yet)
│   ├─ StagedUploadProcessor / StagedUploadRecoveryJob   crash-safe staged pipeline; recovery gated off by default
│   ├─ MediaPostProcessor / MediaRenditionTrigger        image renditions, AFTER_COMMIT + TaskExecutor, no retry (TODO :67)
│   ├─ VideoPosterProcessor / VideoPosterTrigger         poster = real image Media owned by the video (video_poster)
│   ├─ MediaContentResolver                       all serve-path access checks (owner/admin) + variant fallback
│   ├─ DeleteMediaHandler / MediaDeletionListener sealed-switch delete; @ApplicationModuleListener for DeleteRequested
│   └─ OrphanedMediaSweeper                       storage-vs-DB diff, gated off by default; scalability TODO in-code
├─ internal/domain/                               Media aggregate (single table, type discriminator) + StagedUpload;
│   │                                             VOs: MediaOwner, MediaAccess, StoredFile, Rendition
│   └─ ports: MediaRepository, StagedUploadRepository, MediaStorage, MediaStagingStore, ImageProcessor, VideoPosterExtractor
├─ internal/infrastructure/                       JPA adapters (package-private JpaRepository + @Repository adapter),
│   │                                             LocalFileSystemMediaStorage (+staging under the SAME base path),
│   └─ ThumbnailatorImageProcessor (JPEG out), JCodecVideoPosterExtractor (H.264 MP4/MOV only)
└─ internal/web/                                  3 controllers, no inputs/views subpackages, no module advice;
                                                  MediaController + MediaVideoController (public serve, Range), AdminMediaVideoController
```

No queries layer (reads are byte-serving through `MediaContentResolver`), no jOOQ. Tests: 12 files — 7 Mockito unit tests, 2 plain JUnit infrastructure tests, 2 `@SpringBootTest` web tests, 1 `@ApplicationModuleTest` (H2). Config: multipart 100MB/105MB app-wide (`application.properties:45-47`), storage at `media.storage.local.base-path=${user.dir}/uploads` (:50), `GET /api/media/**` permit-all (`security/internal/authorization/api/MediaApiRules.java:20`).

## Top 5 priorities

| # | Sev | Finding | Where |
|---|-----|---------|-------|
| 1 | HIGH | Delete flow removes storage objects inside the open transaction — a rollback restores rows but the bytes are gone for good | [application.md A2](application.md#a2-high-delete-flow-removes-storage-objects-inside-the-open-transaction--rollback-loses-the-bytes) |
| 2 | HIGH | Image decompression bombs decoded unbounded; reachable by any authenticated customer via support attachments | [infrastructure.md I4](infrastructure.md#i4-high-image-decompression-bombs-reach-the-decoder-unbounded--customer-triggerable-oom) |
| 3 | HIGH | Orphan sweep walks the staging directory and deletes live staged uploads the recovery job depends on | [infrastructure.md I1](infrastructure.md#i1-high-the-orphan-sweep-deletes-live-staged-uploads-staging-dir-is-inside-the-swept-tree) |
| 4 | HIGH | `stageAsync` races the caller's transaction — with recovery disabled, an upload can silently never materialise | [application.md A1](application.md#a1-high-stageasync-kicks-off-processing-before-the-callers-transaction-commits) |
| 5 | MED | `immutable` 365-day caching on mutable URLs (variant fallback serves the original forever; replaced video covers never propagate) | [web.md W1](web.md#w1-med-immutable-365-day-caching-on-urls-whose-bytes-legitimately-change) |

Also notable: no retry for failed rendition/poster generation ([application.md A3](application.md)), client-declared MIME trusted with no magic-byte check ([application.md A7](application.md)), JCodec resource bounds ([infrastructure.md I5](infrastructure.md)).

## Cross-cutting items affecting this module

- **CC-1 Authorization** — *positive manifestation*: `MediaContentResolver.canAccess` (`media/internal/application/MediaContentResolver.java:104-110`) is a real, working ownership check (owner-or-admin on private media) applied on all three serve paths; media's only write endpoints are admin-gated by the `/api/admin/**` path rule. Attach-target ownership for `(entityType, entityId)` is by design delegated to calling modules — no missing check on media's own endpoints.
- **CC-2 Error contract** — all three controllers return empty bodies: `MediaController.java:70-78`, `MediaVideoController.java:131-139` (404/403 as `ResponseEntity<Void>`), and `AdminMediaVideoController.java:65-73` swallows the `IllegalArgumentException` message on 400 (validation detail like "File too large: N bytes" is lost). No module `@RestControllerAdvice` (see web.md W4).
- **CC-4 Schema management** — `media_rendition` has no primary key and no unique `(media_id, variant)` (`src/main/resources/db/create.sql:40`, see domain.md D1); `media.storage_key` is not unique; all media constraints exist only via `ddl-auto` + the hand-maintained `create.sql`.
- **CC-5 Token lifecycle** ✅ *Addressed 2026-07-30, two ways.* Public media no longer reaches this application at all — a client composes the CDN URL, and `AuthCookieFactory` sets no `Domain`, so the cookie is not even sent to the CDN host: the 401 is unreachable by construction rather than merely unlikely. And `ApiAuthErrorHandlers.entryPoint()` now **clears the `access_token` cookie** when it rejects one that was sent as a cookie, so a stale token costs one failed request instead of blanking every image until the browser is cleared by hand. Original finding: public media delivery breaks for any visitor holding an expired `access_token` cookie: `BearerTokenAuthenticationFilter` 401s a present-but-invalid token even on the permit-all `GET /api/media/**` path (`MediaApiRules.java:20`; resource server wiring `security/internal/config/ApiSecurityConfig.java:62-68`), so with the 1h TTL and no refresh, all images/videos 401 site-wide until the cookie clears.
- **CC-7 Test shape** — media is the counter-example to the `@SpringBootTest`-everywhere norm: 7 Mockito unit tests + 2 plain JUnit infra tests, only 2 `@SpringBootTest` (web) + 1 `@ApplicationModuleTest`. Gap: zero end-to-end coverage of the async pipeline (acknowledged TODO at `src/test/java/com/example/demo/media/MediaModuleIntegrationTest.java:55-56`), and none of the HIGH findings above (sweeper/staging interaction, delete rollback) are exercised.
- **CC-8 Stale docs** — the module has **no** `package-info.java` at all (module root or any subpackage) — the only layer documentation is class-level Javadoc; plus the WebP/`Image` Javadoc drift on the public API (domain.md D3/D4).
- **CC-9 Dead/unwired** — ✅ Resolved 2026-09-05: `media.sweepers.enabled=${MEDIA_SWEEPERS_ENABLED:true}` — both sweepers on by default (Scheduler jobs: `staged-upload-recovery */10`, `orphaned-media-sweep` daily 04:10). The orphan sweep gained a 24h grace period and a >500 mass-delete fuse. Still true: the `stageAsync` staging pipeline has **zero production callers** — only `catalog/docs/application-excursion.md:85` recommends adopting it.

## Notes for the root summary

- security: `BearerTokenAuthenticationFilter` rejects expired/invalid cookies with 401 even on permit-all paths — consider ignoring invalid bearer tokens for public GETs (or clearing the cookie on 401) or public media breaks for returning visitors after token expiry.
- catalog/content/supplier: upload use cases run `UploadMediaUseCase.execute` inside their `@Transactional` methods (already flagged in `catalog/docs/application-excursion.md:85`); `stageAsync` is the intended fix but needs media A1 fixed first.
- consumers of media ids (supplier logo, catalog covers, content pages, support attachments): verify each clears its reference on `MediaEvent.Deleted` — media deletes by parent/owner can otherwise leave dangling UUIDs (support stores `media_id` with no FK, `create.sql:59`).
- global config: `spring.servlet.multipart.max-file-size=100MB` applies to every multipart endpoint app-wide, not just video uploads — modules with smaller caps only enforce them in code after the full body is read.
