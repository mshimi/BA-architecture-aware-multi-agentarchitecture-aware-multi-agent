# catalog — Application Review: Excursion use cases
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 48 files reviewed · docs-only review, no code changed_
_Scope: `catalog/internal/application/usecases/excursion/**` (base class + 9 sub-packages: attributes, cancellation, children, classification, content, media, publication, register, transfer — 47 files) plus `catalog/internal/application/usecases/package-info.java`. Collaborators (`ExcursionReferenceValidator`, domain, web wiring, media module) were opened only to verify claims; their own findings belong to other layer reviews._

## What's already good

- **Ownership is actually enforced, uniformly.** `ExcursionUseCase.getOwnedBy` (`catalog/internal/application/usecases/excursion/ExcursionUseCase.java:46`) gives 404-semantics supplier scoping (foreign excursions are not disclosed), and every supplier-reachable edit use case takes a `requesterSupplierId` and calls it. Verified against the web layer: all supplier controllers pass `supplier.supplierId()`, none pass `null`. In a codebase where authorization is otherwise path-rule-only (CC-1), this module's use-case layer is the strongest ownership story.
- **Fail-fast ordering in registration.** `RegisterExcursionUseCase` checks the slug and validates every external reference *before* uploading media (`register/RegisterExcursionUseCase.java:55-65`, comment at 59-60 states the intent), so the common failure modes have no side effects.
- **"Validate only the slice you touch."** The classification/transfer edits reuse the granular `ExcursionReferenceValidator` methods exactly as its Javadoc promises, and `UnassignExcursionRefUseCase` deliberately skips validation for removals with a clear rationale (`classification/UnassignExcursionRefUseCase.java:12-17`).
- **Javadoc is accurate where it matters.** The "Admin-only" claims on the publication use cases match reality (they are wired only from `ExcursionPublicationAdminController`), and `UnassignExcursionRef`/`AutoUnpublish` are indeed listener-only "system actions" as documented. `@Transactional` is present on every `execute`, with `readOnly = true` on the one read (`publication/CheckPublishReadinessUseCase.java:42`).

## Findings

### Logic & correctness

#### A1 [HIGH] `Result.failure` inside `@Transactional` commits partial mutations — no rollback on the failure path ✅ Fixed 2026-07-26

> **What landed:** `ExcursionUseCase.attempt(Supplier<Result<S, ExcursionException>>)` catches the exception, marks the transaction rollback-only and returns the failure. All 45 concrete use cases now read `return attempt(() -> { ... });` — the per-class `try/catch` boilerplate (A6) is gone with it.
>
> **Signature differs from the suggestion.** The finding proposes `attempt(Supplier<S>)`, which would have forced every body to change `return Result.success(v)` into `return v` — 45 hand-edits with 45 chances to get a body wrong. Taking `Supplier<Result<...>>` made the change a uniform two-line mechanical edit per file, verified by grep (0 remaining `catch (ExcursionException)`, 45 files using `attempt`).
>
> **Bodies must throw, not return, a failure.** Two did return one — `EditExcursionTitleUseCase` and `RegisterExcursionUseCase` — and both now throw, with a comment saying why. A returned failure silently skips the rollback, which is the original bug wearing the fix as a disguise.
>
> `EditExcursionTitleUseCase` was also reordered so the slug-uniqueness check runs **before** `updateContent`, per the finding. The rollback is the safety net; not mutating before the check is the honest order.
>
> **Behavioural consequence worth knowing:** verified by test, a failing use case that owns its transaction still returns `Result.failure` with no exception, so the web contract is unchanged. But one that *joins* a caller's transaction now poisons it — a caller wrapping several use cases in one transaction gets `UnexpectedRollbackException` at commit instead of a silent partial commit. That is the intent, and it is pinned by `ExcursionEditRollbackIntegrationTest`.
- **Where:** pattern in all 45 concrete use cases; demonstrable at `catalog/internal/application/usecases/excursion/content/EditExcursionTitleUseCase.java:41-51`; also `catalog/internal/application/usecases/excursion/media/AddImageUseCase.java:41-48` and `catalog/internal/application/usecases/excursion/register/RegisterExcursionUseCase.java:69-71`
- **Problem:** Every use case catches `ExcursionException` and returns `Result.failure(ex)` from inside the transactional method. Since no exception propagates through the proxy, the transaction **commits**, flushing whatever was already mutated on the managed aggregate (dirty checking does not need `save()`). Concretely: `EditExcursionTitleUseCase` mutates the title (`excursion.updateContent(...)`, line 41) *before* the slug-uniqueness check (line 46); on `SlugAlreadyExists` it returns failure at line 47 without calling `save()` — but the derived exists-query auto-flushes the dirty entity and the commit persists the new title, while the `ContentChanged` event registered by `Excursion.recordContentChange()` (domain, `Excursion.java:421-423`) is never published because publication happens on `repository.save()`. Result: the caller is told "nothing happened", the DB has the new title, and the read-side projection silently diverges. Second instance: in `AddImageUseCase`, the media row is inserted (joins this transaction) at lines 41-47 before `updateMedia` — which can throw `MediaRejected` for a full gallery or duplicate id (`Media.java:96,99`) — so a rejected add still commits an orphaned media row + stored file. Third: in `RegisterExcursionUseCase`, `build()` (line 70) can throw (e.g. `InvalidContent` from `Title`/VO validation) after the uploads at line 69, committing media rows owned by an excursion id that was never created.
- **Fix:** Make the failure path roll back and remove the per-class boilerplate in one move: give `ExcursionUseCase` a `protected final Result<S, ExcursionException> attempt(Supplier<S> body)` that catches `ExcursionException`, calls `TransactionAspectSupport.currentTransactionStatus().setRollbackOnly()`, and returns the failure; each `execute` body becomes `return attempt(() -> { ... })`. Independently, reorder `EditExcursionTitleUseCase` to run the slug check before `updateContent`. (See A6 — the same helper eliminates the duplicated try/catch in every class.)
- **Effort:** M

#### A2 [HIGH] Type change is not rejected when the excursion already has bookings (known TODO) — and it is supplier-reachable
- **Where:** `catalog/internal/application/usecases/excursion/attributes/ChangeTypeUseCase.java:33-34`; supplier exposure at `catalog/internal/web/supplier/ExcursionAttributesSupplierController.java:78`
- **Problem:** The acknowledged TODO: switching SHARED ↔ PRIVATE changes capacity/pricing semantics for already-booked seats, and nothing guards it. This is not admin-only — a supplier can flip the type of its own live, booked excursion at any time; the aggregate happily records `ExcursionTypeChanged` and price rules cascade.
- **Fix:** Add a booking-existence check before `excursion.changeType(...)`: an SPI port (e.g. `ExcursionBookings.hasActiveBookings(excursionId)`) implemented by the fulfilment module (consistent with the codebase's SPI-port pattern for cycle-breaking), returning a new `ExcursionException.TypeChangeBlocked` failure. Until the port exists, consider restricting the endpoint to admin.
- **Effort:** L

#### A3 [MED] Load–modify–save with no optimistic locking — concurrent edits silently last-write-win ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/application/usecases/excursion/ExcursionUseCase.java:35-73` (the shared load/save plumbing); `catalog/internal/domain/excursion/Excursion.java` has no `@Version` field (verified)
- **Problem:** Admin and supplier portals edit the same aggregate through 45 use cases, each doing load → mutate → save with no version check. The wholesale `Set…` replaces (children policies, guide languages, classification, `ConfigureTransfer`) widen the window: two concurrent editors both read, both write, and one whole collection is silently lost. The JSON-column persistence makes each lost write coarse (a whole VO, not a field).
- **Fix:** Add `@Version` to `Excursion` (domain change; remember `db/create.sql` must be hand-edited per the schema workflow) and let `ObjectOptimisticLockingFailureException` surface as a 409 in the module advice. Application layer needs no change — the base class already funnels every write through `save()`.
- **Effort:** M

#### A4 [MED] Publish silently skips reference validation when the read row is absent
- **Where:** `catalog/internal/application/usecases/excursion/publication/PublishExcursionUseCase.java:51-53`; same pattern `catalog/internal/application/usecases/excursion/publication/CheckPublishReadinessUseCase.java:47-49`
- **Problem:** `excursions.byId(...).map(references::findInactiveReferences).orElseGet(List::of)` treats "no `ExcursionRow`" as "no invalid references". The aggregate was just loaded two lines earlier, so an empty row can only mean the read mapping is broken — exactly the situation in which publishing without reference validation is most dangerous. It also double-loads the excursion (aggregate via repository + full row via queries) in the same transaction.
- **Fix:** Replace the `orElseGet(List::of)` with `orElseThrow(() -> new ExcursionException.ExcursionNotFound(id))` (or an `IllegalStateException` — it is an invariant, not an input error). Better: overload `ExcursionReferenceValidator.findInactiveReferences` to accept the already-loaded aggregate and drop the second read entirely (also removes the application → queries dependency, see A7).
- **Effort:** S

#### A5 [LOW] Slug check-then-insert race surfaces as a raw 500 instead of `SlugAlreadyExists`
- **Where:** `catalog/internal/application/usecases/excursion/register/RegisterExcursionUseCase.java:55` and `catalog/internal/application/usecases/excursion/content/EditExcursionTitleUseCase.java:46`
- **Problem:** Two concurrent registrations (or re-slugs) with the same title both pass the exists check; the DB unique constraint (`Excursion.java:64`, `unique = true`) saves data integrity, but the loser gets a `DataIntegrityViolationException` — not an `ExcursionException` — which bypasses the `Result` channel and the module advice.
- **Fix:** Catch `DataIntegrityViolationException` around `save(...)` in these two use cases and map it to `Result.failure(new SlugAlreadyExists(slug))`.
- **Effort:** S

### Organization

#### A6 [MED] 45 single-method classes duplicate the same 8-line body; granularity is inconsistent between sub-packages
- **Where:** whole tree; contrast `catalog/internal/application/usecases/excursion/classification/UnassignExcursionRefUseCase.java:26-48` (5 operations consolidated behind a `RefKind` enum) with the `media` package (7 classes, 5 of which are one-line dispatches to a `MediaEdit` variant — e.g. `media/SetCoverImageUseCase.java:27-36`) and `attributes` (3 classes for one `Set<Language>` field: `AddGuideLanguageUseCase`, `RemoveGuideLanguageUseCase`, `SetGuideLanguagesUseCase`)
- **Problem:** Roughly 40 of the 45 use cases are the identical `getOwnedBy → one domain call → save → try/catch` template, differing only in the domain call. The codebase already has the consolidation answer twice: the sealed `MediaEdit`/`TransferEdit`/`ContentEdit` command hierarchies in the domain, and the `RefKind` enum in this very layer — yet the media edits get one bean per variant while ref-unassignment gets one bean for five. Every class is a separate Spring bean, a separate constructor, a separate Command record, and (per A1) a separate copy of the broken failure-path idiom.
- **Fix:** Two steps, independently valuable: (1) the `attempt(...)` helper from A1 shrinks every class to its one meaningful line; (2) merge the pure-dispatch families — one `EditMediaUseCase` taking `MediaEdit` (upload-carrying Add stays separate), one `EditGuideLanguagesUseCase`, one children-policy use case — keeping web endpoints unchanged. Do not merge use cases with real orchestration (register, publish, title/slug).
- **Effort:** M

#### A7 [LOW] Publication use cases reach into the queries layer; `CheckPublishReadiness` is a read modeled as a write-side use case
- **Where:** `catalog/internal/application/usecases/excursion/publication/PublishExcursionUseCase.java:8-9` (imports `ExcursionQueries` + uses `ExcursionRow`), `catalog/internal/application/usecases/excursion/publication/CheckPublishReadinessUseCase.java:8,24-25`
- **Problem:** The write side depends on the CQRS read side (`ExcursionQueries`/`queries/views/ExcursionRow`) only because `ExcursionReferenceValidator.findInactiveReferences` takes an `ExcursionRow`. That inverts the usual dependency direction and means a change to the read-model row shape touches the publish path. `CheckPublishReadinessUseCase` itself is a query (`readOnly = true`, no state change) living in the command tree — tolerable since it reuses `getOwnedBy` and the validator, but worth a comment or a move if a readiness *query* handler ever appears.
- **Fix:** Give the validator an aggregate-accepting overload (the `Excursion` exposes everything the row carries) and drop the `ExcursionQueries` dependency from both publication use cases; this also fixes A4's fallback.
- **Effort:** S

### Readability

#### A8 [LOW] `new ClassificationEdit(null, null, X, null, null)` — five positional-null call sites invite slot transposition
- **Where:** `catalog/internal/application/usecases/excursion/classification/SetCategoriesUseCase.java:36`, `SetTagsUseCase.java:36`, `SetInfoItemsUseCase.java:36`, `SetReviewPointsUseCase.java:36`, `SetBookingFieldsUseCase.java:37`
- **Problem:** `ClassificationEdit` is a plain 5-component record where `null` means "unchanged"; each use case fills exactly one slot positionally. `categories`, `tags`, `infoItems`, `reviewPoints` are all `Set<UUID>`, so swapping two slots compiles cleanly and silently replaces the wrong collection. The sibling `ContentEdit` already models this correctly with `ofTitle`/`ofHighlights`/… factories.
- **Fix:** Add `ClassificationEdit.ofCategories(Set<UUID>)` etc. (domain record, five one-liners) and use them at these call sites.
- **Effort:** S

#### A9 [LOW] Base class: dead `getBySlug` and malformed class Javadoc
- **Where:** `catalog/internal/application/usecases/excursion/ExcursionUseCase.java:17-21` and `:55-58`
- **Problem:** `getBySlug` has zero callers anywhere in the module (verified; the web/queries layers use `LiveExcursionQueries.getBySlug`, a different thing). The class Javadoc advertises it as core plumbing, and the `<ul>` at lines 17-21 is placed *after* the `@param` block tags, so standard Javadoc renders the list as part of `@param S`'s description rather than the class description.
- **Fix:** Delete `getBySlug` (and its mention), move the `<ul>` above the `@param` tags.
- **Effort:** S

#### A10 [LOW] Throw-then-catch-your-own-exception; two failure idioms mixed in the same methods
- **Where:** `catalog/internal/application/usecases/excursion/publication/PublishExcursionUseCase.java:49,55` (throws caught 6 lines later at 60); contrast `catalog/internal/application/usecases/excursion/register/RegisterExcursionUseCase.java:51` (throws `EnglishTitleRequired`) vs `:56` (returns `Result.failure` directly for the slug)
- **Problem:** Locally detected failures sometimes `throw` into the method's own catch and sometimes `return Result.failure(...)` directly — same file, both styles. Beyond the double-take for readers, the distinction becomes load-bearing if A1's fix marks rollback in the catch: a thrown-and-caught failure would roll back while a directly-returned one would not.
- **Fix:** Pick one idiom for locally detected failures — direct `Result.failure` when nothing has been mutated yet reads best — and reserve throw/catch for exceptions escaping domain calls. Note in `PublishExcursionUseCase` the import order glitch: `java.util.List` (line 10) sits inside the `com.example` import block.
- **Effort:** S

### Performance

#### A11 [MED] Multi-megabyte media uploads run inside the excursion DB transaction, pinning a pooled connection
- **Where:** `catalog/internal/application/usecases/excursion/register/RegisterExcursionUseCase.java:46,69` (serial uploads: cover + gallery + videos, up to 100 MB each); `catalog/internal/application/usecases/excursion/media/AddImageUseCase.java:37,41`; `AddVideoUseCase.java:34,38`
- **Problem:** `UploadMediaHandler` is deliberately **not** `@Transactional` — its Javadoc (`media/internal/application/UploadMediaHandler.java:33-36`) says storing bytes "must not pin a pooled DB connection". Nesting it inside these `@Transactional` methods defeats that design: the excursion transaction (and its Hikari connection, from a deliberately small pool per the Postgres/Testcontainers setup) stays open for the whole streaming of every file, serially. A registration with a full gallery plus videos can hold a connection for tens of seconds; a handful of concurrent registrations can exhaust the pool.
- **Fix:** The media module already ships the solution: `UploadMediaUseCase.stageAsync` takes a caller-supplied `mediaId` precisely so callers can reference media before processing completes. Switch these three use cases to stage the bytes (fast, durable, no DB) and reference the returned ids; alternatively hoist `execute`-style uploads out of the transaction (upload first, then open the tx for the aggregate write, compensating deletes on failure).
- **Effort:** M

### Security

#### A12 [MED] `null requesterSupplierId` = "skip ownership" is a bypass-by-omission API ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/application/usecases/excursion/ExcursionUseCase.java:46-52`; the convention is repeated in ~30 Command records (e.g. `content/EditExcursionShortDescriptionUseCase.java:23-25`)
- **Problem:** Admin (unscoped) and supplier (scoped) callers are distinguished only by whether a nullable `UUID` happens to be null. Nothing at the type level separates "admin caller" from "forgot to pass the supplier id", and with no method security or permission checks anywhere (CC-1) the web layer's discipline is the *only* guard: one supplier endpoint that omits the argument becomes a silent cross-tenant write. Today every supplier controller passes `supplier.supplierId()` correctly (verified — this is a hardening finding, not a live hole), but the invariant is unenforced and re-established by hand in every new endpoint.
- **Fix:** Replace the nullable UUID with a tiny sealed `Requester` type (`Requester.Admin` / `Requester.Supplier(UUID id)`) consumed by `getOwnedBy`, so an unscoped call is a visible, deliberate `Requester.Admin` at the call site and a missing scope no longer compiles to "skip the check".
- **Effort:** M

## Minor items (uncurated)

- `MEDIA_ENTITY_TYPE = "excursion"` duplicated three times: `register/RegisterExcursionUseCase.java:33`, `media/AddImageUseCase.java:23`, `media/AddVideoUseCase.java:20` — hoist one constant (natural home: the base class or a small `ExcursionMediaUploads` helper shared by the three upload paths, which also duplicate the `UploadMediaUseCase.Command` builder block).
- `register/RegisterExcursionUseCase.java:129-141` — `uploadItems` returns `null` for "none" (twice: null input and all-empty input) rather than an empty list; the null-means-default contract leaks from the builder into local helpers.
- `media/AddImageUseCase` / `AddVideoUseCase` have no idempotency story: a retried upload request creates a new media id and appends a duplicate gallery entry (the domain's "already assigned" guard only catches identical ids).
- Media-upload failures (`IllegalArgumentException` for bad MIME/size, `UncheckedIOException`) escape the `Result` channel entirely in `RegisterExcursionUseCase`/`AddImageUseCase`/`AddVideoUseCase` — the class Javadoc "any ExcursionException is returned as a failure" is technically true but the *likely* failures aren't `ExcursionException`s.
- `register/RegisterExcursionCommand.java` is a 30-component flat record; fine as a one-off web-to-domain carrier, but any new field must be threaded through three positional call sites — consider grouping (content / logistics / classification / media) if it grows again.

## Cross-cutting evidence

- **CC-1** — Ownership *is* enforced at use-case level here via `ExcursionUseCase.getOwnedBy` (`catalog/internal/application/usecases/excursion/ExcursionUseCase.java:46-52`), the codebase's strongest ad-hoc ownership pattern; publication use cases are unscoped by design and only reachable through `catalog/internal/web/admin/ExcursionPublicationAdminController.java:56-75` (path-rule gating is the sole role check). Fragility of the null-skip convention written up as A12. No concrete missing-ownership endpoint found in this scope.
- **CC-4** — Slug uniqueness (which A5's race and A1's title flow depend on) exists only as `@Column(unique = true)` under `ddl-auto` (`catalog/internal/domain/excursion/Excursion.java:64`); A3's `@Version` addition must be hand-mirrored into `db/create.sql`.
- **CC-7** — The excursion write side is comparatively well covered, but exclusively by `@SpringBootTest` integration tests (`src/test/java/com/example/demo/catalog/internal/application/ExcursionAttributeEditsIntegrationTest.java`, `ExcursionPolicyMediaEditsIntegrationTest.java`, `ExcursionEditReferencesIntegrationTest.java`, plus controller tests). No test exercises the failure path that A1 shows commits partial state.
- **CC-8** — `catalog/internal/application/usecases/package-info.java:3` still says the package is "Empty for now; the per-platform use cases will be (re)introduced" — 47 files exist under `excursion/**` alone.
- **CC-9** — Orphaned media bytes from rolled-back or failed excursion writes (A1, A11) are supposed to be reclaimed by `media/internal/application/OrphanedMediaSweeper.java`, which is gated off by default (`:37`, `media.sweepers.enabled` must be set to `true`); until enabled, every A1-style failure leaks storage permanently.

## Notes for the root summary

- Media module: `UploadMediaHandler.java:34-35` claims the row save runs "in its own short transaction" — false when invoked inside a caller's transaction (it joins it, as the catalog register path does); the media reviewer may want to correct the doc or make the save `REQUIRES_NEW`.
- Catalog domain: `ExcursionEvent.ContentChanged(id, content)` carries the whole content VO (`Excursion.java:422`) — if any `@ApplicationModuleListener` consumes it, the `event_publication.serialized_event` varchar(255) limit under `ddl-auto` is a landmine (ids-not-VOs convention).
- Catalog domain: `ClassificationEdit` would benefit from `of…` factories (A8's fix lives in the domain record).
