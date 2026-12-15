# transfers — Application Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 36 files reviewed · docs-only review, no code changed_
_Scope: `transfers/internal/application/{usecases,listeners,live,quote}`_

## What's already good
- The live-projection machinery is a faithful, well-documented mirror of catalog's: id-only, idempotent recompute that re-reads authoritative state (`live/TransferLiveRecomputeService.java:38-49`), a single sellability decision point (`live/TransferLiveFactory.java:64-106`), and a daily sweep that unions *active trips* with *currently-live rows* so both directions of drift converge, with per-trip failure isolation and real logging (`live/TransferLiveRecomputeJob.java:40-57`).
- Ownership is structurally enforced: every write use case loads the aggregate by the caller's `supplierId` (`usecases/SupplierTransferUseCase.java:36-39`), so a supplier can never address another supplier's vehicles/trips — child ids are resolved *inside* the loaded aggregate.
- Cross-module reconciliation listeners re-read current state via gateways before acting (`listeners/TransfersVehicleDeactivationListener.java:31-34`, `TransfersAreaDeactivationListener.java:32-36`), making the single "state changed" events safe under reordering.
- `MarkupGateway` batch resolution is used on the storefront quote path explicitly to avoid N+1 (`quote/TransferQuoteService.java:96-98`).

## Findings

### Logic & correctness

#### A1 [HIGH] Supplier-transfer creation is check-then-act with no DB uniqueness backstop
- **Where:** `transfers/internal/application/usecases/create/CreateSupplierTransferUseCase.java:42-46`; `usecases/SupplierTransferUseCase.java:42-44`; schema: `db/create.sql:55` (`supplier_id uuid not null` — no unique)
- **Problem:** `existsForSupplier` + `save` race: two concurrent creates (e.g. the admin `POST /api/admin/transfers/{supplierId}` and the supplier's own `POST /api/supplier/transfer`, or a double-click) both pass the existence check and insert two `supplier_transfers` rows for one supplier. From then on **every** use case and read for that supplier throws `IncorrectResultSizeDataAccessException` (`findBySupplierId` returns `Optional`), i.e. the supplier's entire transfers API 500s until manual row surgery. Cites CC-4: the constraint layer that should backstop this doesn't exist under `ddl-auto`.
- **Fix:** Add a unique index on `supplier_transfers(supplier_id)` (idempotent `schema.sql` block + `db/create.sql`), and catch `DataIntegrityViolationException` in the use case mapping it to `SupplierTransferAlreadyExists`.
- **Effort:** S

#### A2 [MED] Deactivation listeners swallow use-case failures — no log, no retry
- **Where:** `transfers/internal/application/listeners/TransfersSupplierDeactivationListener.java:52-62`; `TransfersVehicleDeactivationListener.java:35-38`; `TransfersAreaDeactivationListener.java:37-39`
- **Problem:** The use cases convert every `TransfersException` into `Result.failure` internally, and the listeners discard the returned `Result`. A failed deactivation is therefore invisible: nothing is logged, the listener returns normally, and Spring Modulith marks the event publication **completed** — at-least-once redelivery never fires. A supplier suspension that partially fails leaves some trips active (and, combined with A3, publicly bookable) with zero trace. None of the three listeners has a logger at all, against the module convention of explicit `LoggerFactory` loggers.
- **Fix:** Inspect each `Result`; log failures with supplier/trip ids and rethrow (or throw at the end if any failed) so the event stays incomplete and is retried.
- **Effort:** S

#### A3 [MED] `TransferLiveFactory` never checks supplier state — the sweep can't heal supplier-suspension drift
- **Where:** `transfers/internal/application/live/TransferLiveFactory.java:88-89` (supplier only resolved for its name); Javadoc claim at `TransferLiveFactory.java:33-35`
- **Problem:** The class Javadoc says supplier deactivations "reach here as a not-sellable result", but unlike the trip/vehicle/config/reference/area checks (`:66-86`) there is no supplier-active check — an unresolvable or suspended supplier only yields `supplierName = null`. Public visibility for a suspended supplier depends *entirely* on the `TransfersSupplierDeactivationListener` cascade; if that fails (see A2 — failures are silent) the trips' LIVE rows persist, and the daily sweep recomputes them to the **same sellable result**, so the safety net that exists for every other drift case can never reconcile this one.
- **Fix:** Add `suppliers.isActiveTransferSupplier(trip.supplierId())` as a sellability condition in `buildSellableSnapshot` (belt-and-braces alongside the cascade), matching the documented contract.
- **Effort:** S

#### A4 [MED] `AssignVehicleImageUseCase` uploads before validating the vehicle — failures orphan committed media
- **Where:** `transfers/internal/application/usecases/vehicle/AssignVehicleImageUseCase.java:44-58` (upload at 46-52, domain call at 53)
- **Problem:** `UploadMediaUseCase` is deliberately non-transactional — the file is stored and the media row committed in its own short transaction (`media/internal/application/UploadMediaHandler.java:33-36`). If `transfer.assignVehicleImage` then throws (unknown `supplierVehicleId` → `IllegalArgumentException` from `SupplierVehicles.java:90`, not caught by the `TransfersException` catch), the outer transaction rolls back but the uploaded file + media row survive with no owner and no `DeleteRequested` — permanently orphaned storage.
- **Fix:** Load the aggregate and verify the vehicle exists (cheap in-aggregate check) *before* uploading; or wrap the post-upload steps and publish `MediaEvent.DeleteRequested.ById(imageId)` on any failure before rethrowing.
- **Effort:** S

#### A5 [MED] Storefront retail price is unrounded, and a missing FX rate silently mislabels the currency
- **Where:** `transfers/internal/application/quote/TransferQuoteService.java:139-150` (markup at 141, conversion + label at 148); `live/TransferLiveFactory.java:91-92`; converter contract at `currency/CurrencyConverter.java:11-13,19-21`
- **Problem:** Two related money bugs on the public quote path. (1) `retail = price + price × pct/100` is raw `BigDecimal` math; `CurrencyConverter.convert` rounds only when it actually converts and returns the amount **unchanged** when `from == to` — so whenever the visitor's display currency equals the trip currency, the API serves amounts like `37.49625`. (2) On a *missing rate* the converter also returns the amount unchanged (best-effort), but `toOption` labels it with the requested display currency — an EGP amount presented as USD. The same misreading appears in `TransferLiveFactory`: `baseAmount == null` is checked (line 92) but the converter never returns null for a present amount — on a missing rate the *unconverted* amount is stored as the EUR sort key, silently corrupting cross-currency price ordering.
- **Fix:** Round retail to the display currency's fraction digits (`Money.of(retail, currency)` already does `HALF_UP`); have the gateway (or converter) signal a missing rate distinctly (e.g. `Optional.empty()`), then keep the original currency label or drop the option/sort-key instead of mislabeling.
- **Effort:** M (touches the converter contract or gateway wrapper)

#### A6 [MED] "Cheapest-first" ordering is computed on NET base price, shown after markup + conversion
- **Where:** `transfers/internal/application/quote/TransferQuoteService.java:95-99` (order comes from `TransferLiveSearchRepository.java:28`, `order by tl.priceBase.amount asc`), retail computed per option at `:139-150`
- **Problem:** The search orders by the EUR-normalized **NET** price, but each option's displayed price adds a **per-supplier** markup and converts to the display currency. With differing markup percentages, a higher-net/lower-markup option can be cheaper at retail yet listed below a lower-net/higher-markup one — the "cheapest-first" promise (`TransferQuote.java:15`, `TransferQuoteService.java:66-71` Javadoc) is broken exactly when suppliers have different markups.
- **Fix:** After mapping to options, re-sort by the final converted retail amount before returning the leg (the list is small; a simple `sorted(comparing(price.amount))` suffices).
- **Effort:** S

### Performance

#### A7 [MED] Supplier-wide cascades reload the full aggregate once per trip/vehicle
- **Where:** `transfers/internal/application/listeners/TransfersSupplierDeactivationListener.java:52-62`
- **Problem:** `deactivateAllTrips` executes `DeactivateTripUseCase` per trip; each execution loads the whole `SupplierTransfer` (all non-removed trips + vehicles, two collection joins), mutates one trip, recalculates and flushes. A supplier with N trips costs N full aggregate loads + N flushes inside one listener transaction; `ServiceRemoved` does the same again for vehicles. Runs async, but a large supplier stalls the event-processing pipeline and holds a transaction open for the whole loop.
- **Fix:** Add an aggregate-level `deactivateAllTrips()` / `standDown()` operation (one load, one save, per-trip events preserved) invoked by a dedicated use case; the lookups then shrink to a single supplier check.
- **Effort:** M

### Organization

#### A8 [LOW] Spring Data repositories on domain entities live in application packages
- **Where:** `transfers/internal/application/listeners/TripDeactivationLookup.java:16`, `SupplierVehicleDeactivationLookup.java:16`; `application/live/TripLiveSourceRepository.java:20`, `SupplierVehicleLiveSourceRepository.java:17`, `ConfigLiveSourceRepository.java:18`, `SupplierTransferLiveSourceRepository.java:15`, `TransferLiveSweepRepository.java:16`
- **Problem:** Module convention places Spring Data types in `infrastructure/repositories` (behind domain ports) or read repositories in `queries`; here six `Repository<DomainEntity, UUID>` interfaces sit in `application`. They are package-private, cohesive and read-only, so this is a mild, arguably pragmatic deviation — but it means the application layer binds directly to JPA entity metamodels, and the same "source read" idea now exists in three places (listeners, live, queries) with overlapping queries (`TripDeactivationLookup.tripIds` ≈ `TripLiveSourceRepository.tripIdsBySupplier`).
- **Fix:** Either bless the pattern in the module package-info, or consolidate the trip/vehicle source reads into `internal/queries` and share them.
- **Effort:** M

### Readability

#### A9 [LOW] `TransferLiveRecompute` Javadoc still says everything but `remove` is stubbed
- **Where:** `transfers/internal/application/live/TransferLiveRecompute.java:12-14`
- **Problem:** "In this first slice only `remove` is implemented … the `recompute…` operations … are stubbed pending the recompute/factory slice" — `TransferLiveRecomputeService` fully implements all six operations. Classic doc drift that will mislead the next maintainer about what is safe to rely on.
- **Fix:** Delete the paragraph.
- **Effort:** S

#### A10 [LOW] The `reason` parameter is threaded through the whole recompute API and never used
- **Where:** `transfers/internal/application/live/TransferLiveRecomputeService.java:39-83`; producers build it from event names (`listeners/live/TransferLiveListener.java:40`, `TransferLiveReferenceRefreshListener.java:52-54`, `TransferLiveRecomputeJob.java:27`)
- **Problem:** Every caller carefully derives a reason string; the service ignores it entirely — no log line mentions it. Either it's observability that was never wired, or dead weight on six signatures.
- **Fix:** Log it (`log.debug("recompute trip {} ({})", tripId, reason)`) — the cheap option that makes the sweep/listener interplay debuggable — or remove the parameter.
- **Effort:** S

## Minor items (uncurated)
- `ExtraInfo.active` is resolved by the gateway but never checked — inactive extras still contribute pax-weight in `quote/TransferQuoteService.java:117-122` and `queries/TransferPricingHandler.java:58-68`; decide whether inactive extras should be skipped or rejected.
- `TransferQuoteService.getAllAvailableTrips` defensively handles `trips == null` (`:74`) although the request validates `@NotEmpty` — harmless, but hides the real contract.
- `CreateSupplierTransferUseCase` and siblings catch only `TransfersException`; `IllegalArgumentException`/`IllegalStateException` from the aggregate escape the `Result` channel and are healed by the web advice instead — consistent today, but worth documenting as intended.
