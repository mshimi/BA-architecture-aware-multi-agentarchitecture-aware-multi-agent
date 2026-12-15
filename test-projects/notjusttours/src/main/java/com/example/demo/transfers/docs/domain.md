# transfers — Domain Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 19 files reviewed · docs-only review, no code changed_
_Scope: `transfers/internal/domain/{suppliertransfer,vehicle,live}` + module-root `TransfersEvent`, `TransfersException`, `TransferPricing`_

## What's already good
- `SupplierTransfer` is a genuinely rich aggregate: single entry point, collections wrapped in `Trips`/`SupplierVehicles` embeddables (no raw list leaks), derived metrics written only by `recalculate()` (`suppliertransfer/SupplierTransfer.java:279-283`), and one `TransfersEvent` registered per operation — including per-child cascade events in `deactivateVehicle`/`retireVehicle` (`SupplierTransfer.java:157-176`).
- `TripState` models `REMOVED` as a guarded terminal state with an idempotent `removed()` (`suppliertransfer/TripState.java:55-66`) — exactly the state-machine hygiene the soft-delete design needs.
- `CancellationPolicy` enforces all invariants in the canonical constructor so they hold for `create(...)` **and** a JSON reload (`suppliertransfer/CancellationPolicy.java:25-50`); tier ordering is canonicalized before validation.
- All `TransfersEvent` records are id-only (`TransfersEvent.java:17-69`) — safely inside the `event_publication.serialized_event` varchar(255) budget.

## Findings

### Logic & correctness

#### D1 [HIGH] Currency change removes all trips without raising `TripRemoved` — their LIVE rows stay on sale ✅ Fixed 2026-07-26

> **What landed:** `Trips.removeAll()` returns the ids it actually removed (skipping already-removed trips), mirroring `removeByVehicle`, and the aggregate raises a `TripRemoved` per id before `ConfigurationUpdated`. The events are what carry the removal to the projection, which otherwise only resweeps *active* trips — the very ones these have stopped being.
- **Where:** `transfers/internal/domain/suppliertransfer/SupplierTransfer.java:240-248` (`trips.removeAll()` at 244), `Trips.java:52-54`
- **Problem:** `updateConfiguration` removes every trip when the currency changes, but registers only a single `ConfigurationUpdated` — no `TripRemoved` per trip (contrast `retireVehicle`, `SupplierTransfer.java:170-176`, which does emit them). The projection listener reacts to `ConfigurationUpdated` by resweeping **active** trips only (`application/listeners/live/TransferLiveListener.java:48` → `TransferLiveRecomputeService.java:60-63` → `TripLiveSourceRepository.java:43-45`); the just-removed trips are excluded from the fan-out, so their `transfer_lives` rows stay `LIVE`. Customers can search, quote and add-to-cart these removed trips (the quote path `TransferPricingHandler` reads the stale LIVE row) at old-currency prices until the 01:30 daily sweep catches them.
- **Fix:** Make `Trips.removeAll()` return the affected trip ids (mirroring `removeByVehicle`, `Trips.java:77-86`) and have `updateConfiguration` register a `TripRemoved` per id before `ConfigurationUpdated`.
- **Effort:** S

#### D2 [HIGH] `resetConfiguration` bypasses the currency-change invariant — mixed-currency trips under the new config ✅ Fixed 2026-07-26

> **What landed:** `resetConfiguration` captures the currency before swapping in the defaults and, when it differs, runs the same remove-all-trips + per-trip `TripRemoved` + `recalculate()` path as `updateConfiguration`. Kept the config *replacement* rather than delegating to `updateConfiguration` as the finding suggested — delegating would have preserved the old config entity id and state, changing what "reset" means. Needed a `currency()` accessor on the config: `update` reports the change itself, but a whole-entity swap has to be compared across.
>
> Four tests — the transfers module's first — cover change, no-change, reset-from-another-currency and reset-when-already-default.
- **Where:** `transfers/internal/domain/suppliertransfer/SupplierTransfer.java:250-254`; defaults at `SupplierTransferConfig.java:34-36, 81-84`
- **Problem:** `updateConfiguration` removes all trips on a currency change because "their prices were quoted in the old currency" (`SupplierTransfer.java:236-248`). `resetConfiguration` replaces the whole config with `defaults(supplierId)` — which is hard-coded `Currency.EUR` — without any currency comparison or trip removal. A supplier configured in USD who resets ends up with an EUR config while all existing (still active, still live) trips remain priced in USD; new trips are then priced EUR (`registerTrip` → `config().price(amount)`, `SupplierTransfer.java:192`), mixing currencies inside one transfer, which the update path explicitly forbids. The subsequent `ConfigurationReset` resweep even refreshes live rows to carry the EUR config's booking rules next to USD prices.
- **Fix:** In `resetConfiguration`, detect `defaults().currency != current currency` and run the same remove-all-trips + per-trip `TripRemoved` + `recalculate()` path as `updateConfiguration` (or simply delegate: `updateConfiguration(defaultPolicy, DEFAULT_HORIZON_DAYS, DEFAULT_RELEASE_HOURS, DEFAULT_CURRENCY)` then swap ids/state as needed).
- **Effort:** S

#### D3 [MED] `activateTrip` skips the "trip's vehicle must be an active vehicle of this transfer" invariant
- **Where:** `transfers/internal/domain/suppliertransfer/SupplierTransfer.java:219-223` vs. `188-196`; comment claiming enforcement at `SupplierTransfer.java:179-181`
- **Problem:** The cross-VO invariant is checked only at `registerTrip` (`vehicles.hasValidVehicle`, line 189). After `deactivateVehicle` cascades its trips to INACTIVE, a supplier/admin can call `activateTrip` on one of them while the vehicle is still INACTIVE: the aggregate accepts it, `activeTripCount` counts it, and the trip shows ACTIVE in the admin/supplier reads — yet `TransferLiveFactory` (correctly) refuses to make it sellable because the vehicle is not ACTIVE (`application/live/TransferLiveFactory.java:69-71`). The result is a silently inconsistent aggregate: an "active" trip that can never go live, with no feedback to the caller.
- **Fix:** In `activateTrip`, resolve the trip's `vehicleId` (add a small accessor on `Trips`) and require `vehicles.hasValidVehicle(vehicleId)`, throwing an `IllegalStateException`/dedicated `TransfersException` otherwise.
- **Effort:** S

#### D4 [LOW] `SupplierVehicleState` has no terminal-state guard — asymmetric with `TripState`
- **Where:** `transfers/internal/domain/vehicle/SupplierVehicleState.java:24-33` (no transition rules); unconditional `activate` at `SupplierVehicle.java:100-105`
- **Problem:** `TripState` forbids leaving `REMOVED` (`TripState.java:61-66`); `SupplierVehicleState` allows any → any, so `RETIRED → ACTIVE` is representable. It is currently latent only because `@SQLRestriction("status <> 'RETIRED'")` (`suppliertransfer/SupplierVehicles.java:32`) keeps retired rows out of freshly loaded aggregates — within the same persistence context a retire-then-activate would silently resurrect the vehicle, and the invariant lives in a query annotation instead of the state machine.
- **Fix:** Mirror `TripState`: route transitions through a private guard that rejects any transition out of `RETIRED`.
- **Effort:** S

### Organization

#### D5 [MED] `TripRegistered` carries the vehicle id, not the new trip's id
- **Where:** `transfers/TransfersEvent.java:46-47`; `SupplierTransfer.java:188-196`; `Trips.addTrip` returns void (`Trips.java:38-44`)
- **Problem:** Every other trip event (`TripRemoved`/`TripActivated`/`TripDeactivated`) carries `tripId`; `TripRegistered` carries `vehicleId` because the id minted inside `Trips.addTrip` is never returned. The sealed-event Javadoc ("the affected child id", `TransfersEvent.java:6-9`) makes this actively misleading for consumers switching over the hierarchy; no listener can react to a specific registered trip (today's `TransferLiveListener` no-ops it, but the public event contract is what other modules will build on).
- **Fix:** Have `Trips.addTrip`/`Trip.registerTrip` return the new trip id and change the record to `TripRegistered(UUID supplierTransferId, UUID tripId, UUID vehicleId)`.
- **Effort:** S

#### D6 [LOW] Foreign module type `transferref.VehicleCategory` imported into the domain layer
- **Where:** `transfers/internal/domain/live/TransferLive.java:4,75-77`; `TransferLiveSnapshot.java:4,27`
- **Problem:** The codebase convention confines foreign-module types to `internal/infrastructure/external` gateways; `TransferRefGateway` even documents carrying `VehicleCategory` through "as-is" as a deliberate exception (`TransferRefGateway.java:13-14`). Persisting the foreign enum in a transfers-owned column (`transfer_lives.vehicle_category` check constraint, `db/create.sql:65`) couples the transfers schema to transferref enum evolution — a renamed/added category is a transfers schema change too.
- **Fix:** Either accept and document the shared-enum exception in the module package-info, or mirror the enum (a transfers-owned copy mapped in the gateway) if transferref is expected to evolve independently.
- **Effort:** S (document) / M (mirror)

### Readability

#### D7 [LOW] `Trip` Javadoc says state "starts DRAFT" — it starts INACTIVE
- **Where:** `transfers/internal/domain/suppliertransfer/Trip.java:59`; `TripState.initial()` at `TripState.java:31-33`
- **Problem:** The field Javadoc claims a `DRAFT` initial state; `TripState` has no `DRAFT` at all (ACTIVE/INACTIVE/REMOVED) and `initial()` returns `INACTIVE`. Likely copied from `SupplierVehicle` (which really does start DRAFT).
- **Fix:** Correct the Javadoc to "starts `INACTIVE`".
- **Effort:** S

#### D8 [LOW] `TransferLive` Javadoc promises a partial unique index that doesn't exist
- **Where:** `transfers/internal/domain/live/TransferLive.java:38-39`
- **Problem:** "a partial unique index `(trip_id) WHERE state = 'LIVE'` is the intended DB guard" — no such index exists in `db/create.sql:65` or the transfers block of `schema.sql:42-57`. Until it is added (see infrastructure finding I1, where the real race lives), the Javadoc overstates the protection.
- **Fix:** Add the index (I1) and keep the sentence, or reword to "not yet in place".
- **Effort:** S

## Minor items (uncurated)
- `CancellationPolicy.refundPercentFor` (`CancellationPolicy.java:82-89`) is unused inside the module — booking uses cart's own `CancellationSnapshot`. Keep (mirrors catalog) or note it as consumer-facing only.
- `TransferLiveException.TransferLiveNotFound` (`live/TransferLiveException.java:17-21`) is defined but never thrown anywhere.
- `Trip` overrides `equals/hashCode` with value equality on a JPA entity (`Trip.java:121-138`) — intentional for duplicate detection via `trips.contains(...)`, but worth a comment that it must never be used in persistent `Set`s.
- `SupplierTransfer.config()` self-heals a `null` config by seeding defaults (`SupplierTransfer.java:271-276`) — with `resetConfiguration` fixed (D2), make sure this fallback follows the same currency rules.

## Notes for the root summary
- The `transfer_lives` duplicate-LIVE race and the missing `supplier_transfers.supplier_id` unique are schema-level; fixes land in `schema.sql`/`db/create.sql` (see infrastructure.md I1/I2) — coordinate with the global CC-4 migration story.
