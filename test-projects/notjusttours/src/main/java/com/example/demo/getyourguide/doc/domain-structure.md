# GetYourGuide module — proposed domain structure

Date: 2026-09-07  
Status: Design baseline; domain structures and repositories now exist. Business behavior remains planned.  
Target module: `com.example.demo.getyourguide`

> Current status (2026-09-08): see the [module index](README.md) and [admin stories](ADMIN_USER_STORIES.md). Later admin decisions refine this baseline, especially selective content copying and source-derived commercial configuration.

## 1. Purpose and scope

Give administrators a GetYourGuide-specific catalog without changing the existing NotJustTours `Excursion`, `ExcursionCommercials`, or `LiveExcursion` models.

An administrator creates a local GYG product representing an activity listing. The product contains selectable options. Each option references exactly one existing excursion and defines the particular configuration offered through GetYourGuide, such as pickup area, meeting-point attendance, or guide language.

This document separates accepted mapping requirements from proposed implementation decisions. Creating local records does not itself create or publish the corresponding listing on GetYourGuide. Remote listing setup and connection remain separate operations.

### Accepted mapping requirements

- One local GYG product contains one or more options when enabled; an incomplete draft may contain none.
- One option maps to exactly one excursion configuration.
- One option can offer multiple start times on each operating day, all under the same supplier product ID. A date with no departures need not offer a start time.
- One excursion may supply multiple options.
- Different excursions may supply options within the same product when they represent suitable variations of one activity.
- All new channel domain objects belong to the GetYourGuide module.
- Existing excursion aggregates remain unchanged.

### Proposed initial scope

- Time-point activities, with individual or group ticketing.
- One GYG supplier account representing NotJustTours; this is distinct from an excursion's operating supplier.
- Explicit GYG inventory allotments, separate from the NotJustTours booking ledger.
- GYG reservations and bookings remain in this module. No automatic platform payments, vouchers, supplier messages, or fulfilment records.
- Remote listing creation, opening-hours admission, arbitrary bundles of excursions, and shared platform inventory are outside the initial scope.

These operational choices preserve the existing isolation boundary. They must not be mistaken for capabilities already implemented.

## 2. Current code versus proposed design

The current `CertificationProducts` class describes hardcoded certification fixtures, and `CertificationBookingStore` stores test reservations and bookings in memory. They are not the proposed production domain.

Some existing module documentation describes an older persistent domain that has since been removed. This proposal does not rely on those historical classes or tables being active.

The current module declaration permits only `shared` dependencies. `StorefrontCalendarGateway` reads public storefront endpoints over HTTP. Its `ExcursionCalendarGateway` contract exposes excursion identity/type and departures/seats, but not the complete category, transfer, or supplier-NET pricing information this design needs.

## 3. Ubiquitous language and identity

| Term | Meaning |
|---|---|
| GYG product | Our local representation of an activity listing; owns its options. |
| GYG option | A specific selectable offer backed by one excursion configuration. |
| Source excursion | The existing NotJustTours excursion referenced by stable UUID. |
| Option configuration | Pickup/meeting-point, language, ticketing, pricing, and capacity-consumption choices. |
| Option schedule policy | Which of the source excursion's dated departures this option offers. |
| Option departure | One occurrence of an option at a particular date and start time in the activity's time zone. |
| Supplier product ID | The stable string sent as `productId` in the GYG Supplier API. Identifies an **option**, not its parent product. |
| Remote activity ID | GetYourGuide's identifier for its activity listing. |
| Remote option ID | GetYourGuide's identifier for its option. |
| Inventory pool | A GYG allotment shared by options drawing on the same capacity. |
| Reservation | An expiring claim against inventory for a specific option revision and departure. |
| Booking | The confirmed channel commitment and ticket record resulting from a reservation. |

Keep local product ID, local option ID, supplier product ID, remote activity ID, and remote option ID separate. An external ID may be absent while onboarding.

`LiveExcursion.id` is never a mapping key: a removed live row may be replaced with a new row. Use the underlying `excursionId`. Slugs are lookup/display information, not domain identity.

## 4. Aggregate boundaries

```mermaid
flowchart TD
    P["GygProduct · aggregate root"] --> O["GygOption · owned entity"]
    O --> C["ExcursionMapping + OptionConfiguration · value objects"]
    C --> S["OptionSchedulePolicy · value object"]
    S -. "resolves many dated occurrences" .-> D["OptionDeparture · read value"]
    C -. "UUID reference only" .-> E["Existing Excursion · external aggregate"]
    O -. "pool reference" .-> I["GygInventoryDay · aggregate root"]
    R["GygReservation · aggregate root"] -. "immutable option snapshot" .-> O
    R -. "claim reference" .-> I
    B["GygBooking · aggregate root"] -. "reservation reference" .-> R
```

### 4.1 GygProduct — aggregate root

The product owns a bounded collection of option entities. Administrators change the product and its options through this root. There is no separate write repository for `GygOption`.

This boundary keeps parent lifecycle, option ownership, and configuration changes consistent. Availability reads use projections rather than loading this aggregate for every departure.

**Fields**

- `UUID id`, optimistic-lock `version`.
- `ProductContent content`: channel title, description, media references, and optional editorial overrides.
- `ProductState state`: `DRAFT`, `ENABLED`, `DISABLED`, `ARCHIVED`.
- Optional `RemoteActivityLink remoteActivity`.
- Owned `List<GygOption> options`.
- Creation/update audit.

`ENABLED` means locally eligible to serve connected options; it is not proof of remote publication. Product content is channel editorial data and does not overwrite source excursion content. Administrators explicitly choose or edit shared product content instead of implicitly merging unrelated source descriptions.

**Behavior**

`draft`, `editContent`, `addOption`, `reviseOption`, `disableOption`, `linkRemoteActivity`, `linkRemoteOption`, `recordRemoteDeactivation`, `enable`, `disable`, `archive`.

**Invariants**

- Every option belongs to exactly one product.
- Option IDs and supplier product IDs are immutable.
- Enabling requires complete product content and at least one ready option.
- A disabled or archived product accepts no new reservations.
- Archiving retains identity, mappings, and booking history; it does not cancel existing commitments.
- Linking and readiness checks must not claim that GYG has published or accepted the listing.
- Product eligibility is computed with option eligibility; it is not maintained by copying parent status into every child.

### 4.2 GygOption — entity owned by GygProduct

**Fields**

- `UUID id` and immutable `SupplierProductId supplierProductId`.
- `String title`, optional option description.
- `OptionState state`: `DRAFT`, `ENABLED`, `DISABLED`, `ARCHIVED`.
- `long configurationRevision`.
- `ExcursionMapping mapping`.
- `OptionConfiguration configuration`.
- Optional `RemoteOptionLink remoteOption`.
- `RemoteConnectionState`: `UNLINKED`, `LINKED`, `DEACTIVATED`.

**Value objects**

| Value object | Responsibility |
|---|---|
| `ExcursionMapping` | Stable source excursion UUID. No JPA association or import of catalog internals. |
| `Attendance` | Explicit `MeetingPoint` or `PickupZoneGroup`; no ambiguity from null fields. |
| `PickupZoneGroup` | Allowed source area/transfer references and a validated common commercial configuration. |
| `LanguageSelection` | Optional fixed guide language; validate that the source can actually deliver it. |
| `OptionSchedulePolicy` | Inherit all source departures, or select a validated subset of source start times/date ranges. One option may expose several starts on the same day. |
| `TicketingPolicy` | Individual versus group sale, supported categories, age bounds, participant/group constraints. |
| `RetailPricingPolicy` | Channel currency and explicit rule for complete GYG retail prices, including selected transfer. |
| `InventoryBinding` | Pool ID and capacity consumption rules; multiple options may share the pool. |
| `SourceEligibilityPolicy` | Whether source storefront visibility is required; initial gateway supports storefront-dependent eligibility only. |
| `RemoteOptionLink` | Remote option ID and connection audit. |

**Invariants and edit rules**

- Exactly one source excursion and one unambiguous attendance configuration.
- Required pickup cannot be mapped to meeting-point attendance.
- A pickup group is valid only when its included areas can honor the same advertised price and option promise. Equal prices alone are insufficient.
- Hotel free text supplies operational information; it never chooses the priced pickup zone.
- Categories must deterministically map to source pricing. Unrepresentable age bands or group formulas block readiness instead of silently approximating prices.
- Complete retail pricing includes transfer and has explicit rounding/currency rules. Supplier NET is not retail.
- A source language or duration cannot be invented as a channel override when the excursion cannot deliver it.
- Start time is not part of option identity. Multiple daily starts share the option's supplier product ID; a reservation selects one dated occurrence.
- Routine price/configuration edits increment the revision. A materially different excursion, attendance promise, or ticketing meaning requires a new option and supplier product ID once connected or used.
- Remote deactivation closes new sales while retaining cancellation and existing-reservation processing.
- Readiness is a report of missing/invalid configuration, not another competing lifecycle enum.

#### Multiple start times within one option

GetYourGuide explicitly permits multiple starting times for one option and requires the same supplier `productId` to answer for all of them. Do not create a new option merely because a departure starts later in the day. See the [Product ID definition](https://integrator.getyourguide.com/documentation/overview).

The domain relationship is `GygProduct -> GygOption -> OptionSchedulePolicy -> many dated OptionDeparture values`. An option does not hold one fixed departure, and its aggregate does not store an unbounded collection of every future occurrence.

Proposed schedule policy variants:

- `InheritSourceDepartures`: expose every eligible departure generated by the mapped excursion's schedules.
- `RestrictSourceDepartures`: expose a configured subset, such as `08:00` and `14:00`, optionally limited by dates. This filters real source departures; it cannot manufacture a time absent from the source schedule.

The source remains responsible for recurrence, seasons, and operating dates. Availability queries intersect source departures with the option policy, source eligibility, pricing, sales cutoff, and inventory. A configured start time does not imply that the tour runs at that time every day.

`OptionDeparture` is an immutable resolved read value containing the option ID, configuration revision, activity-local date/time, zone and offset, source departure reference, inventory bucket reference, cutoff, calculated retail prices, and current vacancies. It is not a separate catalog aggregate. Snapshot the selected occurrence and its source/inventory references when reserving and booking.

Example: the same Cairo/Hurghada option offers these occurrences on an illustrative operating day:

| Supplier product ID | Local date | Start time | Meaning |
|---|---|---|---|
| `cairo-grand-hurghada` | 2026-10-10 | 02:00 | First departure of this option |
| `cairo-grand-hurghada` | 2026-10-10 | 03:00 | Second departure of the same option |

The availability adapter emits one entry per occurrence with the same `productId` and a different offset-bearing `dateTime`. The customer's reservation identifies the chosen occurrence through `productId + dateTime`; that pair identifies the offer occurrence, not the reservation itself. Prices, cutoffs, and vacancies are resolved per occurrence rather than assumed equal across the day.

Capacity may be independent per departure or shared across the day through `GygInventoryDay`. Selling the 02:00 departure reduces 03:00 capacity only when their inventory binding shares a pool. If pickup options represent the same physical departure with different pickup timing, they must resolve to the same underlying inventory bucket; do not split inventory solely by the displayed time.

Keep hotel pickup windows distinct from the option's advertised activity start. The initial design uses the source activity start; any future pickup-specific time conversion requires an explicit, validated source-departure mapping.

Changing future start-time selection increments the option configuration revision without changing its supplier product ID. Existing reservations and bookings retain their selected occurrence and must remain addressable even when that time is no longer offered for new sales.

### 4.3 GygInventoryDay — aggregate root

Represents one inventory pool on one local activity date. A day boundary accommodates capacity shared across multiple departure times.

**Identity and fields**

- Unique `(environment, poolId, localDate)`; optimistic-lock version.
- Activity `ZoneId`.
- Capacity policy: per-departure buckets or one day-wide pool.
- Allocated capacity and capacity unit: `PERSON` or `GROUP`.
- Claims identified by reservation/booking references, with departure, quantity, expiration, and state.

**Behavior**

`configureAllotment`, `claim`, `release`, `confirmClaim`, `releaseConfirmedClaim`, `expireClaims`, `remaining`.

**Invariants**

- Capacity never becomes negative; expired or released claims do not consume it.
- Options sharing a bus/allotment use the same pool, even when their prices or pickup areas differ.
- An allotment reduction cannot fall below existing commitments; close new sales or reject the edit.
- Group vacancies are group units. Do not convert arbitrary seat totals into available groups without an explicit operational rule.
- Expiration is checked during availability and writes; correctness does not depend on a cleanup job running on time.
- Claims have a bounded lifecycle and are retired/archived after their operational retention period, avoiding an indefinitely growing aggregate.

Initial inventory is a dedicated GYG allotment. The supplier/admin is responsible for separating it from storefront allocation. Reading storefront seats and subtracting GYG claims is **not** a substitute for atomic shared-channel inventory.

Shared NotJustTours/GYG capacity is a later adapter to an authoritative platform reservation API. That may require an additional catalog port and a changed module dependency policy, although existing excursion aggregates can remain unchanged.

### 4.4 GygReservation — aggregate root

**Fields**

- Local ID and unique supplier reservation reference.
- GYG booking/activity references when provided.
- `OptionSnapshot`: product/option IDs, supplier product ID, revision, source excursion, attendance, ticketing, pricing basis, and inventory binding.
- `Departure`: local date/time, activity zone, resolved UTC offset/instant.
- Participants, inventory claim reference, creation time, `expiresAt`.
- State: `HELD`, `CONSUMED`, `RELEASED`, `EXPIRED`.

**Behavior and invariants**

- Create a hold only after configuration, priceability, source eligibility, and capacity validation.
- Initial reservation duration: 60 minutes, satisfying the documented minimum of 15 minutes.
- Consume once; release/expire once. Retries cannot allocate capacity twice.
- An unexpired hold remains confirmable past the normal sales cutoff. Disabling an option prevents new reservations but does not silently invalidate already promised holds.
- Never use `gygBookingReference` alone as reservation identity: amendments reuse it.
- Detect supported retries using a documented request identity/fingerprint scoped to the booking reference, option revision, departure, and participant configuration. Conflicting request reuse is not a successful retry. Final wire behavior must be verified against the certification flow.

### 4.5 GygBooking — aggregate root

**Fields**

- Local ID, unique supplier booking reference, reservation ID/reference.
- GYG booking/activity references.
- Immutable sold configuration, departure, participant and accepted price snapshots.
- Traveler/contact/pickup details necessary for the channel booking.
- Issued ticket value objects with category, code, and code type.
- State: `CONFIRMED`, `CANCELLED`; redemption tracked explicitly per ticket.
- Confirmation/cancellation audit.

**Behavior and invariants**

- Exactly one booking per reservation; retries return the same booking and tickets.
- A new reservation under an existing GYG booking reference may create a new booking for an amendment. The old booking remains independently cancellable.
- Confirmation validates the request against the held snapshot, not the option's latest revision.
- Ticket quantities/categories follow the accepted participant configuration or a permitted collective-ticket configuration.
- Cancellation releases inventory once. Local idempotency and the external response code for an already-cancelled booking are separate concerns.
- Cancel/redeem rules use the booking snapshot and channel contract, not a later edit to the excursion's policies.
- No payment or platform fulfilment side effects are implied by channel confirmation.

## 5. Application services and transaction boundaries

Domain methods validate local rules and receive explicit time/facts. They do not call HTTP, Spring services, clocks, or foreign repositories.

Application services load aggregates, obtain source facts, authorize admin changes, orchestrate transactions, and map outcomes. Foreign-module data is checked here before constructing validated domain value objects.

| Use case | Work |
|---|---|
| Create/edit product | Load/save `GygProduct`; validate source mappings through a gateway. |
| Enable option/product | Check domain readiness, current source facts, retail policy, inventory, and connection requirements. |
| Query availability | Resolve option projection; expand source departures through its schedule policy; return each dated start separately with remaining shared allotment and channel prices. |
| Reserve | Resolve/validate configuration; lock inventory day; expire stale claims; claim capacity and save reservation atomically. |
| Book | Lock reservation and inventory in consistent order; validate hold; create booking, consume reservation, and confirm claim atomically. |
| Cancel reservation | Release reservation and inventory claim in one transaction. |
| Cancel booking | Transition booking and release committed capacity in one transaction. |

Reservation, booking, and inventory are separate aggregates for their distinct lifecycles. Their capacity-changing commands deliberately use one local database transaction as a documented consistency exception. A booking event processed later must not be responsible for the initial capacity claim or release.

Use deterministic lock ordering and database uniqueness constraints. Protect against concurrent option disable/revision during reservation creation with a locked or version-checked eligibility read in the committing transaction.

## 6. Events and read models

Suggested domain events: `GygProductEnabled`, `GygProductDisabled`, `GygOptionRevised`, `GygOptionDeactivatedRemotely`, `GygReservationHeld`, `GygReservationReleased`, `GygReservationExpired`, `GygBookingConfirmed`, `GygBookingCancelled`, `GygTicketRedeemed`, `GygInventoryChanged`.

Events contain stable IDs, revisions, and occurrence time; avoid unnecessary traveler data. They refresh projections and drive a durable availability-notification outbox. Notification failure never rolls back a successful booking; delivery is retried.

Projections include product/option admin summaries, readiness reports, option connection status, booking operations, and supplier-product-ID lookup. Outbox delivery attempts, HTTP errors, and retry backoff are infrastructure concerns, not fields on `GygProduct`.

## 7. Package structure

```text
getyourguide/
  package-info.java
  internal/
    domain/
      product/
        GygProduct.java
        GygOption.java
        GygProductRepository.java
        ProductState.java
        OptionState.java
        ProductContent.java
        SupplierProductId.java
        ExcursionMapping.java
        OptionConfiguration.java
        schedule/
          OptionSchedulePolicy.java
          OptionDeparture.java      # immutable resolved read value
        attendance/       # meeting point, pickup zone grouping
        ticketing/        # categories and participant constraints
        pricing/          # retail policy and calculated prices
        connection/       # remote identities and connection states
      inventory/
        GygInventoryDay.java
        GygInventoryDayRepository.java
        InventoryBinding.java
        InventoryClaim.java
      reservation/
        GygReservation.java
        GygReservationRepository.java
      booking/
        GygBooking.java
        GygBookingRepository.java
        Ticket.java
      shared/
        Departure.java
        OptionSnapshot.java
        ParticipantConfiguration.java
      event/              # channel domain events
    application/
      usecases/           # product, reservation, booking, inventory commands
      ports/              # source facts, calendar, pricing, outbound GYG
      listeners/          # projections and notification scheduling
    queries/              # read-only projections; no aggregate mutations
    infrastructure/       # persistence adapters, locks, outbox
    external/             # HTTP gateway/client adapters
    web/
      admin/              # proposed admin interface
      inbound/            # existing GYG wire contracts and adapters
    config/
    security/
  docs/
    domain-structure.md
```

This follows the application's aggregate/repository/use-case/adapter organization. Adopt the existing UUID, value-object, aggregate-event, and optimistic-lock conventions. Only roots have write repositories; owned option entities and immutable values do not.

Keep GYG request/response DTOs outside the domain. Convert wire categories, minor-unit amounts, date/time strings, and GYG error codes at adapters. Domain failures express business meaning, not HTTP status codes.

## 8. Persistence constraints

- Unique supplier product ID within the serving environment/account namespace.
- Unique non-null remote option ID within that namespace; one local option cannot claim another's remote link.
- Each option has one product owner; options are saved through that root.
- Unique inventory pool/day and claim reference; optimistic locking on writable roots.
- Unique supplier reservation reference, supplier booking reference, and booking reservation ID.
- GYG booking reference is indexed but **not unique** because amendments may reuse it.
- No ORM relationships to catalog entities and no cascade writes into foreign modules.
- Retain sold snapshots and soft lifecycle history; restrict deletion of referenced products/options.
- Separate certification and real records using an explicit environment boundary. Credentials, paths, and data selection must agree; a different URL alone is not sufficient isolation.

## 9. Example mapping

| Product | Option | Source |
|---|---|---|
| Pyramids + Grand Egyptian Museum | Hurghada pickup | Grand Museum excursion + Hurghada transfer configuration |
| Pyramids + Grand Egyptian Museum | Makadi pickup | Same excursion + Makadi transfer configuration |
| Pyramids + Egyptian Museum | Hurghada pickup | Egyptian Museum excursion + Hurghada transfer configuration |

Different source excursions can share a product when they are legitimate variants. The domain supports this relationship without deciding that every itinerary should share a listing. Remote listing rules, including materially different itineraries and distant starting locations, still apply.

The product grouping does not define inventory sharing. Two options in different products may still draw from the same physical allotment, while two options in one product may use separate departures/resources.

## 10. Remaining decisions before implementation

1. Confirm dedicated GYG allotment as the initial inventory policy. Shared platform inventory needs an explicit integration contract.
2. Choose the source of complete retail prices: module-managed channel prices or source NET plus transfer and a channel pricing policy. The current calendar gateway is insufficient by itself.
3. Decide whether GYG sales must follow storefront visibility. The current gateway only supports that dependency; independent channel sales need another source-data interface.
4. Confirm which areas may form a pickup group and how private capacity is measured operationally.
5. Choose remote-link onboarding steps. Local product/option creation must not claim to automatically publish a remote activity.
6. Confirm who handles real GYG booking operations while platform fulfilment remains isolated.

These decisions do not require redesigning `Excursion`. They determine whether all implementation can stay inside this module or whether small public interfaces outside it are necessary.

## 11. References

- [GYG Supplier API overview](https://integrator.getyourguide.com/documentation/overview): option-level supplier product IDs, booking amendment flow, and reservation requirements.
- [Supplier-side endpoints](https://integrator.getyourguide.com/documentation/supplier_endpoints): availability, categories, group units, booking and cancellation contracts.
- [When to add an option](https://supply.getyourguide.support/hc/en-us/articles/13981011077789-Understanding-when-not-to-add-a-new-option): selectable configurations and pickup pricing.
- [When to add an activity](https://supply.getyourguide.support/hc/en-us/articles/13980987938461-When-not-to-upload-a-new-activity): materially different experiences and starting locations.
- Local evidence: `catalog/internal/domain/excursion/Excursion.java`, `catalog/internal/domain/live/LiveExcursion.java`, `catalog/BookingPricing.java`, `catalog/SeatReservations.java`, and the current `getyourguide/internal/external` and certification classes.
