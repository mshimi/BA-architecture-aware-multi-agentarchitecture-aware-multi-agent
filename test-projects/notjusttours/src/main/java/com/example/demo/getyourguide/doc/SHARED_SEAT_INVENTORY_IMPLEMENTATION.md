# Shared seat inventory implementation

Date: 2026-09-13. Scope: local shared inventory, admin controls, simulated source gateway and transactional capacity operations.

## Delivered

- `GygInventoryPool` is the canonical owner of channel policy for an excursion/environment. Options in different products reuse it. Different excursions remain independent.
- `GygInventoryDay` persists source facts, date overrides and its existing owned claims. Daily source pools share all departures; independent source departures have separate balances.
- `GygSeatLimit` supports a fixed cap or all available seats. Held and confirmed claims count toward the cap. Other-channel commitments count against physical capacity. Admin cannot submit or increase source capacity.
- Source snapshots carry scope, revision, observation/expiry times and origin. Old revisions cannot reset claims; conflicting revisions and topology changes close availability. Capacity decreases preserve commitments and expose deficits.
- `InventoryAdminUseCase` supports canonical pool creation/binding, default configuration, date overrides, refresh and inspection. Default configuration also pauses/resumes simulated sales. Product and pool versions prevent stale edits; the command journal replays successful retries.
- `SharedSeatClaimsUseCase` provides hold, confirm, release and expiry operations under a shared resource lock. It requires a caller-owned transaction so a future booking handler can save its reservation/booking atomically with the inventory change. There is no raw-claim admin endpoint.
- Product details show linked options, source/other-channel quantities, held/booked seats, available seats and source freshness. Mobile screens use compact count cards.
- V28 adds pool persistence, a retry journal and durable inventory-change records. Existing V26 day snapshots remain readable; absent source facts mean zero sellable seats.

## Module boundary

GYG no longer imports catalog Java APIs. Its existing product/schedule/pricing/NET-preview gateways use authenticated HTTP with GYG-owned DTOs. Catalog adds a neutral, read-only admin source controller; it imports no GYG types and changes no catalog seat logic. Shared technical values, including `Translated`, remain reused.

`GetYourGuideDependencyTest` checks dependencies in both directions. The module declaration permits `shared` only. Domain classes remain free of framework annotations.

## Simulated source configuration

`FakeSourceSeatAvailabilityGateway.fetch` contains the future integration comment. It reads the explicitly configured fixture file on refresh. Its default resource, `gyg-seat-fixtures.json`, is empty: unknown excursions/dates do not acquire invented seats. Configure a development file with `app.getyourguide.inventory.fixture=file:/absolute/path/to/fixtures.json`.

The file is a JSON array. Each complete day specifies `environment`, `excursionId`, `date`, `zone`, `scope`, `revision`, `observedAt`, `validUntil`, `origin`, `open`, `startTimes` and `buckets`. For `DAY_POOL`, the sole bucket key is `DAY`. For `PER_DEPARTURE`, keys are canonical starting times such as `08:00`. Each bucket has `capacity` and `otherChannelCommitted`; the latter must exclude GYG. Fixture origin must be `FAKE`; production fixtures are rejected. Use a newer revision when changing source facts.

The future listener will translate an external message and invoke `ApplySourceSeatSnapshotUseCase`. No listener or real source seat-claim adapter is installed in this delivery.

## Runtime boundary still pending

The original certification Supplier API remains separate. Its existing availability/reserve/book controllers have not been switched to the new product/inventory domain. Full option readiness, ticket-to-seat consumption, reservation/booking orchestration, live atomic source claims and outbound notification delivery remain integration work. Persisted inventory-change records are pending work, not evidence that GYG has received an update.

Production availability remains closed in the new inventory domain until real coordination exists. A refreshed local snapshot alone cannot guarantee against concurrent website sales. Group tickets must receive an explicit physical-seat consumption rule before the future booking flow can use these operations.

## Verification

- 50 focused backend tests passed: domain rules, expiry/retries, PostgreSQL concurrent holds and rollback, snapshot compatibility, multi-product sharing, isolation and existing product/schedule/pricing behavior.
- 16 frontend module tests passed; TypeScript checking passed.
- Browser on the normal port 3000: created and bound separate sandbox products; verified reuse across products, rejection of 21 against source capacity 20, capped 10, date override 6, pause/resume, all-available mode, other-channel consumption leaving 5 and unavailable fixture dates.
- A stale UI after binding was found in the browser and fixed by invalidating the existing product query key.
- Mobile inspection used a 390px viewport. Existing development preload/CSP notices were present; the deliberate excessive-limit request returned the expected 422.

Local test drafts retained for inspection:

- `049038a3-ebc8-44d7-a0c5-fdb3ae7508e6` — Shared seats E2E — Cairo — 2026-09-13.
- `d0c6cb10-951e-413b-bd7f-b908255650b2` — Shared seats E2E — second product.

Both share pool `e2706127-5dd1-3015-8282-4cf9b78614ae` in SANDBOX. Their local fixture is test data, not a claim about actual Cairo capacity.
