# Supplier reservation endpoint

- [x] `POST /1/reserve` — implemented with saved GYG data and checked locally on 2026-09-13.

GYG sends one option's `supplierProductId`, an exact offset-bearing departure, booking items and its booking reference. This endpoint creates a **60-minute inventory hold**, not a confirmed booking or an on-request approval.

## Implemented behavior

- Resolves the saved option in the same environment as `get-availabilities`: a distinct test root selects Sandbox; the primary root defaults to Production. The shared server-side `app.getyourguide.availability.environment` override applies to both endpoints. Query parameters cannot select the environment.
- Validates the saved ticket categories, category quantities, total party bounds and private group size. Zero/negative counts and group sizes on person tickets are rejected. Repeated items of one category are merged, because GetYourGuide sends one item per group; more groups than a private package hosts answer `INVALID_PARTICIPANTS_CONFIGURATION` with `groupConfiguration.max`. Omitted count defaults to 1.
- Uses the exact prepared departure, prices, current GYG balances, schedule eligibility and cutoff already used by availability. No source/admin HTTP calls occur inside reserve.
- Locks the canonical pool, then the owning product, before checking prices/capacity and creating the reservation/claim. Sibling options and starts sharing a day pool consume the same balance. An independent departure bucket affects only that resource occurrence.
- Shared parties consume one seat per participant, including children. A private package consumes one complete resource and freezes one whole-GROUP price; group size does not multiply its selling price.
- Persists the reservation, claim and inventory-change entry together. Stores the option/configuration snapshot, actual source departure/bucket, category prices, total price, upstream references, creation time and expiry. A failure rolls the transaction back.
- Identical active retries replay the original reference, price and expiry, even after price/settings changes; they neither extend expiry nor claim more seats. Party item order and equivalent timezone offsets are normalized. Matching uses environment, option, instant, party and both upstream references.
- Expired or released attempts allow a fresh hold after current validation. Changed options, times or parties are amendment attempts; they do not release the original hold. An already consumed identical reservation does not create another claim.
- Retry history survives application restart. The new environment/reference index in Flyway V32 supports a bounded history lookup; more than 100 attempts under one upstream booking reference requires operational review.
- Retry identity: option, departure instant, canonical party and GYG booking reference; the optional activity reference only has to agree when both sides carry it. An identical request whose hold was already booked returns the consumed reservation so that `book` replays the confirmed booking (GetYourGuide re-reserves before retrying). References are `NJT-R-` plus 12 symbols.
- Expired claims stop consuming capacity immediately, even before cleanup. The existing Sandbox maintenance job also expires saved Sandbox reservations. Production cleanup/source coordination remains part of the remaining integration work.

## Contract

```json
{
  "data": {
    "productId": "gyg-option-id",
    "dateTime": "2026-10-31T04:30:00+02:00",
    "bookingItems": [
      { "category": "ADULT", "count": 2 },
      { "category": "CHILD", "count": 1 }
    ],
    "gygBookingReference": "GYG-EXAMPLE",
    "gygActivityReference": "12345"
  }
}
```

Success is HTTP 200 with `data.reservationReference` and `data.reservationExpiration`. Expiry includes seconds and an explicit UTC offset. For a private option use one `GROUP` item with `count: 1` and its actual `groupSize`.

| Failure | GYG response |
|---|---|
| Unknown option, parent UUID or option in another environment | `INVALID_PRODUCT` |
| Known category not sold by the option | `INVALID_TICKET_CATEGORY`, including `ticketCategory` |
| Invalid configured party/category quantity or private group size | `INVALID_PARTICIPANTS_CONFIGURATION`, including participant bounds and group maximum when relevant |
| No matching prepared start, insufficient seats/resources, closed or past-cutoff departure | `NO_AVAILABILITY` |
| Operational failure (persistence, missing inventory day) | `INTERNAL_SYSTEM_FAILURE` |
| Malformed input | `VALIDATION_FAILURE` |

Basic authentication and the existing HTTP-200 success/error envelope are preserved. No certification product/calendar fallback remains on this endpoint.

## Verification and next step

46 focused tests passed across shared PostgreSQL reservations (10), private PostgreSQL flows (12), reserve wire contract (5), legacy book/cancel regression (4), availability regression (13), and module dependency rules (2). Coverage includes concurrent sibling requests, concurrent retries, frozen quotes, restart/retry, expiry/re-reservation, amendments, rollback after claim creation, invalid parties, timezone equivalence, stale prices/capacity and cutoff.

Eight local API scenarios passed using the saved Cairo shared options and private speedboat packages: real 60-minute holds, sibling/date isolation, canonical retries, concurrency, structured validation, identity/environment/authentication, unsupported departures, and private resource sharing. This run's holds were released through the existing local Sandbox release flow; the shared pool's original limit and pause settings were restored. Test history remains saved.

**Follow-up delivered:** [standard `POST /cancel-reservation`](RESERVATION_CANCELLATION_ENDPOINT.md) now releases these saved holds. Next is `POST /book`; `book` and `cancel-booking` still have the legacy certification implementation. The old local `/gyg-sandbox/1` private flow remains available. A checked reserve endpoint is not a completed production booking flow.

Source seat/resource gateways remain simulated, as agreed. Live catalog listeners, cross-channel coordination and remote availability notification delivery are still pending. Reservation history, prepared prices, configuration and GYG claims are persisted real module data. No Java imports from another business module were added; domain code remains annotation-free.

Reference: [GetYourGuide API rules, reservation duration, retries and errors](https://integrator.getyourguide.com/documentation/overview).
