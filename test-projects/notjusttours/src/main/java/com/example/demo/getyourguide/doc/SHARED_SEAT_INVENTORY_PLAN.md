# GYG shared seat inventory plan

Date: 2026-09-13. Status: planning only; no Java, database or frontend implementation in this change.

## 1. Agreed direction

GYG owns and persists its seat inventory, limits, reservations and bookings. Catalog remains the authority for the excursion's physical capacity. GYG cannot create additional physical seats.

The inventory owner is a **shared seat pool**, not an option or product. Hurghada, Safaga and El Gouna options for the same Cairo excursion draw from the same pool. Options backed by different excursions normally draw from different pools, even inside one GYG product.

Admin chooses either **Limit GYG to N seats** or **Use all available seats**. A limit of 10 against 20 physical seats means up to 10 active GYG commitments in total, including temporary reservations. It does not mean 10 more seats after every sale, and it does not reserve 10 exclusively against other sales channels.

Proposed initial scope: finite physical seats. Exclusive allotments, percentages and arbitrary shared vehicles across different excursion IDs are separate future features.

## 2. Current code and required changes

| Existing structure | Plan |
| --- | --- |
| `GygInventoryDay`, `InventoryClaim`, repository and JDBC adapter | Extend these; inventory behavior is currently deferred. Keep claims owned by the inventory aggregate. |
| `InventoryBinding.poolId` | Reuse for shared options; add validated pool definition and source compatibility. |
| `CapacityPolicy.Pooled/PerDeparture` | Currently combines bucket scope and allocated amount. Separate source capacity scope from the GYG sales-limit policy. |
| `ConfigureInventoryAllotmentUseCase` | Contract exists; revise it around bounded channel limits and source snapshots. No handler exists. |
| Reserve/book/release/cancel and availability use cases | Contracts exist; wire actual inventory transitions later. |
| `GygAvailabilityController` | Still serves certification products/calendar. Do not mistake this for domain-backed availability. |

Catalog supports both daily pooled seats and separate departure capacities; it also permits mixed schedules. Its seat ledger subtracts active reservations and sold seats. The current source-query interface supplies start times but not the authoritative capacity topology or the snapshot contract needed here. Copying its calendar's remaining number is insufficient.

Code references: [inventory domain](../internal/domain/inventory), [inventory configuration contract](../internal/application/usecases/ConfigureInventoryAllotmentUseCase.java), [current availability controller](../internal/web/inbound/GygAvailabilityController.java), [catalog seat calculation](../../catalog/internal/domain/commercials/ExcursionCommercials.java), [catalog reservation contract](../../catalog/SeatReservations.java).

## 3. Pool identity and sharing rules

1. Add a `GygInventoryPool` aggregate: ID, environment, stable source excursion/resource reference, admin label, timezone, state, default sales-limit policy and revision. It has its own DDD repository.
2. One canonical pool per physical source resource and environment. An option's product, transfer area, selling price or language does not create another capacity balance. Enforce uniqueness when pools are created concurrently.
3. Options reference that pool through their owning `GygProduct`. Several products may reference the same pool. A reverse lookup supports admin display and availability notifications; it is not a second owner of option membership.
4. Preserve `GygInventoryDay` as the transaction boundary for a pool and activity-local date. Its buckets represent either the whole day's source pool or independent underlying departures.
5. Daily source capacity is shared across all its start times. Independent morning/afternoon source departures have independent balances. The admin cannot turn a source daily pool into separate balances to multiply capacity.
6. Use a stable source occurrence/resource key. A pickup time or editable option label is not that key. Store the timezone and resolved instant/offset where needed; different local days never share a balance accidentally.
7. Different excursions stay separate initially. Sharing a real bus between different excursion IDs requires an authoritative shared resource identifier and is outside this first delivery.

The gateway must describe capacity scope, not merely return `availableSeats`. Mixed daily/per-departure source configurations must be normalized with an explicit claim-allocation contract before support. Until then, mark them unsupported and return no bookable inventory; never duplicate their combined calendar count into independent buckets.

## 4. Limits and availability calculation

New value object: `GygSeatLimit`, with `Capped(N)` and `AllAvailable`. This is separate from whether capacity is shared per day or per departure.

Admin can set a default and dated overrides. A rule applies once to each underlying capacity bucket: once per day for a daily pool, or once per independent departure. Show this scope explicitly in the UI. Effective-date rules must have deterministic precedence; explicit bucket override wins over the pool default.

For one bucket, define:

```text
C = latest known physical source capacity
O = active commitments from other channels, excluding GYG
G = GYG active held seats + confirmed seats
L = configured GYG limit, or C for AllAvailable

effectiveLimit = min(L, C)
sourceRemaining = max(0, C - O - G)
channelRemaining = max(0, effectiveLimit - G)
sellableSeats = min(sourceRemaining, channelRemaining)
```

Additional eligibility checks (source open, supported occurrence, fresh source data, option enabled, valid pricing and cutoff) may reduce advertised availability to zero. They never increase this result. Calculate from persisted facts and claims; a stored read projection is rebuilt from those facts, never independently edited by admin.

| Physical seats C | Other-channel seats O | GYG commitments G | Policy | GYG can sell now |
| ---: | ---: | ---: | --- | ---: |
| 20 | 0 | 0 | Capped(10) | 10 |
| 20 | 0 | 4 | Capped(10) | 6 |
| 20 | 15 | 0 | Capped(10) | 5 |
| 20 | 7 | 4 | AllAvailable | 9 |
| 20 | 7 | 4 | Capped(10) | 6 |

If the three Cairo options share the second row, each may advertise 6. That is **one shared balance of 6**, not 18 seats. A 2-seat reservation through any option leaves 4 available through every applicable sibling.

Reject new limits above known physical capacity, negative values, and admin reductions below active commitments. Zero is allowed only with no active commitments; otherwise use pause-sales. Validate each affected dated bucket and return explicit per-day results, following the existing batch contract. Unknown future capacity is unverified: a default is intent, not authorization to sell.

If a later source update reduces capacity below the saved limit, retain the admin's intended limit but clamp its effective value. If capacity falls below existing commitments, retain reservations/bookings, expose the deficit and stop new sales. Never reject the source update, silently erase commitments or manufacture seats to satisfy the old limit.

Initial administration sets the shared pool limit. A separate per-option sublimit, if needed later, must also consume the common pool; it must never create a second allotment.

## 5. Gateway and future listener boundary

### Isolation rule

The new rule supersedes the earlier permission for GYG to import catalog public APIs: **no Java dependencies between GYG and other business modules in either direction**. GYG domain/application contracts remain internal and are not exported as module interfaces. Existing shared technical value types such as `Translated` remain under the earlier reuse requirement.

All external facts cross GYG-owned gateway contracts using GYG-owned DTOs and stable IDs. A future listener lives inside GYG infrastructure and translates a serialized integration message into a local command. Do not import a catalog Java event or make another module implement a GYG Java interface. A versioned message/HTTP contract provides the integration boundary; it does not export domain classes. No direct SQL reads of catalog tables.

There are currently direct imports in `CatalogProductSourceGateway`, `CatalogOptionScheduleSourceGateway`, `CatalogOptionPricingSourceGateway` and `CatalogOptionNetQuoteGateway`. `package-info.java` and the dependency test currently allow the older direction. Replacing those adapters and tightening architecture checks is part of the implementation plan; this documentation change does not claim that isolation already holds. Existing creation/pricing features need an explicit replacement adapter, not silent removal.

### Proposed contract, not implementation

`SourceSeatAvailabilityGateway.fetch(SourceSeatQuery)` returns a typed snapshot outcome: found, missing, unavailable or unsupported. The query identifies the environment, source resource and bounded date range.

Each complete source snapshot contains:

- Stable resource/excursion and bucket/occurrence identity, date, zone and capacity scope.
- Physical capacity, other-channel held/booked seats **excluding GYG**, and source open/closed status.
- Monotonically comparable source revision, source observation time, and snapshot completeness/coverage.
- Explicit origin: `FAKE` or `LIVE`. Missing numbers are not unlimited capacity.

Persist snapshots inside GYG. `ApplySourceSeatSnapshotUseCase` validates identity and units, ignores duplicates/older revisions, updates source facts under the inventory lock and recalculates affected options. Never reset local claims when a new snapshot arrives. An invalid/inconsistent revision is recorded as a synchronization problem; omission from a partial response is not deletion. A complete authoritative deletion closes new sales.

The future listener invokes that use case. Initial load and recovery use the gateway. A missed message is repaired through a full refresh. Persist inbox deduplication and update state in one transaction. Source timestamps measure freshness; receipt time alone must not make old data fresh. Freshness expiry closes new sales until refreshed.

### Fake adapter for the first implementation

Plan `FakeSourceSeatAvailabilityGateway.fetch(...)` with deterministic fixture snapshots for explicitly configured source IDs/dates. Unknown inputs return missing. Fixtures cover source decreases, increases, sold-out dates and stale revisions. The fake performs no HTTP, listener registration, business-module calls or foreign-table reads. Enable it explicitly for development/tests; it must not make production options sellable.

Include this comment on the future fake method:

> Development fixture only. Replace with a source integration that returns versioned physical capacity and non-GYG commitments for each authoritative resource bucket. A future GYG-owned listener will pass translated snapshots to ApplySourceSeatSnapshotUseCase. Preserve local claims and exclude GYG from source commitment totals to avoid double subtraction. Live booking additionally requires an authoritative seat-claim mechanism; snapshots alone do not reserve seats.

If the future source can only report remaining seats **including GYG deductions**, it must also identify acknowledged GYG claims so the gateway can reconcile them exactly once. Do not guess this from a total count. Cancellations awaiting authoritative release remain charged until acknowledgment when that mechanism is introduced.

## 6. Consistency and the limit of listeners

Local GYG protection is achievable now: all options sharing a bucket claim under the same inventory-day lock. Expiry/release, source snapshot application and admin changes use that same transaction boundary. Booking confirmation changes HELD to CONFIRMED without subtracting seats again. Retries cannot claim or release twice. Reservation, inventory and booking persistence must succeed or roll back together, with deterministic lock ordering and uniqueness for idempotency.

**A listener alone cannot guarantee that total sales across channels remain within catalog capacity.** Both channels can see the last seat before either receives the other's event. Even an immediate read before reserving has that race unless the claim is atomic at the common authority.

Before live sales, provide one of these guarantees through an external contract:

1. An authoritative atomic hold/confirm/release operation shared by all sales channels (recommended for AllAvailable and non-exclusive caps), including idempotency and uncertain-response recovery.
2. An exclusive, fenced allocation removed from other channels' availability before GYG sells it. This is a different allocation policy requiring explicit agreement.

For the planned fake phase, enforce local limits against the latest simulated source snapshot and clearly mark the integration as simulated. Do not describe this as globally safe live inventory. A real listener and freshness limit improve synchronization but do not replace the live guarantee above.

## 7. Admin workflow and use cases

On a product's inventory section, group options by their backing excursion/resource. Show the source capacity, policy, GYG held/booked/available counts, all linked options (including other products), source freshness and simulated/live status. Distinguish physical total from current available seats.

| Admin story / operation | Existing contract | Planned work |
| --- | --- | --- |
| As admin, I organize options sharing one excursion into one seat pool. | `InventoryBinding` and general option configuration exist. | Add `CreateInventoryPoolUseCase` and focused `BindOptionInventoryUseCase`; auto-suggest the canonical pool and validate membership. |
| As admin, I allow GYG to sell N seats or all available seats. | `ConfigureInventoryAllotmentUseCase` exists. | Revise command/domain policy, implement limits and dated overrides, preview affected options/dates. |
| As admin, I inspect shared seats and why sales are blocked. | No inventory admin query/handler found. | Add inventory summary/day query and capacity/freshness/deficit explanations. |
| As admin, I refresh source seat information. | Broad `RefreshEligibilityAndAvailabilityUseCase` contract exists. | Add focused `RefreshSourceSeatsUseCase`; call the gateway and apply snapshots through the same path as future events. |
| As admin, I pause new sales without cancelling trips. | No focused inventory-pool pause contract. | Add pause/resume pool command; resume revalidates source facts and configuration. |

System operations: implement `ApplySourceSeatSnapshotUseCase`, then the existing query/reserve/book/release/cancel/expiry contracts using the shared pool. Changes enqueue durable availability updates for every affected connected option/departure, including options in other products. GYG notification delivery occurs after commit and can retry.

Do not permit remapping/deleting an inventory bucket with active or confirmed claims. New future-dated bindings can be introduced after validation; historical reservations keep their original pool/occurrence snapshot. Disabling an option or product never releases seats belonging to its existing bookings.

Physical seat consumption must be explicit per ticket category. A free child/infant ticket does not automatically consume zero seats. GYG GROUP availability is measured in groups, not people; initial seat-based support must not treat one group ticket as one physical seat. Group options remain unready until a validated group-to-seat rule exists. Source: [GYG availability contract](https://integrator.getyourguide.com/documentation/supplier_endpoints).

## 8. Implementation sequence after plan approval

1. Resolve the existing import violations through GYG-owned adapters and enforce the new boundary, preserving current features. Keep all domain structures free of Java annotations.
2. Add pool definition, distinct limit policy, snapshot contract and fake gateway with the future-integration comment. Add versioned persistence changes compatible with existing inventory snapshots; do not edit applied migrations.
3. Implement configuration, binding, local snapshot application and admin inventory views/actions. Keep existing port 3000 for frontend work; do not start servers as part of planning.
4. Implement transactional local holds, confirmations, releases and expiry; then connect availability queries to this domain. Keep certification fixtures isolated from real records.
5. Run domain, repository-concurrency and browser E2E checks against controlled fake snapshots. Live listener, source claiming and outbound integration are later, explicitly approved work.

### Required acceptance scenarios

- Three Cairo options share 10 from 20; bookings through any option reduce all three. Two simultaneous requests cannot exceed 10.
- Same source across two products still shares capacity; different excursions in one product remain independent.
- AllAvailable tracks increases and decreases; Capped(10) never becomes 10 additional seats after earlier sales.
- Other channels consume 15 of 20: GYG has at most 5, even with a limit of 10.
- Daily pooled morning/afternoon departures share seats; genuine separate departures and dates do not.
- A held seat becomes confirmed without double deduction; cancellation and expiry restore capacity once; retries and concurrent expiry/booking remain consistent.
- Source events arrive twice or out of order; local bookings are preserved and counters are not reset or double-subtracted.
- Source capacity drops below the configured limit or below commitments; effective availability clamps to zero where needed and deficits remain visible.
- Stale/missing/unsupported source data, mixed capacity topology, unknown seat consumption or production use of fake data blocks new sales.
- Conflicting admin changes, duplicate pool creation and remapping with commitments are rejected safely.
- Restart preserves pool configuration, snapshots and claims; notification failure does not roll back a successful booking.
- The future live integration must additionally pass a last-seat race between GYG and another sales channel. Passing local fake tests alone is insufficient.

This plan refines the older inventory design and supersedes its assumption that a local dedicated allotment alone protects shared catalog capacity.
