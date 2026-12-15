# transferref — Module Improvement Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 29 files reviewed (module) + 3 consumer files skimmed · docs-only review, no code changed_
_Scope: `transferref/**` (root API + internal/{domain, application, infrastructure, queries, web}); tests: `src/test/java/com/example/demo/transferref` (empty — `.gitkeep` only)_

## Purpose

Admin-curated **transfer reference data** — the transfers counterpart to `excursionref`. Two small UUID-keyed aggregates: `Vehicle` (make/model/category/image, active flag) and `TransferExtra` (translated title/description, physical dimensions, pax value, active flag). Admins manage both under `/api/admin/vehicles` and `/api/admin/transfer-extras`; suppliers get a read-only, active-only vehicle list under `/api/supplier/vehicles`. The `transfers` module is the consumer: it reads through its `TransferRefGateway` anti-corruption class and listens to `TransferRefEvent.VehicleStateChanged` to cascade deactivation onto supplier vehicles.

## Current-state map

```
transferref/
  (root, public API)      VehicleUseCase, TransferExtraUseCase       — write ports (root-interface style)
                          TransferRefQueries + TransferRefSearch     — single read port + criteria records
                          VehicleView (sealed Admin/Supplier), TransferExtraView, VehicleCategory
                          TransferRefEvent (sealed, 2 events/aggregate), TransferRefException (sealed)
  internal/domain/        vehicle/  Vehicle + VehicleRepository port (no accessors — read side projects)
                          transferextra/ TransferExtra + TransferExtraContent (JSON columns) + Dimensions + port
  internal/application/   VehicleHandler, TransferExtraHandler (@UseCase, package-private, @Transactional)
                          VehicleImages (media upload + async delete-request)
  internal/infrastructure/ 2× package-private JpaRepository + @Repository adapter pairs
  internal/queries/       TransferRefQueriesHandler (@Queries): vehicles via JPQL constructor projections +
                          DB paging; extras loaded whole + filtered/sorted/sliced in memory (accepted pattern)
  internal/web/           VehicleAdminController, TransferExtraAdminController (per-controller handlers +
                          ErrorResponse), VehicleSupplierController (no handlers). No module advice.
```

Tables `transfer_vehicles` / `transfer_extras` (create.sql:64,67 — jsonb title/description, no unique constraints). **Zero tests.**

> **Update 2026-07-26** — a third aggregate, `TransferReviewPoint`, shipped (`docs/tasks/plans/TransferReviewPoints.md`) and moved three of these:
> **CC-7** is no longer "zero tests" — the module now has four test classes (`RouteRuleTest`, `TransferReviewPointTest`, `TransferRefModuleIntegrationTest`, `TransferRefAdminControllerTest`), covering the JPQL constructor projection, the in-memory filter/sort/slice path and the PATCH semantics; the vehicle/extra surfaces and the supplier active-forcing rule are still untested.
> **F1** is fixed *for the new aggregate only* — `TransferReviewPointUseCase` has a single `update` covering the active flag, so a PATCH is one call in one transaction and no field group can half-apply. The vehicle / extra controllers still carry the defect; the review point is the shape to copy when fixing them.
> **F2** is addressed for the new table only: `transfer_review_points.slug` is unique (derived from the English label), and a clash is a 409.
> **CC-8** is fixed — the root `package-info.java` now describes all three aggregates.

## Top priorities

_Status 2026-08-04: F1–F6 fixed (F1/F2/F3 with integration tests). Open: the remaining CC-7 gaps (supplier active-forcing and pageable clamping are still untested) and F7 (read cache — deliberately deferred until traffic warrants it)._

1. **CC-7 / thin tests** — partially closed 2026-08-04: `TransferRefModuleIntegrationTest` now covers the vehicle/extra write surfaces (uniqueness, atomic PATCH with half-group rejection, the pax guard). Still untested: supplier active-forcing and the vehicle `pageable` clamping.
2. ✅ **F1 [MED]** The vehicle / extra PATCH endpoints silently ignore partial input and run multi-field updates as separate non-atomic transactions — fixed only for review points.
3. ✅ **F2 [MED]** No uniqueness on vehicles/extras — duplicates pollute the supplier pick lists that transfers are built from.
4. ✅ **CC-2** — consolidate the two copies of `ErrorResponse` + three duplicated handlers into a module `@RestControllerAdvice` (the supplier controller currently has none at all). _(Closed earlier by `TransferRefExceptionAdvice`.)_

## What's already good

- **Textbook module shape**: root-interface + internal handler style, package-private controllers/repos/adapters, plain-interface domain ports, sealed views/events/exceptions — the closest match to the documented conventions among the small modules. `VehicleView` sealed into `Admin`/`Supplier` audience projections is a nice touch.
- **Reference lifecycle is solved by design, not by guards**: aggregates are never deleted, only deactivated (`Vehicle.java:92-104`), and the consumer side reconciles — `transfers/internal/application/listeners/TransfersVehicleDeactivationListener.java:30-39` re-reads the vehicle on every `VehicleStateChanged` and cascades deactivation to supplier vehicles. "Deletion while transfers reference it" cannot happen.
- **Supplier surface hardened twice**: the controller passes `active=TRUE` (`VehicleSupplierController.java:41-42`) *and* the queries handler forces it regardless (`TransferRefQueriesHandler.java:44-46`); inactive/unknown detail ids are 404, never disclosed (`VehicleReadRepository.java:42-43`).
- **CC-3 mitigated locally**: page size is clamped to 1..100 in the reader (`TransferRefQueriesHandler.java:108-114, 128-134`) even though the web params carry no `@Max`.
- **Clean media ownership flow**: mutators return the displaced image id and the handler publishes `MediaEvent.DeleteRequested` after save (`Vehicle.java:77-90`, `VehicleHandler.java:60-74`) — no synchronous cross-module delete.

## Findings

### Logic & correctness

#### ✅ F1 [MED] PATCH partial updates: silent no-ops and non-atomic multi-command execution

> **Fixed 2026-08-04** — both aggregates now follow the review-point shape: `VehicleUseCase.update` / `TransferExtraUseCase.update` cover a whole PATCH in one call and one transaction (the granular `rename`/`changeState`/`updateContent`/`updateSpecs` methods were removed); a half-supplied make/model or spec group is rejected with 400 in the handler. The PATCH controllers and the Excel importer both use the single call. Integration-tested including atomicity of the rejection.
- **Where:** `transferref/internal/web/VehicleAdminController.java:73-82`; `transferref/internal/web/TransferExtraAdminController.java:74-88`
- **Problem:** Two defects in the same shape. (1) Silent no-op: `PATCH /vehicles/{id}` with only `make` (no `model`) returns 204 having changed nothing (`request.make() != null && request.model() != null`); same for extras when any one of length/width/height/paxValue is missing (`:79-80`) — a partial-specs PATCH is dropped without an error. (2) Non-atomic: rename → changeState (and content → specs → state) are separate use-case calls, each its own `@Transactional`; if the second throws (e.g. `VehicleNotFound` after a concurrent change, or a validation error), the first is already committed while the client sees an error status.
- **Fix:** Reject half-supplied field groups with 400 ("make and model must be provided together"; "length/width/height/paxValue must be provided together"), and either add a single `update(...)` use-case method executing all requested changes in one transaction or wrap the controller composition in one transactional application call.
- **Effort:** S

#### ✅ F2 [MED] No uniqueness on reference data — duplicate vehicles and extras are freely creatable

> **Fixed 2026-08-04** — application pre-checks (`existsDuplicate`/`existsDuplicateOfOther` on vehicles across `lower(make), lower(model), category`; native `title->>'ENGLISH'` probes on extras) raise the new `DuplicateVehicle`/`DuplicateTransferExtra` → 409, on create and rename. Migration `V5` adds the DB backstop as partial unique indexes (`WHERE active`) after deactivating pre-existing duplicates (rows are never deleted — supplier vehicles reference them); the advice maps the race-loser's constraint violation to the same 409.
- **Where:** `transferref/internal/domain/vehicle/Vehicle.java:55-64` (register, no dedup check); `transferref/internal/domain/vehicle/VehicleRepository.java:7-12` (port has no existence query); `src/main/resources/db/create.sql:67` (`transfer_vehicles` — no unique constraint); same for extras (`TransferExtra.java:47-57`, `create.sql:64`)
- **Problem:** Creating "Toyota Corolla / SEDAN" twice yields two ids; both appear in the supplier pick list and in transfers' gateway lookups, and once supplier vehicles reference both, merging them is manual data surgery. Reference data whose whole job is standardization has no standardizing invariant — neither in the domain, nor the handler, nor the DB.
- **Fix:** Unique index on `lower(make), lower(model), category` for `transfer_vehicles` (hand-edit `db/create.sql`), plus a port method `existsByMakeModelCategory` checked in `VehicleHandler.create/rename` for a friendly 409. Extras: uniqueness on the English title is a reasonable proxy.
- **Effort:** M

#### ✅ F3 [LOW] `paxValue` and dimensions validated only at the web edge; interface command annotations are unenforced and drift from the web ones

> **Fixed 2026-08-04** — `TransferExtra.register`/`updateSpecs` guard `paxValue >= 0` (mirroring `Dimensions.of`), closing the Excel-importer bypass; the use-case record annotations now mirror the web ones (`REQUIRED` language scope, `@PositiveOrZero`), documented as documentation-for-non-web-callers with the hard guard in the domain.
- **Where:** `transferref/TransferExtraUseCase.java:28-35` (`Create` has no `@PositiveOrZero` on the doubles; `@RequiredLanguages` defaults to scope `WEB` — `shared/domain/i18n/RequiredLanguages.java:54`) vs `transferref/internal/web/TransferExtraAdminController.java:107-114` (`@PositiveOrZero` + `@RequiredLanguages(scope = LanguageScope.REQUIRED)`); domain accepts any `paxValue`: `transferref/internal/domain/transferextra/TransferExtra.java:47-57, 66-70` (only `Dimensions.of` guards ≥ 0, `Dimensions.java:26-39`)
- **Problem:** The use-case records carry constraint annotations, but no `@Validated` method validation exists, so they are documentation-only — and they document *different* rules than the web request records (WEB vs REQUIRED language scope, no numeric bounds). A future non-web caller (import job, another module) can persist a negative `paxValue`, which transfers consume as a pax-weight.
- **Fix:** Guard `paxValue >= 0` in `TransferExtra.register/updateSpecs` (mirroring `Dimensions.of`), and align the interface annotations with the web ones (or strip them and state the web layer validates).
- **Effort:** S

#### ✅ F4 [LOW] Image upload inside the write transaction — storage file orphaned if the transaction rolls back

> **Fixed 2026-08-04** — `VehicleImages.upload` registers a `TransactionSynchronization`: on rollback the just-uploaded media id is delete-requested from a fresh `REQUIRES_NEW` transaction (same compensation shape as the supplier module's logo flow).
- **Where:** `transferref/internal/application/VehicleHandler.java:27-36` (upload before `save` in `create`), `:58-65` (`setImage`: upload, save, then delete-request); upload call `transferref/internal/application/VehicleImages.java:33-41`
- **Problem:** `UploadMediaUseCase` writes the binary to storage inside the caller's transaction; if `vehicles.save` then fails (or any later step throws), the media DB row rolls back with the transaction but the stored file remains — and the media sweepers that would collect it are disabled by default (CC-9). Low frequency, unbounded accumulation.
- **Fix:** Upload after the aggregate mutation is known to be valid but tolerate the residue: enable the sweeper, or record the media id first and attach it in a second step (the admin UI already supports the separate `POST /{id}/image` flow — consider dropping in-create upload entirely, see F5).
- **Effort:** S

### Organization

#### ✅ F5 [LOW] `VehicleUseCase.Create.image` is dead from the only caller — the admin create endpoint always passes `null`

> **Fixed 2026-08-04** — `image` removed from `Create` (images attach via the existing `POST /{id}/image` flow), which also drops the servlet-layer `MultipartFile` from the create command.
- **Where:** `transferref/VehicleUseCase.java:19-20, 34-35` (image documented + supported); `transferref/internal/web/VehicleAdminController.java:66-70` (`create(...)` passes `null`); handling branch `transferref/internal/application/VehicleHandler.java:31-33`
- **Problem:** The create-with-image path (Javadoc'd on the interface, implemented in the handler) is unreachable from the web layer — the JSON create endpoint cannot carry a `MultipartFile`, and no multipart create mapping exists. Untested dead capability that also drags `spring-web`'s `MultipartFile` into the module's public API.
- **Fix:** Either add a multipart variant of `POST /api/admin/vehicles` or remove `image` from `Create` (image attach already works via `POST /{id}/image`). Removing also cleans the API of the servlet-layer type.
- **Effort:** S

### Readability

#### ✅ F6 [LOW] Extras read: redundant DB `order by` and a nondeterministic title-sort fallback

> **Fixed 2026-08-04** — the dead `order by e.paxValue` is gone; the title-sort fallback for rows without English is now the first non-null translation in `Language` enum order (deterministic pagination).
- **Where:** `transferref/internal/queries/TransferExtraReadRepository.java:24` (`order by e.paxValue` — result is always re-sorted in memory by the handler); `transferref/internal/queries/TransferRefQueriesHandler.java:96-102` (`englishTitle` falls back to `raw().values().stream().findFirst()` — map iteration order)
- **Problem:** The JPQL ordering is dead weight, and for an extra without an English title the sort key is whichever translation the map yields first — pagination over a title-sorted list can shuffle between requests. (English is required at write time today, so the fallback only fires for legacy/imported rows — hence LOW.)
- **Fix:** Drop the `order by`; make the fallback deterministic (sort by `Language` enum order or use `Translated`'s resolution helper if one exists).
- **Effort:** S

### Performance

#### F7 [LOW] No read-side caching; extras do a full table load per list request
- **Where:** `transferref/internal/queries/TransferRefQueriesHandler.java:62-80` (`findAllViews()` per call); module has no Caffeine cache or eviction listener (the queries-layer convention), although its own `TransferRefEvent.*ContentChanged` events exist precisely to drive eviction
- **Problem:** Every admin extras list (and every supplier vehicle list) hits the DB; the in-memory pattern is accepted for small reference sets (consistent with the codebase's Excursion precedent), but the module already publishes the exact invalidation signals a cache would need and uses none of them.
- **Fix:** Only if these endpoints get storefront-adjacent traffic: cache `findAllViews()` (and the supplier vehicle page) in Caffeine, evict on `TransferExtraStateChanged`/`VehicleStateChanged`. Not urgent at current table sizes.
- **Effort:** S

## Cross-cutting items affecting this module

- **CC-1** — Path-rule role gating only (`/api/admin/**` → ADMIN, `/api/supplier/**` → SUPPLIER); no `PERM_*` checks. Acceptable here: reference data is global, so no ownership checks are *missing* — but any authenticated supplier can enumerate the whole vehicle catalogue (`VehicleSupplierController.java:33-43`), which is by design.
- **CC-2** — Two more duplicated `ErrorResponse` records (`VehicleAdminController.java:122`, `TransferExtraAdminController.java:129`) and triplicated `@ExceptionHandler` sets (`VehicleAdminController.java:96-111`, `TransferExtraAdminController.java:90-105`); notably these controllers DO handle `MethodArgumentNotValidException` (better than most modules) — but per-controller, and `VehicleSupplierController` has no handlers, so its binding errors fall through to the default contract. Fix shape: one module-scoped `@RestControllerAdvice`.
- **CC-3** — All three list endpoints take `size` with `defaultValue = "20"` and no `@Max` (`VehicleAdminController.java:56`, `VehicleSupplierController.java:39`, `TransferExtraAdminController.java:55`) — mitigated by the reader's 1..100 clamp (`TransferRefQueriesHandler.java:110, 130`), so no module finding.
- **CC-4** — `transfer_vehicles` / `transfer_extras` exist in `db/create.sql:64,67` (jsonb `title`/`description` columns per the JSON-mapping convention); no unique constraints (ties F2). Any constraint added must be hand-edited into create.sql.
- **CC-7** — **Zero tests** (`src/test/java/com/example/demo/transferref/` contains only `.gitkeep`). Shares last place with `transfers`. See Top priorities #1 for the risk ranking; the cheapest high-value start is a `@ApplicationModuleTest` covering create→activate→supplier-visibility and the deactivation event flow the transfers module depends on.
- **CC-8** — `transferref/package-info.java:5-11` states "Scaffolding only for now: … aggregates, use cases, read models and events are yet to be designed" — flatly false; everything it lists as future exists. Rewrite to describe the two aggregates, the two-events-per-aggregate contract and the consumer (`transfers`) relationship.
- **CC-9** — Media sweepers disabled by default → orphaned storage files from the F4 rollback path are never collected.

## Notes for the root summary

- The consumer-side deactivation cascade (`TransfersVehicleDeactivationListener` re-reading state on the coarse `VehicleStateChanged`) is a good pattern worth naming in the root summary as the reference answer to "reference deleted/deactivated while referenced".
- `VehicleUseCase`/`TransferExtraUseCase` leaking `MultipartFile` (servlet API) into module-root command records is a mild API-purity concern shared with other media-touching modules — a shared `MediaPayload` abstraction would fix it everywhere at once.
