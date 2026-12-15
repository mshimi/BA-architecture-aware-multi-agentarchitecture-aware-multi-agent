# getyourguide — the module

_Created 2026-08-19, moved off main 2026-08-24, REBUILT onto main 2026-09-07 under the owner's sandbox
rule: this module imports NO other business module (`allowedDependencies = "shared"`, enforced by the
module graph), writes nothing into any platform system, defines and implements every port internally, and
reads the platform only through its public storefront HTTP API over loopback. Its tables come from
`V24__getyourguide.sql`. This page records what the module is for, its shape, the decisions taken, where
onboarding stands, and the accepted consequences of the sandbox._

## Purpose

NotJustTours as a **GetYourGuide supplier system**: GetYourGuide (GYG) calls us for availability, prices, reserve /
book / cancel; we call GYG to push availability changes and redeem tickets. Endpoint-by-endpoint reference, SLA
and error codes: [`docs/integrations/getyourguide-supplier-api.md`](../../../../../../../../docs/integrations/getyourguide-supplier-api.md)
(repository root).

## Decisions already taken (owner, 2026-08-19)

- **One GYG supplier account = NotJustTours** (not one account per supplier). In GYG's integrator portal the
  system type is therefore "custom system built for a single supplier"; product configurations to certify are
  **Time point for Individuals** and **Time point for Groups** (no time-period / opening-hours products).
- **Transfer requirement vs GYG's fixed-price checkout**: GYG sends only `productId + dateTime + categories`
  (+ free-text `travelerHotel`), so zone-dependent transfer pricing is pre-baked into **one GYG option per
  pickup-zone group** (price includes that zone's transfer; UNAVAILABLE → meeting-point option only; OPTIONAL →
  meeting-point option + per-zone pickup options). The zone comes from the `productId`; the hotel text is an
  operational hint matched against our hotel master, never a pricing input, and a mismatch is flagged, not
  rejected.
- **`productId` shape**: `<excursionId>:<variant>[:zone=<zoneId>]` — stable, ≤ 255 chars, no `%`.
- **Test configuration on GYG's side**: Host `api.notjusttours.com`, Port `443`, Path `/gygtest` → GYG calls
  `https://api.notjusttours.com/gygtest/1/…`. The adapter therefore mounts under a **configurable base path**,
  and traffic on the test path must be isolated from live data (own channel/source, no supplier mails, no
  vouchers, no revenue). GYG's sandbox for *our* outbound calls: `https://supplier-api.getyourguide.com/sandbox/1/…`.
- Credentials: the pair GYG issued to us lives outside the repo (owner's config folder); the pair GYG uses to
  call us is ours to define and will be a secret in the deployment env, checked by this module's own Basic-auth
  chain.

## Onboarding state

| Step (integrator portal) | State |
|---|---|
| Testing configuration (host/port/path, our Basic-auth pair, system type, product configs) | entered by owner |
| Test GetYourGuide endpoints — `PUSH_AVAILABILITY`, `PUSH_AVAILABILITY_WITH_PRICE` | **passed 2026-08-19** (sandbox answered 202 for both) |
| Deals over API / Supplier registration over API | intentionally not run (optional features we don't use) |
| Self-testing of *our* endpoints (time point individuals, time point groups) | everything built; to run it: create the four `gyg-*` secrets + deploy with the updated `docs/deployment/backend-env.yaml` (`GYG_BASE_PATH=/gygtest`, sandbox outbound URL, `GYG_CERTIFICATION_ENABLED=true`), then run both test configurations against the hardcoded certification products below — no real excursion or manual registration needed |
| Production configuration / credentials | after self-testing |

### Certification with the hardcoded test products

With `app.getyourguide.certification.enabled=true` (`GYG_CERTIFICATION_ENABLED`), the module seeds two fixed
self-test products at startup and answers their availability from a synthetic calendar
(`CertificationCalendarGateway`, a `@Primary` decorator: 08:00 and 14:00 daily, 10 seats each, and the
**20th–27th of every month closed** — no departures — so the portal's "dates NOT available" field always has
a real range to name; everything non-certification still goes to the real storefront gateway). Reserve /
book / cancel run through the real use cases and the real `gyg_*` tables, so a test booking genuinely lowers
the vacancies the next `get-availabilities` reports. Every availability line also carries Price over API
(`currency` + `pricesByCategory.retailPrices`, from the product's price list — this holds for ALL products,
not just certification), so both portal modes work: "Availability only" and "Availability and price".
Off (the default), neither the products nor the synthetic calendar exist.

What to paste into the portal's product form:

| Portal field | Individuals run | Groups run |
|---|---|---|
| Valid product ID | `00000000-0000-4000-8000-000000000001:cert-individual` | `00000000-0000-4000-8000-000000000002:cert-group` |

A third product exists for the ADDONS_OVER_API feature test:
`00000000-0000-4000-8000-000000000003:cert-addons` (per individual, same synthetic calendar, fixed
add-ons FOOD "Lunch box" 5.00 EUR + TRANSPORT "Hotel pickup" 10.00 EUR). Real products keep
answering an empty add-ons list; bookings carrying `addonItems` are accepted and the add-on data is
not persisted — NJT sells no add-ons, this exists to satisfy the feature test.

| Price set up | Price per individual (ADULT 20.00 EUR, CHILD 10.00 EUR) | Price per group (160.00 EUR, 1–8 people) |
| Configure automatically | Availability and price (or Availability only) | Availability and price (or Availability only) |
| Product timezone | Africa/Cairo | Africa/Cairo |
| Dates available | a future 1st–19th, e.g. next month's `01` to `19` | same |
| Dates NOT available | that month's `20` to `27` (the calendar's monthly blackout) | same |

Seeding is idempotent (an existing id is left untouched), and the fake ids make the test bookings trivially
identifiable in `gyg_bookings` / `gyg_reservations` for clean-up after certification.

## Layout (slimmed 2026-09-07 by owner decision: WEB + GATEWAYS ONLY)

The domain, infrastructure (repositories), application (use cases) and queries layers were removed
entirely. The module now consists of the inbound web layer answering GetYourGuide directly from three
hardcoded self-test products, the security chain, the configuration, and the gateways. No database —
the `gyg_*` tables V24 created sit unused (the applied migration stays untouched, per house rule);
`create.sql` was regenerated without them.

```
getyourguide/
├─ package-info.java   @ApplicationModule(allowedDependencies = "shared") — enforced by ModularityTests
├─ docs/README.md
└─ internal/
   ├─ config/          GygProperties (base-path, test surface, inbound/outbound pairs, catalog base-url,
   │                   certification flag, availability.by-category flag; push settings currently unused)
   ├─ security/        GygInboundSecurityConfig — SecurityFilterChain @Order(3) for both inbound roots:
   │                   HTTP Basic (production pair OR testing pair, constant-time), stateless, failures
   │                   answered as HTTP 200 + AUTHORIZATION_FAILURE
   ├─ external/        ExcursionCalendarGateway (port) + StorefrontCalendarGateway (loopback HTTP to our
   │                   public storefront API) + CertificationCalendarGateway (@Primary decorator: the three
   │                   reserved excursions get the synthetic daily calendar when certification.enabled —
   │                   08:00 + 14:00, 10 seats, 20th–27th of every month closed);
   │                   GygSupplierApiClient (port) + HttpGygSupplierApiClient (outbound: notify-availability-
   │                   update, redeem, reactivate — currently uncalled, kept as the gateway to their API)
   └─ web/
      ├─ inbound/      the four controllers (products, availability, booking, notification) answering
      │                DIRECTLY from CertificationProducts (the three hardcoded self-test products as plain
      │                data) and CertificationBookingStore (in-memory holds + bookings: idempotent book per
      │                reservation, booking-change = new reservation → new booking, cancel refusal
      │                BOOKING_ALREADY_CANCELLED); GygInboundExceptionAdvice (VALIDATION_FAILURE /
      │                INTERNAL_SYSTEM_FAILURE only — the contract codes are answered by the controllers);
      │                ENDPOINTS.md (the full endpoint reference)
      │  ├─ request/   one class per request shape + GygRequestParser (requireData/requireText/
      │  │            parseDateTime/format)
      │  └─ response/  one class per response shape + the wire enums + the GygResponse envelope
```

Consequences accepted with the slim-down: nothing is persisted (a restart forgets test holds and
bookings — fine for portal tests, min-instances=1 keeps one memory), availability never decrements
(the synthetic calendar's figures are the answer), the webhook only acknowledges, and there is no
availability push — the outbound client exists but nothing drives it. Real products, real bookings and
any admin surface are a future rebuild on top of this web layer.


### Endpoints built

Full request/response reference with JSON examples:
[`../internal/web/inbound/ENDPOINTS.md`](../internal/web/inbound/ENDPOINTS.md).

GetYourGuide → us (`${app.getyourguide.base-path}/1`, Basic auth, every answer HTTP 200 with `data` XOR `errorCode`):

| Endpoint | Answer |
|---|---|
| `GET /suppliers/{supplierId}/products/` | live products `{supplierId, supplierName, products[{productId, productTitle}]}`; `INVALID_SUPPLIER` for any other id |
| `GET /products/{productId}` | `{supplierId, productTitle, productDescription, destinationLocation{city,country}, configuration{participantsConfiguration}}` |
| `GET /products/{productId}/pricing-categories/` | `{pricingCategories[{category, min/maxTicketAmount, groupSizeMin/Max, ageFrom/To, bookingCategory, price[{RETAIL_PRICE, price, currency}]}]}` |
| `GET /products/{productId}/addons/` | `{addons: []}` |
| `GET /get-availabilities/?productId&fromDateTime&toDateTime` | `{availabilities[{dateTime (local+offset, seconds), productId, vacancies, cutoffSeconds, openingTimes?}]}` — sold out / past cut-off = 0, minus this integration's own holds + bookings, unlimited = 5000, per-group products count groups, excursion not live = `[]`; no prices pushed yet |
| `POST /reserve/` `{data{productId, dateTime, bookingItems[{category,count,groupSize}], gygBookingReference, gygActivityReference}}` | `{reservationReference, reservationExpiration}` (60-min hold) · INVALID_PRODUCT / INVALID_TICKET_CATEGORY (+ticketCategory) / INVALID_PARTICIPANTS_CONFIGURATION (+participantsConfiguration[, groupConfiguration]) / NO_AVAILABILITY / VALIDATION_FAILURE |
| `POST /cancel-reservation/` `{data{gygBookingReference, reservationReference}}` | `{}` — quiet when already released; unknown / other booking / already booked = VALIDATION_FAILURE |
| `POST /book/` `{data{productId, reservationReference, gygBookingReference, currency, dateTime, bookingItems[+retailPrice], travelers[], travelerHotel, language, comment}}` | `{tickets[{category, ticketCode, ticketCodeType}], bookingReference}` — a retry (same gygBookingReference + reservation) returns the same; new reservation under a known gygBookingReference = new booking (change flow) · INVALID_RESERVATION / INVALID_PRODUCT / VALIDATION_FAILURE (contradicts the reservation) |
| `POST /cancel-booking/` `{data{bookingReference, gygBookingReference, productId}}` | `{}` · INVALID_BOOKING · BOOKING_REDEEMED / BOOKING_IN_PAST / BOOKING_ALREADY_CANCELLED |
| `POST /notify/` `{data{notificationType: PRODUCT_DEACTIVATION, productDetails{productId, gygTourOptionId}, notificationDetails{…}}}` | `{}` — product → DEACTIVATED_BY_GYG, option id learned; unknown product / type acknowledged |

Us → GetYourGuide (`app.getyourguide.outbound.base-url`, Basic auth with their pair): `POST /1/notify-availability-update`
(the outbox: a push per product with its due slots, 202), `POST /1/redeem-booking` (RedeemBookingUseCase),
`PATCH /1/products/{optionId}/activate` (ReactivateProductUseCase). Deals and supplier registration: not used.

Admin endpoints: REMOVED 2026-09-07 (owner decision), followed by the domain/application/queries
layers on the same day — see Layout.

Tests (web layer + gateways only): GygInboundProductsControllerTest, GygInboundAvailabilityControllerTest,
GygInboundBookingControllerTest (reserve → book → idempotent retry → cancel, change flow, every error
code), GygCertificationFlowTest, GygAvailabilityByCategoryTest, GygTestSurfaceTest,
CertificationCalendarGatewayTest, StorefrontCalendarGatewayTest, HttpGygSupplierApiClientTest —
plus ModularityTests.

### Admin console (frontend repo)

Not rebuilt, and its backend endpoints were removed 2026-09-07 — a future console needs a newly designed
admin surface on top of the module's use cases and queries first. (The old console's code survives only in
the frontend repo's dangling commits.)

### Deployment

`docs/deployment/backend-env.yaml` carries `GYG_BASE_PATH=/gygtest`, `GYG_SUPPLIER_ID/NAME`,
`GYG_OUTBOUND_BASE_URL` (sandbox while certifying) and `GYG_PUSH_ENABLED`; the two Basic-auth pairs are the
Secret Manager secrets `gyg-inbound-username/-password` (what we typed into their portal) and
`gyg-outbound-username/-password` (what they issued us), wired in the deploy command of `02-backend-cloud-run.md`.

### The sandbox, by owner directive (2026-09-07)

First rule: the module imports no other business module (`allowedDependencies = "shared"`) and reads the
platform only over its public storefront HTTP API. Second rule (same day, later): web + gateways ONLY —
no domain, no repositories, no use cases. Holds and bookings of the portal self-tests live in memory and
are never NJT bookings; nothing touches any platform system or table. When real GetYourGuide selling is
wanted, the core layers get rebuilt behind this unchanged web surface.

### Known compromise — the calendar over loopback HTTP

The catalog publishes no in-process port for its rate calendar (only `BookingPricing`, the card and the snapshot).
Under the rule "nothing outside this module", `StorefrontCalendarGateway` therefore calls our own public
`/api/public/live-excursions/{slug}/calendar` over `app.getyourguide.catalog.base-url` (default loopback
`http://127.0.0.1:${server.port}`). It is isolated behind `ExcursionCalendarGateway`; the right fix is a small
public port in `catalog` (departures + remaining seats + per-category NET prices for an excursion and date range),
after which this adapter is replaced one-for-one and price-over-API becomes possible.

Contracts to honour from the spec: always HTTP 200 with `data` XOR `errorCode`; ignore unknown JSON fields;
`reserve` hold ≥ 15 min (60 recommended) and bookable past cut-off while the hold stands; `get-availabilities`
returns `vacancies: 0` rather than `NO_AVAILABILITY`; prices in minor units, `pricesByCategory: {retailPrices:
[{category, price}]}`; response-time targets p95 ≤ 3 s (availability) / 4 s (book), 15 s soft / 27 s hard limit.

## Dependencies (enforced)

`getyourguide → shared` and nothing else — `@ApplicationModule(allowedDependencies = "shared")` on the
package makes the module graph fail the build on any other import. Nothing depends on `getyourguide`.
