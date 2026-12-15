# Supplier availability endpoint

- [x] `GET /1/get-availabilities` — uses saved GYG option data; implemented and checked locally on 2026-09-13.

`productId` is **one option's `supplierProductId`**, not the local parent product UUID or the GYG listing ID. The response contains that option's prepared departures only, including multiple starts on the same day.

## Data and rules

| Response | Source |
|---|---|
| Date and start | Prepared source departures, filtered by the saved option schedule; actual timezone offset, including DST |
| Shared selling prices | Dated catalog NET quotes prepared through the existing gateway, including transfer and mapped child ages; saved GYG pricing policy and commission |
| Managed selling prices | Saved category prices, checked against each dated source cost after commission |
| Private selling price | Saved fixed whole-`GROUP` price for that private package and departure |
| Shared vacancies | GYG pool/day balance: source remainder, default/date cap, active holds and confirmed claims across linked options |
| Private vacancies | Remaining complete private resources, not passenger seats |
| Cutoff | GYG configuration's minimum lead hours, converted to seconds |

The interval is inclusive and compared by instant. Sold-out, paused, expired or past-cutoff prepared departures remain present with zero vacancies. A date without prepared prices is absent (GetYourGuide reads that as not offered) and a prepared row that no longer matches the option revision or GYG settings is skipped and logged; neither fails the request, because the Supplier API counts every error against the integration and allows an availability error rate below 0.01%. Options that are not fully configured answer an empty array. Unknown options return `INVALID_PRODUCT`; malformed intervals return `VALIDATION_FAILURE`.

GetYourGuide queries up to 365 days ahead and only prepared dates are offered. Automatic preparation of that horizon is still pending: the source transport authenticates with the administrator's request token, so a scheduled job needs a service credential first. Until then the horizon is prepared through the admin refresh.

## Preparing shared dates

The existing admin **inventory refresh** action now also prepares all configured shared options linked to that pool for the selected date. It obtains real dated costs through the existing gateway under admin authentication, applies selling rules, and stores complete category prices in `gyg_option_departures` (Flyway V31). A child category spanning different source costs is rejected; it cannot silently hide different child prices. Participant-tiered managed prices are not supported by this adapter.

Prepare each date that should be offered through the API. This is data preparation, **not a requirement to configure a separate seat limit per date**: the pool's default limit still applies to all its dates unless an override exists. Prepared prices expire with the source snapshot. After price-affecting option/settings changes, refresh affected dates again. Inventory refresh can succeed before price preparation fails; in that case the action reports the error and availability rejects missing/outdated prices.

Automatic date-range preparation, catalog event listeners and continuous price/capacity refresh are still pending. No GYG Basic request impersonates an admin. No Java dependency on another business module was introduced.

## Environment and scope

- The primary root defaults to `PRODUCTION`; server property `app.getyourguide.availability.environment` can explicitly override it for local testing.
- A distinct `app.getyourguide.test.base-path` selects `SANDBOX`. Locally this is `/gygtest/1/get-availabilities`.
- A caller cannot select an environment with a query parameter. Both roots retain the existing Basic-auth policy.
- Configured drafts can be exercised in Sandbox. Private availability uses the existing prepared Sandbox package flow; production private coordination remains unavailable.
- Source capacity/resource gateways are **still simulated**, as agreed. The option configuration, catalog-derived prices, stored GYG inventory and local claims are real. This check is not GetYourGuide certification or production readiness.
- The other original supplier endpoints still use their existing implementations; replacing their certification behavior is separate work.

## Checks completed

26 focused tests passed: shared query/preparation (10), supplier wire contract (4), PostgreSQL/private flow (10), module dependency rules (2).

13 live local API scenarios passed against the Docker database: two shared pickup options across the seasonal price boundary; unchanged inventory after reads; exact-instant inclusion; one pool pause closing both options; parent/unknown/certification-ID rejection; environment isolation; Basic authentication; malformed/reversed/oversized ranges; empty range; three private group sizes with two starts each. Temporary shared limit/pause changes were restored.

| Shared option | 31 October: adult / child | 3 November: adult / child |
|---|---|---|
| El Gouna / Al Ahyaa | USD 124.15 / 86.90 | USD 141.43 / 99.00 |
| Downtown / Village Road | USD 139.86 / 102.62 | USD 157.15 / 114.72 |

Private packages returned EUR 345.72, 502.86 and 911.43 per whole group, each with one available resource at 09:00 and 14:00 on 16 September. Values are local test snapshots, not permanent price guarantees. Source resource counts remain simulated.

Contract reference: [GetYourGuide supplier endpoints](https://integrator.getyourguide.com/documentation/supplier_endpoints).
