# catalog — Domain Review: Excursion, Live, Logs (+ module public API)
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 67 files reviewed · docs-only review, no code changed_
_Scope: `catalog/*.java` (module-root public API: `ExcursionEvent`, `CommercialsEvent`, `ExcursionCardQueries`, `BookingPricing`, `package-info`), `catalog/internal/domain/excursion/**` (48 files), `catalog/internal/domain/live/` (6), `catalog/internal/domain/logs/**` (8)_

## What's already good

- **`Publication` is a model VO** (`excursion/publication/Publication.java`): status + companion fields (rejectionNote iff REJECTED, publish audit iff PUBLISHED, unpublishReason iff UNPUBLISHED) enforced in one compact constructor, immutable transition methods delegating legality to `ExcursionStatus.canTransitionTo`. The companion-field invariant genuinely cannot be violated through the type.
- **The publish-readiness design is exemplary**: `PublishReadiness` + `PublishReadinessChecker` + `ReadinessReport` let each VO (`ExcursionContent`, `Media`, `TransferPolicy`, `ExcursionRefAssignments`) report only its own gaps while the cross-component rule (meeting point required only when `TransferPolicy.canBookWithoutTransfer()`) lives on the aggregate where both parts are visible (`Excursion.java:307-331`). `demoteIfNoLongerPublishable()` (`Excursion.java:340-354`) then makes "published ⇒ ready" a live invariant on every mutator.
- **Edit-command pattern keeps the aggregate thin**: `MediaEdit`/`TransferEdit`/`ContentEdit`/`ClassificationEdit` are sealed/partial-update commands whose mechanics live in the owning VO (`Media.apply`, `TransferPolicy.apply` returning `TransferChanges` for the aggregate to map to events). The 677-line `Excursion` is mostly delegation + event registration, not logic.
- **Value-object rigor**: `Slug` distinguishes derive (`from`) vs reconstitute (`of`) and guarantees canonical form; `CancellationPolicy`/`ChildrenPolicy` enforce ordering/monotonicity/non-overlap in the *canonical constructor* so the invariants also hold on JSON reload; `MediaItem`, `AreaTransfer` and `BookingFieldAssignment` each document *why* they are plain records rather than `@Embeddable` (the Hibernate structured-JSON trap).
- **`CommercialExcursion` is a clean dependency inversion**: the commercials subdomain sees only a narrow read interface implemented by `Excursion`, so it can never mutate the aggregate; the module-root ports (`BookingPricing`, `ExcursionCardQueries`) likewise own their value types so callers never touch internals.
- **Catalog is one of the few modules with real domain unit tests**: `ExcursionDomainTest`, `PublishReadinessTest`, `ExcursionContentLanguagesTest` are plain JUnit (no Spring/DB) and mirror the Go reference tests.

## Findings

### Logic & correctness

#### D1 [HIGH] Cover/gallery aliasing in `Media` can delete a file the gallery still references ✅ Fixed 2026-07-26

> **What landed — both options the finding offered, because they guard different things.**
>
> *(a) One ownership rule:* an id is either the cover or a gallery item, never both. `assignImageAsCover` now removes the incoming id from the gallery and demotes the outgoing cover into it; `unassignImage` clears whichever roles the id holds.
>
> *(b) Reference-counted deletion:* `apply` reports an id for file deletion only once `stillReferenced` says nothing in the VO — cover, gallery or videos — points at it. With (a) in force this is normally redundant, which is exactly why it is worth keeping: **rows persisted before the rule existed can still be aliased**, and (b) is what stops those deleting a file the gallery displays.
>
> Also fixed in passing, since it is the same method: the demotion no longer bypasses the gallery invariants (D2). It respects `MAX_IMAGES`, and re-assigning the current cover is now a no-op instead of demoting it into the gallery alongside itself. **Trade-off recorded:** when the gallery is full the outgoing cover is left unreferenced rather than rejecting the cover change — its file is not deleted (nothing reports it), so it stays recoverable, and a routine admin action on a full gallery keeps working.
>
> Six unit tests over the overlap paths, including the legacy-aliased state constructed directly because the edit API can no longer produce it.
- **Where:** `catalog/internal/domain/excursion/media/Media.java:107-130` (with `Excursion.java:400-406`)
- **Problem:** `assignImageAsCover` does not remove the new cover from the gallery, so one `mediaId` can be both `coverImageId` and a gallery item (e.g. `AssignImage(A)` then `AssignImageAsCover(A)`). `unassignImage` then special-cases the cover: it clears `coverImageId` and returns *without* touching the gallery — but `apply` (line 81) still yields the id, so `Excursion.updateMedia` registers `MediaEvent.DeleteRequested` and the underlying file is deleted while `images` still references it. Result: a live gallery entry pointing at a deleted media file.
- **Fix:** decide one ownership rule and enforce it in `Media`: either (a) setting a cover removes that id from the gallery, and unassigning the cover also removes any gallery occurrence before reporting the id for deletion, or (b) only report the id for deletion when it is referenced nowhere else in the VO (`coverImageId` + `images` + `videos`). Add unit tests for the cover↔gallery overlap paths.
- **Effort:** M

#### D2 [MED] Cover demotion bypasses the gallery invariants (duplicates, MAX_IMAGES) ✅ Fixed 2026-07-26
- **Where:** `catalog/internal/domain/excursion/media/Media.java:110-112`
- **Problem:** When a cover already exists, `assignImageAsCover` pushes the old cover into the gallery via a raw `images.add(new MediaItem(coverImageId, 0))` — skipping the duplicate check and the `MAX_IMAGES` cap that `assignImage` (lines 94-102) enforces. A full 15-image gallery grows to 16, and if the old cover id is already in the gallery at another priority the set happily holds the same `mediaId` twice (MediaItem equality is the (id, priority) pair). It also lands at priority 0, colliding with the existing priority-0 item.
- **Fix:** route the demotion through `assignImage(coverImageId, …)` (tolerating "already present" as a no-op) or explicitly check `containsMedia`/`MAX_IMAGES` first; pick a priority (`images.size()`) that appends instead of colliding.
- **Effort:** S

#### D3 [MED] The one-LIVE-row invariant has no database guard, contrary to its own Javadoc ✅ Fixed 2026-07-26
- **Where:** `catalog/internal/domain/live/LiveExcursion.java:30-33`
- **Problem:** The class doc states "The one-LIVE rule is enforced by the application; a partial unique index on `(excursion_id) WHERE state = 'LIVE'` is the intended database guard" — but no such index exists: `src/main/resources/schema.sql:39-40` creates only the GIN index on `sellable_dates`, and `db/create.sql` has none either. Two concurrent go-live paths (or a redelivered event racing a recompute) can insert two LIVE rows; `LiveExcursionRepository.findLive` would then be nondeterministic. (Schema-management context: CC-4.)
- **Fix:** add `CREATE UNIQUE INDEX IF NOT EXISTS uq_live_excursions_one_live ON live_excursions (excursion_id) WHERE state = 'LIVE';` to `schema.sql` (same stub-table pattern as the existing block) and hand-add it to `db/create.sql`.
- **Effort:** S

#### D4 [MED] `Excursion.publish()` does not enforce the readiness checklist the aggregate itself owns
- **Where:** `catalog/internal/domain/excursion/Excursion.java:264-268` (vs. `Excursion.java:340-354`)
- **Problem:** The domain auto-demotes a published excursion the moment an edit drops it below the checklist (`demoteIfNoLongerPublishable`), but the inverse gate is absent: `publish()` performs only the status transition. The structural checklist is applied solely by the application layer (`internal/application/usecases/excursion/publication/PublishExcursionUseCase.java:47`); any second caller of `publish(...)` — a future admin set-status endpoint, a listener, a test — can put an unready excursion live, which the very next edit then demotes. The invariant "published ⇒ ready" is enforced on one write path but not the other, in different layers.
- **Fix:** have `publish(String publishedBy)` run `readinessReport()` and throw the already-existing `ExcursionException.NotReadyForPublication` when `missing()` is non-empty. Reference validation (needs other modules) and the future price-rule gate legitimately stay app-side — the comment block at `Excursion.java:252-254` already says so and would then be exactly true.
- **Effort:** S

#### D5 [MED] `PaxRange` / `ChildAdmission` are write-only — party-size and child-age constraints are never enforced anywhere
- **Where:** `catalog/internal/domain/excursion/Excursion.java:164,177`; `catalog/internal/domain/commercials/CommercialExcursion.java:25-88`
- **Problem:** The aggregate stores `paxRange`, `childAdmission` (and `duration`) and validates their *shape*, but exposes no reader for any of them: `PaxRange.covers(int)` and `ChildAdmission.childrenAllowed()/minAge` have zero callers on the quote/booking path, and `CommercialExcursion` — the read surface the quoting side works against — omits them entirely. A party of 12 quotes cleanly against a `maxPax = 8` excursion; children quote against a `childrenAllowed = false` one (they just get adult pricing when no age band matches). The constraints exist only as data returned to admin/supplier screens.
- **Fix:** add `paxRange()` and `childAdmission()` to `CommercialExcursion` (implemented on `Excursion`), and have the quote assembly reject requests violating them (new `BookingPricing.Failure` values, e.g. `PARTY_TOO_LARGE` / `CHILDREN_NOT_ALLOWED`). Coordinate with the commercials/application reviewers — the enforcement point is theirs, the missing surface is domain-side.
- **Effort:** M

#### D6 [LOW] A no-op `ContentEdit` still emits `ContentChanged` and appends a history version
- **Where:** `catalog/internal/domain/excursion/Excursion.java:415-424`; `catalog/internal/domain/excursion/content/ExcursionContent.java:80-103`
- **Problem:** `ExcursionContent.apply` returns `content.withComputedLanguages()` (a fresh copy) even when every edit field is `null` or the values are identical, and `updateContent` unconditionally registers `ContentChanged` — unlike `changeType`, which no-ops on equality. Every repeated PUT of the same content produces a spurious event, an event_publication row, and a new `ExcursionContentLogEntry` version.
- **Fix:** compare the resulting content with the current one (the parts are records/`equals`-capable) and skip `recordContentChange()` when unchanged.
- **Effort:** S

#### D7 [LOW] `setChildrenPolicies` mutates and registers events before its validation can fail
- **Where:** `catalog/internal/domain/excursion/Excursion.java:662-671`
- **Problem:** The method clears the list and registers `ChildrenPolicyUnassigned` for every previous policy *before* re-adding the new ones; `addChildrenPolicy` may then throw `ChildrenPolicyUsageConflict` mid-loop, leaving the in-memory aggregate half-replaced with unassign (and possibly some assign) events already registered. Safe today only because the surrounding `@Transactional` use case lets the exception propagate so `save` never runs — a caller that catches the domain exception and later saves would persist the phantom state and publish the phantom events.
- **Fix:** validate the incoming set for role conflicts (one EXCURSION-covering, one TRANSFER-covering) before touching state, then apply.
- **Effort:** S

#### D8 [LOW] `ContentEdit` has no "clear" semantics — an optional content part can never be removed
- **Where:** `catalog/internal/domain/excursion/content/ContentEdit.java:7-8`; `ExcursionContent.java:92-95`
- **Problem:** `null` means "leave unchanged", so once a meeting point is set it can never be returned to absent: replacing it requires non-null descriptions *and* `MeetingPoint.of` requires a non-blank address. Short/long descriptions can at least be emptied via an empty `Translated` (blank values are dropped), but the meeting point — the one part whose *absence* is a meaningful state (readiness only requires it conditionally) — is permanent.
- **Fix:** add an explicit clear signal (e.g. a sentinel empty `Translated` mapping to "remove", or a dedicated `clearMeetingPoint` flag on `ContentEdit`) and let `apply` null the part out.
- **Effort:** S

#### D9 [LOW] `ChildrenPolicy` reload rejects unsorted-but-valid bands with a misleading error
- **Where:** `catalog/internal/domain/excursion/children/ChildrenPolicy.java:36-42`
- **Problem:** The canonical constructor's overlap check assumes age-ascending order but never sorts: bands `[5-8, 0-4]` (non-overlapping, just out of order) throw "age bands must not overlap". `create` sorts, and JSON reload preserves the stored order, so this only bites a hand-built or reordered document — but when it does, the message points at the wrong problem.
- **Fix:** either sort defensively in the canonical constructor or split the check into "must be age-ascending" and "must not overlap" with distinct messages.
- **Effort:** S

### Organization

#### D10 [LOW] Verdict on the 677-line `Excursion`: keep it — but collapse the copy-pasted `unassign*` block
- **Where:** `catalog/internal/domain/excursion/Excursion.java:520-548`
- **Problem:** The class does not need decomposing: state is already factored into eight sub-package VOs and the aggregate is thin coordination (mutator → VO mechanics → event → `touch()` → demote-check), with clear banner-sectioned grouping. The one genuine bulk is five structurally identical `unassignCategory/Tag/InfoItem/ReviewPoint/BookingField` methods (each: delegate, `touch()`, `demoteIfNoLongerPublishable()`), which exist only for the reconcile-on-deactivation listeners.
- **Fix:** replace the five with a single `unassignRef(RefKind kind, UUID id)` (enum-dispatched into `ExcursionRefAssignments`) or accept the duplication consciously — either way, do not split the class; splitting would scatter the event registration and the demote rule.
- **Effort:** S

#### D11 [LOW] `ExcursionContent` uses Lombok beyond the house rule
- **Where:** `catalog/internal/domain/excursion/content/ExcursionContent.java:34-37`
- **Problem:** The domain-layer convention is "only `@NoArgsConstructor(access = PROTECTED)`"; this class adds `@Builder(toBuilder = true)`, `@With(AccessLevel.PACKAGE)` and `@AllArgsConstructor(PRIVATE)`. It is the single domain class in the reviewed scope that deviates, and the generated package-private withers/builder make the actual mutation surface invisible in the source (`withTitle`, `withContentLanguages` etc. appear nowhere as code).
- **Fix:** hand-write the five `withX` copy methods and a small private all-args constructor (a record-like ~30 lines), or explicitly document this class as the sanctioned exception in its Javadoc.
- **Effort:** S

#### D12 [LOW] Dead code: `ContentBuilder` and `MediaBuilder` have no callers
- **Where:** `catalog/internal/domain/excursion/content/ContentBuilder.java:12`; `catalog/internal/domain/excursion/media/MediaBuilder.java:12`
- **Problem:** Nothing outside their own files references either class (verified by search; the `ExcursionContentBuilder` hits are Lombok's generated builder, not `ContentBuilder`). `ExcursionBuilder.build()` assembles content directly via `ExcursionContent.apply(null, new ContentEdit(...))` (line 339) and media via `new Media(null, null, null)` + `updateMedia` (lines 363-382).
- **Fix:** delete both, or wire `ExcursionBuilder` through them if the indirection is wanted; unused public builders invite drift from the real construction paths.
- **Effort:** S

#### D13 [LOW] Log-entry aggregates expose inconsistent read surfaces
- **Where:** `catalog/internal/domain/logs/childrenpolicies/ChildrenPolicyLogEntry.java:106-138`; `catalog/internal/domain/logs/cancellations/CancellationPolicyLogEntry.java:105-137` (vs. `logs/areatransfers/AreaTransferLogEntry.java`, `logs/content/ExcursionContentLogEntry.java`)
- **Problem:** Two of the four log entities carry a full block of public accessors "(for tests / any future read model)"; the other two — structurally identical siblings — have none. Same concept, two shapes.
- **Fix:** pick one convention (accessor-free until a read model needs them matches the rest of the domain) and align all four.
- **Effort:** S

### Readability

#### D14 [LOW] `ExcursionBuilder` Javadoc links methods that no longer exist on `Excursion`
- **Where:** `catalog/internal/domain/excursion/ExcursionBuilder.java:64-73,160-163,170,176,182,420-423`
- **Problem:** Field and method docs reference `{@link Excursion#assignAreaTransfer}`, `{@link Excursion#assignImage}`, `{@link Excursion#assignVideo}`, `{@link Excursion#assignImageAsCover}` — all removed when the aggregate moved to the `updateTransfer(TransferEdit)` / `updateMedia(MediaEdit)` entry points. These are broken `@link`s (javadoc build warnings) and describe a construction flow that no longer exists. The stray file-top comment at line 27 ("New optional attributes … live in this package.") is also leftover.
- **Fix:** re-point the docs at `Excursion#updateTransfer`/`Excursion#updateMedia` (and the corresponding edit records); drop the stray comment.
- **Effort:** S

#### D15 [LOW] `ExcursionStatus` documents an admin override and a REJECTED→DRAFT edge that have no code path
- **Where:** `catalog/internal/domain/excursion/publication/ExcursionStatus.java:18-20,58`
- **Problem:** The Javadoc says 'an admin override ("set status") may force any target and bypasses `canTransitionTo`' — no such API exists anywhere in the module (verified: `canTransitionTo` is called only from `Publication.requireTransition`). And `ALLOWED` declares `REJECTED → DRAFT`, but `Publication` has no transition method producing DRAFT (only `initial()`), and editing a REJECTED excursion does not touch its status — so the declared edge, and the diagram's "(edit / resubmit) → DRAFT", are unreachable.
- **Fix:** delete the admin-override sentence and either remove `DRAFT` from REJECTED's allowed set or add the `Publication.backToDraft()` transition the diagram promises.
- **Effort:** S

#### D16 [LOW] `ExcursionContent` claims "no accessors" while exposing six public ones
- **Where:** `catalog/internal/domain/excursion/content/ExcursionContent.java:29-30,142,144-166`
- **Problem:** The class doc says "All attributes are private with no accessors", and the section banner at line 142 says "Read accessors (package-private…)" — but `title()` through `itinerary()` are `public` (used by web/query mappers). Two contradictions in one file.
- **Fix:** update both comments to state the real surface (public read accessors for projection; `contentLanguages()` package-private).
- **Effort:** S

#### D17 [LOW] `LiveExcursion` "being built step by step" paragraph describes a state long past
- **Where:** `catalog/internal/domain/live/LiveExcursion.java:34-37`
- **Problem:** "For now this holds only the aggregate's identity and its `State`; the projected fields (title, cheapest price, availability, …) … are added back incrementally" — the class now carries slug, type, transfer requirement, `FromPrice` + base-currency sort key, `SocialProof` and `sellableDates`. (Notably the *title* mentioned there was in fact never added.) Same module-wide stale-docs pattern as CC-8.
- **Fix:** replace the paragraph with the actual field inventory, or delete it.
- **Effort:** S

#### D18 [LOW] `AreaTransfer` promises an id that "survives edits" — every edit path replaces it
- **Where:** `catalog/internal/domain/excursion/transfer/AreaTransfer.java:12-14` (vs. `TransferPolicy.java:79,111-127`)
- **Problem:** The doc sells `id` as "a stable identity (distinct from `areaId`) that survives edits so callers can address a specific rule", but there is no in-place edit: `TransferEdit.AssignArea` for an existing area builds a fresh rule via `AreaTransfer.create` (new random id), and `Configure` unassigns all rules and re-creates them. The id is stable only for the history log's snapshot/deactivate pairing — which is real, but the opposite of what the sentence claims.
- **Fix:** reword to "a stable identity for the rule *version* — replaced (fresh id) whenever the rule is edited, so the history log can pair each snapshot with its removal".
- **Effort:** S

#### D19 [LOW] `Slug` factories document `@throws IllegalArgumentException` but throw `ExcursionException.InvalidSlug`
- **Where:** `catalog/internal/domain/excursion/Slug.java:41,51`
- **Problem:** Both `of` and `from` declare `@throws IllegalArgumentException`; the compact constructor and `from` actually throw `ExcursionException.InvalidSlug`, which extends `ExcursionException extends RuntimeException` — not `IllegalArgumentException`. A caller catching per the Javadoc misses the exception.
- **Fix:** change both tags to `@throws ExcursionException.InvalidSlug`.
- **Effort:** S

## Change log — per-excursion display order (2026-08-17)

`ExcursionRefAssignments` gained three JSONB lists — `categoryOrder`, `infoItemOrder`, `reviewPointOrder` — the
excursion's OWN arrangement of its assigned refs. The id sets carry no order (they arrive as hash sets, so
"insertion order" never meant anything); an arrangement is a permutation of exactly the assigned ids
(`requirePermutation` → `ExcursionException.InvalidReorder`, 422), for the info block ONE flat list over shared
info-item ids AND custom line ids. Empty (or NULL on a pre-feature row — every reader goes through a materialising
accessor) = follow the reference lists' global order. Pruning: `unassign*` / `removeCustomInfoItem` drop the id;
a wholesale `set*` keeps the intersection. A newly assigned id is NOT written into a standing arrangement (the read
side prints it after the arranged ones, in global order, until the next `PUT …/order` absorbs it).
`Excursion.reorder{Categories,InfoItems,ReviewPoints}` / `reset…Order` are state-only (`touch()`); one save = one
`@Version` bump. Read rule: `internal/queries/views/RefOrdering` (arrangement first, then global rank → slug → id;
info block: kind → shared before custom → rank / authoring index) — used by both view mappers and by
`ExcursionReviewFactsHandler`, whose `Facts.reviewPointIds` is now a `List` in that order.

## Minor items (uncurated)

- `Title.java:16,42` — stray space inside the record headers (`record Title( Translated<Value> text)`, `record Value( String value)`); `Media.java:108-110` — `if(` without space and a single-line unbraced throw, off-house-style.
- `ExcursionContentLogEntry.java:25` says the snapshot "lands in the same six JSON(B) columns" — it is seven (`content_languages` included, see the `@AttributeOverrides` right below).
- `CompletedLanguages.java:9-10` says the set is "never stored independently" — `ExcursionContent.contentLanguages` is exactly this set denormalized into its own column.
- `ExcursionStatus.java:10`, `Title.java:13`, `ShortDescription.java:13`, `MeetingPoint.java:13` (and siblings) — `{@link Excursion}` without an import resolves nowhere; use the fully-qualified form as `ExcursionContentLogEntry` does.
- `TransferPolicy.java:60-61` — Javadoc points at the private `assignArea`; the public path is `apply(TransferEdit, Currency)`.
- `TransferPolicy.areaTransfers()` (`TransferPolicy.java:155-157`) returns the live internal `Set` publicly; `Excursion.areaTransfers()` copies, but direct callers of the VO get mutable internals. Same for `Media.images()/videos()` (package-private, lower risk).
- `MediaItem` accepts negative priorities; `reorderImage`/`assignImage` allow duplicate priorities (ordering then ambiguous but stable by insertion).
- `Excursion.setCancellationPolicy` re-setting a policy with the *same* id emits `Unassigned(id)` + `Assigned(id)`; the history log keyed by policy id then merge-overwrites its own row (fresh `createdAt`, cleared `deactivatedAt`). Safe while callers always mint fresh ids via `CancellationPolicy.create` — worth an assertion or a doc note.
- `LiveExcursion.refresh` (`LiveExcursion.java:150-154`) does not guard against being called on a REMOVED row; correctness rests on repositories only handing out rows via `findLive`.
- `Highlights.getLanguages()` / `Itinerary.getLanguages()` return *all* languages for an empty list ("vacuously covers all") — both call sites remember to guard with `isEmpty()`, but the convention is a footgun for the next caller.

## Cross-cutting items affecting this module

- **CC-1** — The domain's only ownership hook is `Excursion.supplierId()` (`catalog/internal/domain/excursion/Excursion.java:446-449`), consumed ad hoc by the application layer's `getOwnedBy` pattern (e.g. `internal/application/usecases/excursion/publication/CheckPublishReadinessUseCase.java:46`); nothing in the domain or repository restricts loads by supplier. No missing check found *in this scope* — the endpoints are the web reviewers' call.
- **CC-4** — Three schema-sensitive spots in this scope: (1) the snapshot-carrying public events (`ExcursionEvent.ContentChanged:93-98`, `AreaTransferAssigned:62-67`, `CancellationPolicyAssigned:153-158`, `ChildrenPolicyAssigned:168-173`) are consumed by `@ApplicationModuleListener`s (`internal/application/listeners/logs/*`), so they serialize into `event_publication.serialized_event` — which is `varchar(255)` in `db/create.sql:17` and only widened to `text` by the dev-only `src/main/resources/schema.sql:7-8`; a non-dev bootstrap without that ALTER aborts every content/policy edit transaction. (2) The `LiveExcursion` one-LIVE partial unique index is documented but nonexistent (finding D3). (3) `Slug` uniqueness rests on the ddl-auto `unique = true` attribute (`Excursion.java:64`) plus repository pre-checks (`ExcursionRepository.existsBySlugAndIdNot`).
- **CC-7** — Counter-evidence for this module: the excursion domain has genuine no-Spring unit tests (`src/test/java/com/example/demo/catalog/internal/domain/excursion/ExcursionDomainTest.java`, `publication/PublishReadinessTest.java`, `content/ExcursionContentLanguagesTest.java`) alongside the `@SpringBootTest`-style listener/persistence tests. The media cover/gallery paths (D1/D2) have no coverage.
- **CC-8** — The module `package-info.java:14-17` still lists as "still to come" the commercials subdomain, the read queries and the admin pages — all of which exist (`internal/domain/commercials/**`, `ExcursionCardQueries`, `internal/web/admin/**`); it also predates `BookingPricing`/`CommercialsEvent`, which it never mentions.
- **CC-9** — The social-proof placeholder lives here: `catalog/internal/domain/live/SocialProof.java:12-15` (curated "fake" vs "real" figures; "Real figures stay zero (rating null) until the booking/review modules feed them"), embedded at `LiveExcursion.java:91-101`.

## Notes for the root summary

- The event-payload mitigation for the whole application (Modulith `serialized_event` → `text`) lives only in the dev-profile `schema.sql`; any non-dev bootstrap silently regresses to `varchar(255)` and breaks every snapshot-carrying event, catalog's included — a global schema-management gap, not a catalog one.
- Party-size / child-admission enforcement (D5) needs a decision that spans catalog's commercials quoting and booking's add-to-cart; flagging for the commercials/application reviewers so the `Failure` enum extension is coordinated.
