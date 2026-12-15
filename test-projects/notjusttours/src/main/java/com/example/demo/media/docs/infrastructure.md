# media — Infrastructure Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 8 files reviewed · docs-only review, no code changed_
_Scope: `media/internal/infrastructure` (local FS storage + staging, Thumbnailator, JCodec, JPA adapters)_

## What's already good

- No path traversal by construction: keys are composed server-side and the web layer never accepts a storage key from the client — keys only flow DB → storage. _(Updated: keys are now `{public|private}/{mediaId}/{original|thumbnail|medium|large}`, composed by `MediaObjectRef.canonicalKey()` and passed **into** `store` by the caller, rather than invented by the adapter. Extension-free, because the frontend composes public CDN URLs from a bare media id and cannot know the mime type; the object's stored content type carries that instead. `MediaObjectRefTest` pins the literals — they are a cross-repository contract with `src/modules/media/api/cdn.ts`.)_
- The range primitive is correct and memory-flat: `openRange` seeks with `skipNBytes` (closing the stream on failure) and caps reads with a hand-rolled `BoundedInputStream` (`LocalFileSystemMediaStorage.java:65-85`, `:126-164`), with a comment mapping it to a future cloud ranged-GET.
- Ports-and-adapters exactly per convention: package-private `MediaJpaRepository` / `StagedUploadJpaRepository` behind `@Repository` adapters; the orphan-sweep key queries are JPQL scalar projections (`MediaJpaRepository.java:25-30`) rather than aggregate loads.
- Codec tech is fully quarantined behind the domain ports, with honest limitation docs (JCodec = H.264 in MP4/MOV only; WebM degrades to "no auto-cover") — an FFmpeg swap really would be one class.

## Findings

### Logic & correctness

#### I1 [HIGH] The orphan sweep deletes live staged uploads (staging dir is inside the swept tree) ✅ Fixed 2026-07-26
- **Where:** `media/internal/infrastructure/LocalFileSystemMediaStorage.java:97-112` (walks all of `basePath`); `media/internal/infrastructure/LocalFileSystemMediaStagingStore.java:25` (staging lives at `basePath/staging`)
- **Problem:** `keysOlderThan` walks the entire base path, so it returns `staging/{uuid}` keys for staged uploads. Staged bytes are referenced only by `media_staging` rows — never by `Media` rows — so `OrphanedMediaSweeper.sweep()` (which diffs against `allReferencedStorageKeys()`, i.e. `media` originals + renditions only) classifies **every staging file older than 1 hour as an orphan** and deletes it via `storage.delete("staging/{uuid}")`, which resolves inside the staging directory. The same flag (`media.sweepers.enabled`) activates both the sweeper and `StagedUploadRecoveryJob`, so the moment the safety net is turned on, the 03:15 sweep destroys exactly the stragglers the recovery job exists to save; recovery then throws `UncheckedIOException` on the missing file every 10 minutes forever, and the "a staged image is never silently lost" guarantee (StagedUpload Javadoc) is broken.
- **Fix:** Exclude the `staging/` subtree in `keysOlderThan` (filter on the relativized key prefix), or relocate the staging store outside `media.storage.local.base-path`, or include `media_staging.storage_key` values (prefixed) in the referenced-key set. Add a test: stage an upload, age it, run `sweep()`, assert the staged file survives.
- **Effort:** S

### Readability

#### I2 [LOW] Silent format degradations in the image pipeline are undocumented at the port level
- **Where:** `media/internal/infrastructure/ThumbnailatorImageProcessor.java:44-63`
- **Problem:** Animated GIFs (an allowed upload type) are reduced to their first frame in renditions (`ImageIO.read` decodes frame 0) and transparency is flattened when re-encoding to JPEG. Serving falls back to the original for `variant=null` so full-quality bytes survive, but neither `ImageProcessor` nor the class Javadoc mentions the behavior, and the `ImageVariant` API doc actively claims a different output format (domain.md D3).
- **Fix:** One sentence on the port ("renditions are still images; animation and alpha are not preserved") and align the API docs.
- **Effort:** S

### Performance

#### I3 [LOW] Rendition generation buffers original + full raster per job
- **Where:** `media/internal/infrastructure/ThumbnailatorImageProcessor.java:39-51`; fed by `media/internal/application/MediaPostProcessor.java:75-81` (`readAllBytes`)
- **Problem:** Each job holds the whole original (≤15MB) plus the decoded `BufferedImage` (width×height×3-4 bytes) plus three output buffers. With Boot's default 8-thread `applicationTaskExecutor` that is bounded, but a burst of large uploads stacks ~8 full decodes concurrently. Not a problem at current volumes; worth knowing before raising the image cap or executor size. (The malicious-input variant of this is I4, which *is* actionable now.)
- **Fix:** None needed today; if it becomes hot, resize via `Thumbnails.of(InputStream)` per size or a dedicated bounded executor for media processing.
- **Effort:** S

### Security

#### I4 [HIGH] Image decompression bombs reach the decoder unbounded — customer-triggerable OOM ✅ Fixed 2026-07-26
- **Where:** `media/internal/infrastructure/ThumbnailatorImageProcessor.java:44`
- **Problem:** `ImageIO.read` fully decodes whatever passed the byte-size cap. A tiny, highly compressed PNG (e.g. 50KB declaring 20,000×20,000 px) allocates a multi-GB raster and can exhaust the heap; an `OutOfMemoryError` on the shared task executor destabilizes the whole JVM. This is reachable by the lowest-privilege principals: any authenticated customer's support-ticket attachment is uploaded through `UploadMediaUseCase` as IMAGE (`support/internal/application/AttachmentIngest.java:26`, `:59`) and rendition generation runs automatically post-commit. The byte-size checks (`UploadMediaHandler.java:41-42`) do not bound decoded size.
- **Fix:** Before full decode, read only the header via `ImageIO.createImageInputStream` + `ImageReader.getWidth/getHeight` and reject images above a pixel budget (e.g. 40 MP); keep the existing byte cap. ~30 lines, no API change.
- **Effort:** S

#### I5 [MED] JCodec parses untrusted video with no resource bounds, and `catch (Exception)` won't stop an OOM ✅ Fixed 2026-07-26 · spool removed 2026-07-30
- **Where:** `media/internal/infrastructure/JCodecVideoPosterExtractor.java:49-68`
- **Problem:** Poster extraction decodes up to 100MB of supplier-supplied video (`catalog` `AddVideoUseCase` routes supplier uploads here; admin uploads too). Crafted MP4 metadata (huge declared frame dimensions / sample tables) can drive very large allocations inside JCodec 0.2.5; the safety net at :62 catches `Exception`, so an `OutOfMemoryError` escapes to the executor thread with the JVM already starved. Each attempt also spools the full video to `java.io.tmpdir` (:51-52) — disk pressure on the system temp volume rather than the media volume.
- **Fix:** Validate container headers (dimensions, track count) before frame-grabbing and reject absurd values; consider running extraction on a dedicated single-thread executor with a try/catch on `Throwable` that logs and degrades to "no poster"; point the temp spool at a configured scratch dir alongside `media.storage.local.base-path`.
- **Effort:** M
- **2026-07-30:** the temp spool is gone entirely. `MediaStorage.openSeekable` hands the extractor a seekable view of the stored object, so JCodec fetches only the regions it needs — the container index, then the frames around the requested second. `GcsSeekableChannel` implements that over ranged GETs with a bounded LRU of 2 MB blocks, so memory is `blockSize × maxBlocks` regardless of the video's size instead of proportional to it. This mattered because the spool wrote to the media volume, which on a container is memory: a 100 MB video meant 100 MB of RAM to produce one thumbnail. The `scratch/` directory, the extractor's `@Value` coupling to the media base path, and one `RESERVED_PREFIXES` entry all disappeared with it.
