# GetYourGuide inbound API — every endpoint, request and response

The surface GetYourGuide calls on us. All shapes live as classes next to this file:
requests in [`request/`](request/), responses in [`response/`](response/); the classes
are the truth, this page is the map.

## Conventions (apply to every endpoint)

| Rule | Detail |
|---|---|
| Mounting | Every path exists under **two roots at once**: the production root `${app.getyourguide.base-path}/1` (live: `https://api.notjusttours.com/1/…`) and the portal testing configuration's `${app.getyourguide.test.base-path}/1` (live: `https://api.notjusttours.com/gygtest/1/…`). Each path is mapped with and without the trailing slash. |
| Authentication | HTTP Basic. Two pairs are accepted — the production configuration's and the testing configuration's — on either root. Wrong or missing credentials answer HTTP 200 + `AUTHORIZATION_FAILURE`. |
| Envelope | Always HTTP **200**. The body is EITHER `{"data": …}` OR `{"errorCode": "…", "errorMessage": "…", …extras}` — never both (`response/GygResponse`). Anything but 200 is read by GetYourGuide as a transport failure. |
| Requests | Wrapped in `data`; unknown fields ignored; numbers are wrapper types (an omitted one is a validation message, not a zero); enumerated values arrive as strings and are parsed by `request/GygRequestParser` so an unknown value becomes the contract's error, not a 400. |
| Dates | ISO 8601 local time **with offset**, seconds always present: `2026-09-10T07:00:00+03:00`. |
| Prices | Integers in the currency's **minor units** (`10.00 EUR` = `1000`); exceptions JPY/CLP/KRW/VND. |
| Error codes | `response/GygErrorCode` — which code belongs to which call is noted per endpoint below; `VALIDATION_FAILURE`, `INVALID_PRODUCT`, `AUTHORIZATION_FAILURE` and `INTERNAL_SYSTEM_FAILURE` can occur on every call. |

---

## 1. Availability

- [x] Implemented with saved GYG data and checked locally on 2026-09-13. See [availability delivery](../../doc/AVAILABILITY_ENDPOINT.md) for preparation, validation and remaining source integration.

### `GET /1/get-availabilities/?productId&fromDateTime&toDateTime`

GYG polls this endpoint for an option/date interval and may call it during Live A&P. No request body.

| Query parameter | Meaning |
|---|---|
| `productId` | One saved option's supplier product ID, not the parent product UUID |
| `fromDateTime` | Inclusive ISO date-time with offset |
| `toDateTime` | Inclusive ISO date-time with offset; reversed or >400-day ranges are invalid |

```json
{
  "data": {
    "availabilities": [
      {
        "dateTime": "2026-10-31T04:30:00+02:00",
        "productId": "gyg-649f5117-0e64-46cd-93e0-16fd24f2206a",
        "vacancies": 10,
        "cutoffSeconds": 86400,
        "currency": "USD",
        "pricesByCategory": {
          "retailPrices": [
            { "category": "ADULT", "price": 12415 },
            { "category": "CHILD", "price": 8690 }
          ]
        }
      }
    ]
  }
}
```

Illustrative prepared local response. Every row echoes the same requested option ID. Prices are dated, include every configured category, and use currency minor units. Multiple daily starting times produce multiple rows. Private packages return a whole-group `GROUP` price and complete resource vacancies.

In `GYG_AVAILABILITY_BY_CATEGORY=true` mode, person options omit `vacancies` and send `vacanciesByCategory` instead. Every mapped category reports the remaining shared passenger pool; these figures are not additive allotments. Private options always use aggregated vacancies. The implemented adapter supports timed departures; it does not generate opening-hours/time-period rows.

Sold-out, paused, expired or past-cutoff prepared slots remain listed with zero vacancies. A date without prepared prices is absent from the answer (GetYourGuide reads that as not offered) and a prepared row that no longer matches the option revision or GYG settings is skipped and logged; neither fails the request, because every error counts against the integration. Options that are not fully configured answer an empty array. Unknown options return `INVALID_PRODUCT`; malformed intervals return `VALIDATION_FAILURE`.

A distinct testing root resolves Sandbox data; the primary root defaults to Production (server-side override described in the delivery document). Query parameters cannot change the environment. The GET reads local data only. Shared inventory refresh now prepares dated prices under admin authentication. Capacity gateways remain simulated and automatic preparation/listeners remain pending. Availability, reserve, reservation cancellation and book now use saved GYG data. Standard booking cancellation also uses saved data; the notify handler remains unchanged and log-only.

---

## 2. Reservations & bookings

### `POST /1/reserve/`

- [x] Implemented with saved GYG options and transactional inventory holds; locally checked 2026-09-13. [Reservation behavior and verification](../../doc/RESERVATION_ENDPOINT.md).

One request targets one saved option's supplier product ID. Shared and private booking items below illustrate alternative shapes; do not mix `ADULT` and `GROUP` in one request. Active identical retries replay the original hold. Expired/released attempts may create a fresh hold. Reservation cancellation is also implemented with saved data; booking also uses saved data. Standard booking cancellation is implemented as well.

Holds seats for at least 15 minutes (ours: 60).

**Request** → `ReserveRequest` / `ReserveData`

```json
{ "data": {
    "productId": "…",
    "dateTime": "2026-10-05T08:00:00+03:00",
    "bookingItems": [ { "category": "ADULT", "count": 2 },
                      { "category": "GROUP", "count": 1, "groupSize": 4 } ],
    "gygBookingReference": "GYG1B2D34GHI",
    "gygActivityReference": "12345"
} }
```

`BookingItemData`: `category` (string, a `TicketCategory` name), `count` (default 1),
`groupSize` (GROUP items only), `retailPrice` (book only).

**Response** `data` → `ReservedResponse`

```json
{ "data": { "reservationReference": "NJT-R-YNM6P7ET2UAQ",
            "reservationExpiration": "2026-09-07T13:12:29+00:00" } }
```

Errors: `NO_AVAILABILITY`, `INVALID_TICKET_CATEGORY` (+`ticketCategory` extra),
`INVALID_PARTICIPANTS_CONFIGURATION` (+`participantsConfiguration` / `groupConfiguration` extras). Repeated items of one category are merged (GetYourGuide sends one item per group); more groups than a private package hosts answer `INVALID_PARTICIPANTS_CONFIGURATION` with `groupConfiguration.max`. A retry that omits `gygActivityReference` is the same reservation, and an identical request whose hold was already booked gets the consumed reservation back so that `book` replays the confirmed booking. `reservationReference` is `NJT-R-` plus 12 symbols; `reservationExpiration` is rendered in UTC with the `+00:00` offset the contract asks for.

### `POST /1/cancel-reservation/`

- [x] Implemented with saved reservations and atomic shared/private claim release; checked locally 2026-09-13. [Rules and verification](../../doc/RESERVATION_CANCELLATION_ENDPOINT.md).

**Request** → `CancelReservationRequest` / `CancelReservationData`:
`gygBookingReference`, `reservationReference`, `gygActivityReference`.

**Response** `data` → `{}` (empty object). Re-cancelling is quietly OK.
Unknown references are no-ops within the selected environment. Ownership is checked for existing references, including repeats. Consumed reservations cannot be released as holds.
Errors: `VALIDATION_FAILURE` for malformed references; `INVALID_RESERVATION` for mismatched ownership or a reservation that was already booked (the code the contract lists for this call); `INTERNAL_SYSTEM_FAILURE` for operational failures. Unknown, expired or already released holds answer `{"data":{}}` because GetYourGuide sends this call routinely at expiry.

### `POST /1/book/`

- [x] Saved shared/private booking confirmation, checked locally. [Rules and verification](../../doc/BOOKING_ENDPOINT.md).

A valid retry of the same supplier reservation returns its original booking and tickets. A new reservation under the same GYG reference creates a separate amendment booking; the old booking remains committed until cancelled.

**Request** → `BookRequest` / `BookData`

```json
{ "data": {
    "productId": "…",
    "reservationReference": "NJT-R-…",
    "gygBookingReference": "GYG1B2D34GHI",
    "currency": "EUR",
    "dateTime": "2026-10-05T08:00:00+03:00",
    "bookingItems": [ { "category": "ADULT", "count": 2, "retailPrice": 2000 } ],
    "addonItems": [],
    "language": "en",
    "travelers": [ { "firstName": "John", "lastName": "Smith",
                     "email": "…", "phoneNumber": "…" } ],
    "travelerHotel": "Hilton",
    "comment": "…free text, can be thousands of characters…"
} }
```

`addonItems` are accepted and ignored: this supplier advertises no add-ons, so GetYourGuide never sells any. `travelers` usually carries only the lead traveller (`TravelerData`). Hotel, comments and requested language are persisted even when no hotel is given.

**Response** `data` → `BookedResponse`

```json
{ "data": { "tickets": [ { "category": "ADULT", "ticketCode": "…",
                           "ticketCodeType": "QR_CODE" } ],
            "bookingReference": "NJT-…" } }
```

`TicketLine`: `category` (`GygTicketCategory`), `ticketCode`, `ticketCodeType`
(`GygTicketCodeType`: TEXT, BARCODE_CODE39, BARCODE_CODE128, QR_CODE, DATA_MATRIX, EAN_13, ITF, AZTEC).
Errors: `INVALID_RESERVATION` for unknown, expired, released or mismatched holds (GetYourGuide then reserves again and retries; an identical retry replays the confirmed booking even under the new reservation, and the redundant hold is released); `INVALID_TICKET_CATEGORY`; `VALIDATION_FAILURE` for malformed requests or a cancelled-booking retry; `INTERNAL_SYSTEM_FAILURE` for operational failures. `retailPrice` and `currency` are recorded as sent, in any ISO 4217 code, and never fail the booking; a difference from the frozen quote is flagged on the booking for reconciliation. `bookingReference` is `NJT-B-` plus 12 symbols, within the contract's 25-character cap.

### `POST /1/cancel-booking/`

- [x] Implemented with saved shared/private bookings and atomic capacity release; checked locally 2026-09-13. [Rules and verification](../../doc/BOOKING_CANCELLATION_ENDPOINT.md).

**Request**: `CancelBookingRequest` / `CancelBookingData`: required `bookingReference`, `gygBookingReference`, and `productId` (the booked option supplier ID).

**Response** `data`: `{}` for the first successful cancellation. Matching repeats return `BOOKING_ALREADY_CANCELLED` with no further writes. Unknown/mismatched bookings return `INVALID_BOOKING`; recorded redemption returns `BOOKING_REDEEMED`; at/after the saved timed start returns `BOOKING_IN_PAST`. Malformed input returns `VALIDATION_FAILURE`; corrupt inventory or failed persistence returns `INTERNAL_SYSTEM_FAILURE`.

The booking, its claim and inventory-change entry are updated together. Shared seats/private resources are restored only for the frozen bucket. Confirmation/ticket history remains saved, and consumed reservations stay closed. No current catalog rules, refund window, price or sales cutoff are re-evaluated.

---

## 3. Products (self-mapping)

- [x] All four product endpoints use saved GYG options and were checked locally on 2026-09-13. [Eligibility, reference prices and verification](../../doc/SUPPLIER_PRODUCT_ENDPOINTS.md).

### `GET /1/suppliers/{supplierId}/products/`

Returns the configured supplier ID/name and all eligible option supplier IDs/titles. Parent activity UUIDs are not included. The complete list is assembled through stable keyset pages. An unknown supplier returns `INVALID_SUPPLIER`. Configured Sandbox drafts can be mapped; enabled lifecycle is required elsewhere. Archived, disabled, unnamed and incomplete options are excluded. Remaining seats and remote IDs do not control discovery.

### `GET /1/products/{productId}`

Returns saved option wording (title and description capped at 512 characters at a word boundary), falling back to parent content, the `destinationLocation` captured from the source excursion's city at draft creation (older drafts fall back to `app.getyourguide.destination.city`/`.country`), and participant limits. English is preferred within each Translated value, with a deterministic saved-language fallback. Individual options report participants per booking; GROUP options report groups per booking, which is how the contract defines `participantsConfiguration` for group products.

### `GET /1/products/{productId}/pricing-categories/`

Returns saved categories, inclusive ages and ticket bounds. GROUP uses separate groups-per-booking and participants-per-group limits. Positive prices are STANDARD with currency minor-unit RETAIL_PRICE. Zero-priced participants are FREE_TICKET_REQUIRED with no price lines.

Reference prices are from one earliest upcoming, fresh and revision-matched prepared departure within 400 days; schedule restrictions apply. No seasonal categories are mixed. Actual dated prices remain in get-availabilities. Missing/outdated preparation returns `INTERNAL_SYSTEM_FAILURE` with a refresh explanation; no fake/default prices are supplied.

### `GET /1/products/{productId}/addons/`

Valid configured options return `{"data":{"addons":[]}}` because add-on selling is not supported. This endpoint validates the saved option; it no longer advertises certification add-ons. `addonItems` on `book` are ignored.

All option endpoints reject parent UUIDs, unknown, wrong-environment and ineligible IDs with `INVALID_PRODUCT`. The existing authentication/environment selection applies. These GET requests do not prepare prices, call catalog gateways or write inventory.

---

## 4. Notifications

### `POST /1/notify/`

Their webhook. The one type acted on is `PRODUCT_DEACTIVATION`; anything else — and any
unknown product — is logged and acknowledged (a webhook is never the place to argue).

**Request** → `NotificationRequest` / `NotificationData`

```json
{ "data": {
    "notificationType": "PRODUCT_DEACTIVATION",
    "description": "…",
    "supplierName": "NotJustTours", "integrationName": "NotJustTours",
    "dateTime": "2026-09-01T10:00:00+02:00",
    "productDetails": { "productId": "…", "gygTourOptionId": "987654",
                        "tourOptionTitle": "…" },
    "notificationDetails": { "failedRequestType": "reserve",
                             "deactivationTimestamp": "…", "gygBookingReference": "…",
                             "travellers": "…", "errorType": "…",
                             "errorMessageReceived": "…",
                             "vacanciesReceivedAfterGetAvailability": "…",
                             "activityStartTime": "…", "activityTimeZone": "…" }
} }
```

(`NotifiedProduct` / `DeactivationDetails`.) With the module slimmed to web + gateways there is
no product state to flip: EVERY notification is logged and acknowledged, which also keeps the
hardcoded self-test products alive through the portal's webhook test.

**Response** `data` → `{}` (empty object).

---

## Error answer, for reference

```json
{ "errorCode": "INVALID_PARTICIPANTS_CONFIGURATION",
  "errorMessage": "11 participants are outside 1..10",
  "participantsConfiguration": { "min": 1, "max": 10 } }
```

Always HTTP 200; the extras (`ticketCategory`, `participantsConfiguration`,
`groupConfiguration`) appear only on the codes that define them.
