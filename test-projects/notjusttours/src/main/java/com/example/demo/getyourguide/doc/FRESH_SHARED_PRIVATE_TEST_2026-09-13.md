# Fresh Shared and Private admin test — 13 September 2026

## Reset and scope

Cleared and verified zero rows in all 14 GYG tables in the local `notjusttours-postgres` Docker database: ten public GYG tables and four archived GYG tables in `gyg_legacy_before_v24`. Table structures were retained, without cascading into other modules. Catalog excursions, schedules, prices and stop-sales were not edited.

Created two new local Sandbox drafts through the admin browser. No GYG listing was published, and no real booking or payment was made. Sandbox settings: 30% commission, 24-hour minimum lead time. Each option uses 10% profit markup on source cost after commission, rounding up to cents. Certification and Production remain empty after the reset.

## Products left for further testing

| Product | Local admin link | Options |
| --- | --- | --- |
| Shared: Cairo & the Pyramids of Giza — Full Day | http://localhost:3000/admin/getyourguide/SANDBOX/d093b0ad-0fa9-4494-9a6d-01db6c2fcb0c | El Gouna / Al Ahyaa: zero pickup cost; Downtown / Village Road: 10 USD pickup per participant. |
| Private: Private Speedboat — Dolphin House VIP | http://localhost:3000/admin/getyourguide/SANDBOX/b78cd112-155e-4fa8-926a-11021aaca347 | Meeting point at Hurghada New Marina. |

Copied catalog title and description. Saved attendance, catalog ticket categories, inherited departures, source pricing and inventory bindings for all three options. Reloaded and verified persistence.

- Shared source: `7bdbb23d-30ff-4b00-94b1-8ce88ada6859`. Catalog child ages 8–12, adult fare from 13, no configured maximum participants. Both pickup options share one GYG inventory pool.
- Private source: `ce3f58b9-88ea-4b15-8994-bf1003d83e0f`. One GROUP ticket covering 1–12 participants; children count toward group size. Source minimum admission age is 1. Inherited start times: 09:00 and 14:00, Africa/Cairo.

## Pricing and validation: 16 passed checks

| Scenario | Result |
| --- | --- |
| Shared, 31 October 2026 at 04:30, one adult, free pickup | Cost 79 USD; selling price 124.15 USD. |
| Shared, 3 November 2026 at 04:30, one adult, free pickup | Cost 90 USD; selling price 141.43 USD. |
| Shared, November, two adults plus children aged 8 and 12 | Cost 306 USD; selling price 480.86 USD. |
| Shared, November, one adult with paid pickup | Cost 100 USD; selling price 157.15 USD. Pickup included once. |
| Shared child age 7 | Rejected by catalog minimum age. |
| Shared Sunday 1 November | Rejected: no departure. |
| Shared starting time 11:00 | Rejected: no departure. |
| Private 4 participants | Cost 220 EUR; selling price 345.72 EUR. |
| Private 5 participants | Cost 320 EUR; selling price 502.86 EUR. |
| Private 8 participants | Cost 320 EUR; selling price 502.86 EUR. |
| Private 9 participants | Cost 535 EUR; selling price 840.72 EUR. |
| Private 12 participants | Cost 580 EUR; selling price 911.43 EUR. |
| Private 3 adults plus child age 8, 14:00 | Same 4-person group cost: 220 EUR; selling price 345.72 EUR. |
| Private 13 participants | Rejected by catalog maximum. |
| Private infant age 0 | Rejected by catalog minimum age. |
| Empty party | Rejected. |

The complete matrix ran against the local admin calculation endpoint. Browser checks additionally exercised creation, configuration dialogs, Private group bracket changes and rejection, Shared paid-pickup calculation, and persisted configuration after reload.

## Inventory result and pending integration

Both inventory pools exist with the default ALL_AVAILABLE policy and sales paused. The two Shared options bind to the same pool; the Private option has its own source pool. The selected test dates have no simulated source snapshots. Refreshing leaves no available buckets, and resuming sales remains disabled. This confirms that missing source capacity does not become invented availability.

Numeric default limits, date exceptions, holds, confirmations and capacity reduction under concurrent bookings were not exercised in this browser run because source-seat data is absent. Real source-seat synchronization, Private resource allocation during booking, live category price publication and GYG booking/cancellation flows remain later integration work. Saved inventory configuration alone does not establish sellability.

## Fixes found during this run

1. The creation wizard could submit when Continue changed into the Create draft button during the same click. Separate button keys and preventing the Continue default action now preserve the Review step. Verified while creating the Private product.
2. The inventory success notice claimed seats were up to date even when refresh returned no source data. It now explicitly states that source-seat information is unavailable and sales remain unavailable. Verified on both products.

Frontend type checking, linting of changed components, and browser checks passed. No backend business logic was changed during this test run.
