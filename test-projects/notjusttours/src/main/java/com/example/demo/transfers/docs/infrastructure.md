# transfers — Infrastructure Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 9 files reviewed · docs-only review, no code changed_
_Scope: `transfers/internal/infrastructure/{repositories,external}` (+ schema evidence in `src/main/resources/{schema.sql,db/create.sql}`)_

## What's already good
- Textbook port/adapter pairs: package-private `SupplierTransferJpaRepository`/`TransferLiveJpaRepository` behind `@Repository` adapters implementing the plain domain ports (`repositories/SupplierTransferRepositoryAdapter.java`, `TransferLiveRepositoryAdapter.java`) — no Spring Data type leaks into domain or application.
- `MarkupGateway.transferMarkupPercents` batches, dedupes, and index-pairs against `MarkupProvider.resolve`'s documented order-preserving contract (`external/MarkupGateway.java:38-52`; contract at `markup/MarkupProvider.java:29-34`) — verified correct, not an assumed ordering.
- The gateways genuinely anti-corrupt: each maps foreign views into transfers-owned records (`SupplierInfo`, `VehicleInfo`/`ExtraInfo`, `AreaInfo`/`PlaceInfo`) and `GeographyGateway` centralizes the translated-name → English resolution (`external/GeographyGateway.java:38-54`).
- The transfers block in `schema.sql:42-57` is an exemplary workaround note: it explains the Hibernate shared-`status`-column check-constraint leak, and its fix is idempotent and self-converging.

## Findings

### Logic & correctness

#### I1 [HIGH] No partial unique index on `transfer_lives(trip_id) WHERE state='LIVE'` — concurrent recomputes can mint duplicate LIVE rows and brick the trip ✅ Fixed 2026-07-26

> **What landed:** migration `V10` deduplicates (keeping the most recently gone-live row per trip) then creates `uq_transfer_lives_live_trip`. The recompute-side retry the finding also suggests was **not** added: on Postgres the constraint violation aborts the transaction, so a catch-and-re-run inside `recompute` cannot work — the async listener retry is the mechanism that gets a fresh transaction. What matters is that two LIVE rows can no longer commit, which is what bricked the trip.
- **Where:** `db/create.sql:65` (no unique on `trip_id`); `schema.sql:42-57` (transfers block lacks it); the domain documents it as "the intended DB guard" (`transfers/internal/domain/live/TransferLive.java:38-39`); race window at `application/live/TransferLiveRecomputeService.java:45-48`
- **Problem:** Recomputes run concurrently in independent async listener transactions (e.g. a `TripActivated` and a `ConfigurationUpdated` fan-out touching the same trip, or a listener racing the 01:30 sweep). Both call `findLive(tripId)` → empty → both `TransferLive.create` → two `LIVE` rows commit. Every subsequent `findByTripIdAndState`/`findLive` (`repositories/TransferLiveJpaRepository.java:12`, `queries/TransferLiveSearchRepository.java:33-40`) returns `Optional` and throws `IncorrectResultSizeDataAccessException` — the trip's storefront quote (`TransferPricingHandler`) and all further recomputes for it fail with 500s until a row is deleted by hand. This is the module's single worst production risk and it is one `CREATE UNIQUE INDEX` away from being impossible.
- **Fix:** Add `CREATE UNIQUE INDEX IF NOT EXISTS uq_transfer_lives_live_trip ON transfer_lives (trip_id) WHERE state = 'LIVE'` to the idempotent transfers block in `schema.sql` and to `db/create.sql` (hand-edit — see the create.sql append trap); in `TransferLiveRecomputeService.recompute`, catch the constraint violation and re-run once (the second pass finds and refreshes the winner).
- **Effort:** S–M

#### I2 [MED] Missing uniqueness on `supplier_transfers.supplier_id` and `supplier_transfer_configs.supplier_id` ✅ Partially fixed 2026-07-26

> `uq_supplier_transfers_supplier` added in migration `V10` (with a dedupe first). **`supplier_transfer_configs` deliberately left unconstrained:** `resetConfiguration` inserts the new config before orphan-deleting the old one, so a plain unique index would reject a legitimate reset — that needs a deferrable constraint or a delete-then-insert reordering, as the finding notes. The transfer-level unique is the primary guard meanwhile. The nullable owning FKs are untouched.
- **Where:** `db/create.sql:55` and `db/create.sql:54`
- **Problem:** Both tables model a strict one-per-supplier relationship — `findBySupplierId` (`repositories/SupplierTransferJpaRepository.java:11`) and `findConfigBySupplier` (`application/live/ConfigLiveSourceRepository.java:20-23`) each return `Optional` — yet neither column is unique. The aggregate race that exploits this is application finding A1; the schema is where the invariant belongs. `supplier_transfer_configs` gets a second row transiently on every `resetConfiguration` (new config inserted, old orphan-deleted); without the constraint a failed orphan delete would go unnoticed and then break `findConfigBySupplier`. Also note `supplier_vehicles.supplier_transfer_id` / `transfer_trips.supplier_transfer_id` are nullable (`create.sql:56,66`) despite being the owning FK of the aggregate's collections.
- **Fix:** Unique index on `supplier_transfers(supplier_id)`; for configs, a unique on `(supplier_id)` is safe only if the replace order is delete-then-insert — otherwise use a deferrable constraint or accept the transfer-level unique as the primary guard. Tighten the two FKs to `NOT NULL` once backfilled. Add all of it to the idempotent `schema.sql` block + `db/create.sql`. (CC-4 applies: none of this is enforced by `ddl-auto`.)
- **Effort:** M

### Organization

#### I3 [LOW] `MarkupGateway.transferMarkupPercent` (single) is dead code
- **Where:** `transfers/internal/infrastructure/external/MarkupGateway.java:30-32`
- **Problem:** Only the batch `transferMarkupPercents` is called (`quote/TransferQuoteService.java:97`); the single-supplier variant has no callers anywhere (the cart module has its own `MarkupGateway.forTransfer`).
- **Fix:** Delete it, or keep it only if a supplier-detail retail preview is imminent.
- **Effort:** S

#### I4 [LOW] No batch lookups on `TransferRefGateway`/`GeographyGateway` — forces per-row reads upstream
- **Where:** `transfers/internal/infrastructure/external/TransferRefGateway.java:26-38` (only single-id `vehicle`/`activeVehicle`/`extra`); `GeographyGateway.java:29-36` (single-id `area`/`place`)
- **Problem:** `SupplierGateway` and `MarkupGateway` both offer batch calls, but the two gateways the admin read side hits hardest expose only per-id lookups, which is the direct cause of the N+1 enrichment loops in the queries handler (see queries finding Q3). The gateway is the right seam to add batching once `TransferRefQueries`/`GeographyQueries` grow bulk reads.
- **Fix:** Add `vehicles(Collection<UUID>)` / `areas(Collection<UUID>)` pass-throughs when the upstream queries support them (cross-module: transferref + geography each need one bulk method).
- **Effort:** L (crosses module boundaries)

## Notes for the root summary
- transferref and geography lack bulk read APIs (`TransferRefQueries`, `GeographyQueries`); several consumers (transfers admin reads, likely others) would benefit — candidate for a global read-API convention.
- `CurrencyConverter`'s best-effort "return unchanged on missing rate" contract (`currency/CurrencyConverter.java:11-13`) is easy to misuse — two misreadings inside transfers alone (application A5); consider an `Optional`-returning variant module-wide.
