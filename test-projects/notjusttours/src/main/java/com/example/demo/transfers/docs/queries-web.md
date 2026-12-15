# transfers — Queries & Web Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 27 files reviewed · docs-only review, no code changed_
_Scope: `transfers/internal/queries` (14) and `transfers/internal/web/{admin,storefront,supplier}` (13)_

## Queries

### What's already good
- Server-side pagination clamping — `pageable()` caps size at 100 and floors page at 0 (`queries/TransfersQueriesHandler.java:199-203`) — so the CC-3 pattern (`size` param without `@Max`) is actually harmless in this module.
- `TransferPricingHandler` treats the client as untrusted and re-validates window + capacity server-side before quoting (`queries/TransferPricingHandler.java:35-47`), and maps the internal row into the public `TransferPricing.Quote` so no read-model type crosses the module boundary.
- Supplier names are batch-resolved per page (`TransfersQueriesHandler.supplierNames`, `:80-89`), and the flat `Row` projections (`SupplierTransferReadRepository`, `TripReadRepository`, `SupplierVehicleReadRepository`) keep JPQL scalar reads cleanly separated from the aggregate.
- `TransferLiveQueriesHandler` defends against non-positive pax (`Math.max(1, pax)`, `queries/TransferLiveQueriesHandler.java:29`) and documents why the booking-window filter is applied in memory (per-row window).

### Findings

#### Logic & correctness

##### Q1 [MED] Booking-window check runs on the server-local clock and is duplicated in two handlers
- **Where:** `transfers/internal/queries/TransferPricingHandler.java:50-55` and `queries/TransferLiveQueriesHandler.java:41-45`
- **Problem:** `pickupAt` is a zone-less local pickup time at the destination, but both `bookableAt` implementations compare it against `LocalDateTime.now()` — the JVM/server zone. If server TZ ≠ destination TZ, the `releaseHours` gate is off by the offset (e.g. a 48h release enforced as 45h or 51h), and the two copies can drift apart the first time one is fixed. Nothing in the module pins the assumption "server clock == destination clock".
- **Fix:** Extract one shared `BookingWindow.admits(now, pickupAt)` helper used by both handlers, and make the zone policy explicit — either resolve the destination zone (geography knows the country) or document the deployment assumption in `TransferPricing`.
- **Effort:** M

##### Q2 [MED] `TransferPricing.quote` silently skips the window check for null `pickupAt` and accepts any `pax`
- **Where:** `transfers/internal/queries/TransferPricingHandler.java:40-42`; port contract at `transfers/TransferPricing.java:20-22,26-30`
- **Problem:** The port Javadoc promises "the quote succeeds only for a currently LIVE trip whose booking window still admits `pickupAt`", but a `null` pickup bypasses the window check entirely and quotes successfully; `pax` is not validated (0 or negative passes the capacity check trivially). The only consumer today is the cart module (`cart/internal/external/TransferGateway.java`), which happens to pass validated values — but this is the module's public booking-path contract, and the leniency is undocumented and untested (module has zero tests).
- **Fix:** Reject `null` pickupAt (return `OUTSIDE_BOOKING_WINDOW` or throw) and require `pax >= 1`, or amend the port Javadoc to state the null-skip explicitly if cart genuinely needs an "existence-only" quote.
- **Effort:** S

#### Performance

##### Q3 [MED] Admin list enrichment does per-row cross-module lookups (N+1 over gateways)
- **Where:** `transfers/internal/queries/TransfersQueriesHandler.java:114-120` (`transferRef.vehicle` per vehicle id), `:161-167` (`geography.area` per area id), `:178-191` (`transferRef.vehicle` again per trip's vehicle ref)
- **Problem:** The class Javadoc says references are "resolved per page (batched where a batch lookup exists) — never row-by-row inside the mapping", but three of the four resolutions *are* per-id loops because `TransferRefGateway`/`GeographyGateway` have no batch calls and transferref/geography have no caches. A full trips page (size ≤ 100) can issue up to ~300 single-row cross-module queries. Admin-only and bounded, but it's the module's clearest real-load cost.
- **Fix:** Add batch lookups to the two gateways (infrastructure I4, needs upstream bulk queries) or a small Caffeine cache keyed by id in the gateways; the handler code can stay as-is once the gateway is batched/cached.
- **Effort:** M–L (cross-module)

##### Q4 [LOW] No caching on the public search path
- **Where:** `transfers/internal/queries/TransferLiveQueriesHandler.java:27-35`
- **Problem:** The module convention pairs read handlers with Caffeine caches + event-driven eviction; the transfers storefront search hits Postgres on every request. The projection table is small and indexed by nature of the query, so this is deliberate-looking and probably fine at current scale — flagged only because it deviates from the sibling modules' pattern and the endpoint is unauthenticated.
- **Fix:** None needed now; if search QPS grows, cache per `(startArea, targetArea)` with eviction on the live listener events.
- **Effort:** M

## Web

### What's already good
- Supplier scoping is structural, not ad hoc: every supplier route derives `supplierId` from `@CurrentSupplier` and never accepts one from the client (`web/supplier/TransferSupplierController.java:48-80`, `TransferTripSupplierController.java:42-66`, `TransferVehicleSupplierController.java:65-119`), and the use cases resolve child ids inside the caller's own aggregate — cross-tenant addressing is impossible by construction. A genuine bright spot against CC-1.
- `TransfersExceptionAdvice` is the only module advice with a `MethodArgumentNotValidException` handler producing a field-level detail string (`web/TransfersExceptionAdvice.java:42-47`) — ahead of the codebase's CC-2 baseline.
- `TransfersEdits` gives the write controllers a single, consistent `Result → 201/204 | throw` mapping (`web/TransfersEdits.java:20-33`); no endpoint discards a `Result` failure with an empty body.
- Audience sub-packages mirror URL prefixes exactly (`/api/admin/transfers/**`, `/api/supplier/transfer/**`, `/api/public/transfers/**`) with request records + `@Valid` throughout.

### Findings

#### Logic & correctness

##### W1 [MED] Unknown child resources return 400 INVALID_INPUT instead of 404
- **Where:** `transfers/internal/web/TransfersExceptionAdvice.java:37-40`; thrown from `domain/suppliertransfer/Trips.java:115` and `domain/suppliertransfer/SupplierVehicles.java:90`
- **Problem:** A `DELETE /api/admin/transfers/{supplierId}/trips/{unknownTripId}` (and every vehicle/trip operation with a stale id) surfaces as `IllegalArgumentException("no trip with id: …")` → 400 `INVALID_INPUT`. For the SPA this is indistinguishable from a malformed request; the semantically correct (and `SupplierTransferNotFound`-consistent) answer is 404. Stale ids are routine in a two-writer system (admin + supplier editing the same transfer).
- **Fix:** Add `TransfersException.TripNotFound` / `VehicleNotFound`, throw them from the collection VOs' `require(...)`, and map them to 404 in the advice.
- **Effort:** S

#### Security

##### W2 [MED] Public search accepts an unbounded `extras` list that fans out to per-id gateway lookups
- **Where:** `transfers/internal/web/storefront/inputs/TransferSearchInputs.java:26-27` (no `@Size` on `extras`); fan-out at `application/quote/TransferQuoteService.java:117-122`
- **Problem:** `/api/public/transfers/search` is unauthenticated (permit-all under `/api/public/**`). `trips` is capped at 2 and `pax` floored, but `extras` has no size limit and is not deduplicated — a single request with tens of thousands of UUIDs triggers that many `transferRef.extra` lookups (one query each; transferref has no cache). It's a cheap resource-exhaustion lever on a public endpoint.
- **Fix:** `@Size(max = 20)` on `extras` (generous for real journeys) and de-duplicate before resolving — unless duplicates are intentionally meaningful (two child seats), in which case cap only.
- **Effort:** S

#### Organization

##### W3 [MED] The supplier slice is write-only — no endpoint lets a supplier read their own transfer
- **Where:** `transfers/internal/web/supplier/` (three controllers, all writes); reads exist only under `/api/admin/transfers` (`web/admin/TransferQueryAdminController.java:36-63`); `TransfersQueries` is explicitly "the admin read API" (`queries/TransfersQueries.java:8-12`)
- **Problem:** A supplier can create their transfer, register vehicles/trips and toggle states, but cannot list or view any of it — the admin read endpoints are ROLE_ADMIN-gated. The Next.js supplier dashboard cannot render current state (vehicle list, trip list, config, statuses) from this API at all; every write is fire-and-forget from the supplier's perspective.
- **Fix:** Add a `TransferQuerySupplierController` under `/api/supplier/transfer` reusing `TransfersQueries` with `supplierId` from `@CurrentSupplier` (`transfer()`, `searchVehicles`, `searchTrips` need no new query code).
- **Effort:** M

#### Readability

##### W4 [LOW] Admin and supplier input classes are byte-identical duplicates
- **Where:** `transfers/internal/web/admin/inputs/AdminTransferInputs.java` and `web/supplier/inputs/SupplierTransferInputs.java` (identical records + converters, both 82 lines)
- **Problem:** The duplication is deliberate and documented ("so its API surface can evolve independently") — a defensible call, but until the surfaces actually diverge every validation tweak (e.g. adding a max to `horizonDays`) must be made twice, and the two `cancellationPolicy(...)` converters can silently drift.
- **Fix:** Keep, but add a one-line cross-reference comment in each ("mirror of X — keep in sync until they diverge"), or extract the conversion helpers into `web/TransfersEdits`-style shared code while leaving the records per-audience.
- **Effort:** S

## Notes for the root summary
- `/api/public/transfers/search` responds 200 with an echo-only leg (null names, empty options) when a location id doesn't resolve — consistent with "quote what you can", but the SPA contract should document it.
- The advice's `ErrorResponse` record is another per-module duplicate (`web/TransfersExceptionAdvice.java:50`) — fold into the global CC-2 consolidation.
