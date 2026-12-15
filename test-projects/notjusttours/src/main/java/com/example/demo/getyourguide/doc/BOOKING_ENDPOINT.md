# Supplier booking confirmation

- [x] `POST /1/book` — saved shared/private booking confirmation, checked locally on 2026-09-13.

GYG calls this after reserving and completing its customer booking. This confirms the saved hold immediately and returns stable supplier booking/ticket references. It is not an on-request supplier approval step. See [GYG supplier endpoint contract](https://integrator.getyourguide.com/documentation/supplier_endpoints) and [booking retries](https://integrator.getyourguide.com/documentation/overview).

## Request and response

```json
{"data":{
  "productId":"gyg-option-id",
  "reservationReference":"NJT-R-saved",
  "gygBookingReference":"GYG-EXAMPLE",
  "dateTime":"2026-10-31T04:30:00+02:00",
  "currency":"USD",
  "bookingItems":[{"category":"ADULT","count":2,"retailPrice":12415}],
  "language":"en",
  "comment":"Meeting point request"
}}
```

`productId` identifies the reserved option. Prices are per category ticket, in currency minor units. A private item uses `GROUP`, count 1 and its reserved `groupSize`; the price covers the whole group once. Optional travelers, hotel, comment and requested language are persisted, including comments/language when no hotel is provided. A language value does not select or change the reserved option.

Success is HTTP 200 with `data.bookingReference` and `data.tickets` (category, ticketCode, ticketCodeType). Shared bookings receive one ticket per participant; private bookings receive one GROUP ticket per booked resource. Codes are generated once, persisted as QR_CODE values and replayed on retries. No image/PDF voucher is generated here.

## Implemented rules

- Existing Basic authentication and server-selected environment apply. A distinct testing root selects Sandbox; request parameters cannot change it.
- `ConfirmOptionBooking` implements UC-14 using the domain repositories. It locks the frozen pool, reservation and inventory consistently with reserve, release and expiry operations.
- Required option and GYG booking references, exact departure instant, categories, quantities and group size must match the held snapshot. An optional supplied GYG activity reference must also match. Reordered items and equivalent UTC offsets are accepted.
- Price-acceptance policy: `currency` and `retailPrice` are taken as sent, in any ISO 4217 code, and recorded next to the frozen quote (`suppliedPrice` on the booking snapshot, flagged `deviates` when the currency, the total or a category unit differs). The Supplier API forbids failing a booking because of the received retail price; the accepted price stays the frozen reservation quote and deviations are logged for reconciliation.
- Retry model: GetYourGuide retries an unanswered booking every ten minutes and reserves again once the hold has expired. A confirmed booking is replayed by its GYG booking reference and identical option, departure and party, even when the request names a newer reservation; that redundant hold is released. Changed details are the booking-change flow and produce a new booking. `bookingReference` is `NJT-B-` plus 12 symbols, within the contract's 25-character cap.
- A valid active hold is honoured despite later price, cutoff, schedule, source-readiness or pool-pause changes. Booking does not query catalog data, reprice, or take seats a second time.
- Booking, stable tickets, consumed reservation, confirmed capacity claim and inventory-change entry commit together. Any persistence failure rolls back the complete transaction.
- Valid retries return the original reference, tickets and operational snapshot, including after the original hold expiry or application restart. Changed commercial identity is rejected before replay. A cancelled booking cannot be confirmed again.
- Concurrent confirmations create one booking. Confirmation and reservation cancellation cannot both succeed for the same hold. Cancelling a consumed reservation cannot release booked capacity.
- A new reservation under an existing GYG booking reference can create a distinct amendment booking. The original remains committed until explicitly cancelled.
- Unconfirmed expired/released holds cannot be booked. Missing or corrupt claim data fails without creating an unbacked booking.
- Add-ons are not supported: `addonItems` are ignored and never persisted because `/addons` advertises none. Missing, null or empty arrays are equally fine.

## Error mapping

| Condition | GYG error code |
|---|---|
| Unknown, expired or released hold without an identical confirmed booking; mismatched option, GYG references, departure or party | `INVALID_RESERVATION` |
| Known category not offered by reserved option | `INVALID_TICKET_CATEGORY` with `ticketCategory` |
| Malformed request or a cancelled-booking retry | `VALIDATION_FAILURE` |
| Missing/corrupt held inventory, persistence or unexpected failure | `INTERNAL_SYSTEM_FAILURE` |

These use the HTTP-200 GYG error envelope. A book error does not cancel a paid customer booking at GYG; operations/recovery handling remains necessary before production rollout.

## Verification and limits

65 focused automated tests passed across two runs: shared reserve/release/book PostgreSQL flows (28), private PostgreSQL flows (15), booking wire contract (5), reservation cancellation wire (5), reserve wire (5), availability wire (3), legacy cancellation regression (2), and module boundaries (2). Coverage includes concurrent retries, book/cancel races, transaction rollback, frozen prices, group capacity, amendments, cancelled retries and compatibility with old booking snapshots lacking requested language.

Eight live local API scenarios passed against Docker: invalid request/price preservation, authentication/environment isolation, shared confirmation, stable retries and consumed-hold protection, concurrent confirmation, amendments, released/malformed rejection and private group resource isolation. The four generated test bookings were cancelled through the existing local cancellation handler; temporary holds were released and original pool settings restored. History remains saved.

No new database migration or frontend changes are required. Domain objects remain annotation-free and no business-module Java dependencies were introduced. Real source capacity coordination/listeners and remote availability delivery remain simulated/deferred. QR ticket redemption and platform fulfilment are not implemented by this endpoint. Local verification does not constitute GYG production certification.

**Update: [standard booking cancellation is implemented and locally checked](BOOKING_CANCELLATION_ENDPOINT.md).** It now cancels these saved bookings through the standard supplier API.
