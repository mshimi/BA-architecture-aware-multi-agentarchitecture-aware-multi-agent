# Private packages — implemented Sandbox flow

Implemented and tested locally on 13 September 2026. This connects saved admin private packages to a persistent local supplier API. It does not activate production sales or publish anything in GetYourGuide.

## Admin workflow

1. Create a GYG draft from a private catalog excursion and choose its attendance mapping.
2. In **Options & pricing**, choose **Configure private package**. Set a maximum, such as 4 people. The package admits 1 through that maximum and sells exactly one GROUP ticket per booking.
3. Use **Edit / add private package**, with **Add another option** selected, to create further packages using the same attendance, schedule and pricing policy—for example, up to 8 and up to 12 people. Each gets its own supplier product ID.
4. Save attendance, schedule and pricing on every package. Use the price calculator with different party sizes to inspect source costs and the fixed group selling price.
5. In **Resources & availability**, choose a test date, starting times and an explicitly simulated number of private services. A service is one complete boat, vehicle or exclusive departure, never the passenger-seat count from the catalog.
6. Acknowledge the simulation and prepare departures. This saves each package's dated price and opens local Sandbox availability for the selected departures. Preparation is valid for 24 hours; changes to option configuration or GYG settings require preparation again.
7. Set a **Default GYG resource allowance**, if needed. All packages from the same source excursion share it. The default applies to all prepared dates and starting times; entering a daily limit is unnecessary. It cannot exceed available source resources. Existing date overrides still take precedence.

The test date and daily preparation are a temporary source-fixture workflow. They are not a requirement to maintain the normal allowance separately for every day. A future source listener will supply dated resource facts.

Saving a package pauses its shared resource pool until departures are prepared again. After reservation history exists, changing an existing package's maximum is blocked; adding another package remains possible. Passenger inventory with reservation history cannot be converted into private resources. Existing passenger-seat caps must be removed before converting their unit into private services.

## Pricing and capacity rules

| Concept | Implemented behavior |
| --- | --- |
| Fixed private price | One whole-group price for any party from 1 to the package maximum. Different package sizes may have different fixed prices. |
| Source-cost protection | Quote every permitted party size for the selected date and start, including the mapped transfer. Use the highest complete cost, including non-monotonic brackets, and protect commission using the existing GYG configuration. |
| Managed selling price | Exactly one GROUP price; its receipt after commission must cover the highest complete package cost. |
| Children | Count towards package size. Catalog age eligibility remains relevant; GROUP requests carry a group size rather than child ages. Match eligibility in the Supplier Portal. The admin calculator can show actual adult/child source costs. |
| Seasonal cost | Resolve source rules for the departure date before preparing that departure's fixed selling price. |
| Shared private resource | All packages for the same source excursion and environment use one canonical resource pool, including packages in other local products. |
| Multiple starting times | Resource balances are independent per dated departure. One morning booking does not consume the afternoon balance. |
| Hold and booking | One GROUP booking claims one complete private resource. Holds last 60 minutes, become committed on confirmation, and release on cancellation or expiry. |
| Retries and concurrency | Persistent journals, references and pool locks prevent duplicate claims. Repeated booking returns the same booking reference and ticket. |
| Changes after reservation | Confirmation validates the frozen party, departure and selling price. Later pricing/settings edits do not rewrite the accepted reservation. |

Local example, 16 September 2026, with 30% commission and 10% profit after commission:

| Package | Highest complete source cost | Fixed group selling price |
| --- | ---: | ---: |
| 1–4 people | €220.00 | €345.72 |
| 1–8 people | €320.00 | €502.86 |
| 1–12 people | €580.00 | €911.43 |

These are prices for the whole selected package, not per-person prices. One person choosing the 12-person package still pays €911.43.

## Supplier API and portal

The persisted private Sandbox route is `/gyg-sandbox/1`, protected by the existing integration Basic authentication. It is separate from the earlier certification routes. Admin authentication alone does not authorize supplier requests.

- `GET /get-availabilities`: saved dated GROUP retail prices in minor units, vacancies in complete private resources, and cutoff seconds.
- `POST /reserve`, `/book`, `/cancel-reservation`, `/cancel-booking`: persistent reservation and booking flow with ownership, party, price, capacity and expiry validation.
- `GET /suppliers/{supplierId}/products`, `/products/{productId}`, `/products/{productId}/pricing-categories`: saved private package discovery and group bounds. Pricing categories use the earliest valid prepared departure as a reference; availability supplies the actual dated price.
- The maintenance worker expires holds and records sibling availability changes in a durable local notification sink. It does **not** send these notifications to GYG.

Create the actual activity and package options in the Supplier Portal, configure their group limits and customer-facing eligibility, and connect each option to its corresponding supplier product ID. Editorial content and cancellation-policy setup remain portal responsibilities. Local draft creation does not create a GYG listing.

Contract references: [GYG supplier endpoints](https://integrator.getyourguide.com/documentation/supplier_endpoints), [GYG connectivity FAQs](https://www.getyourguide.supply/connectivity/partners-faqs). Local tests establish our behavior; GYG certification is still required before live use.

## Structure and boundaries

- Domain: `PrivatePackage`, `ExcursionMapping`, `PrivateGroupPrice`, `PreparedPrivateDeparture`; existing product, inventory, reservation and booking aggregates carry the persistent state.
- Application: `PrivatePackageAdminUseCase` / handler, `PrivatePackagePricing`, `PrivateSandboxBookingHandler` and existing resource-claim use cases.
- Gateways: `PrivateResourceAvailabilityGateway` and `PrivateAvailabilityNotificationGateway`, currently backed by explicit fake implementations with future integration comments.
- Persistence: V30 adds only GYG-owned `gyg_private_departures` and `gyg_sandbox_notifications`. Existing aggregate repositories and inventory journals remain in use.
- Java domain remains free of framework annotations. GYG does not import another business module and other business modules do not import GYG; architecture tests verify both directions. Existing shared types, including `Translated`, are retained. Source-cost reads use the existing GYG-owned HTTP gateway.

## Validation and remaining live work

Passed 45 targeted backend tests across pricing, ticketing, persistence, private/shared inventory and module boundaries; 16 frontend regression tests; frontend type checking and lint for the affected components. Nine private-flow tests include concurrency, expiry, restart persistence, frozen prices, caps and local notification fan-out.

Browser checks created 4/8/12-person packages, prepared both 09:00 and 14:00 starts, checked fixed pricing and oversized-party rejection, saved/restored a zero-resource cap, and checked the mobile layout. Nineteen authenticated local supplier API checks covered discovery, pricing, holds, booking, retries, rejection cases and cancellation. Test bookings were cancelled and holds released.

The review product is `/admin/getyourguide/SANDBOX/b78cd112-155e-4fa8-926a-11021aaca347`. Test evidence is in `evidence/private-local-results-2026-09-13.json`.

Before live use, implement authoritative resource snapshots and atomic resource claims across channels; catalog/source event handling and price invalidation; real outbound GYG notification delivery; production activation/readiness and portal certification. The current simulation assumes homogeneous private services with the source excursion's maximum capacity, shared only within the same source excursion. Named boats/vehicles, mixed resource capacities, resources shared between different excursions, overlapping departure durations and booking amendments need further design. Preparing one product does not prepare prices for sibling products automatically.
