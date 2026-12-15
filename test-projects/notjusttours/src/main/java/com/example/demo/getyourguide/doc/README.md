# GetYourGuide module documentation

[Availability continuation review](AVAILABILITY_PLAN_REVIEW.md) records the plan package status, verification and remaining rollout work.

2026-09-14 continuation: [Sales lifecycle](SALES_LIFECYCLE.md) and [availability operations](AVAILABILITY_OPERATIONS.md) describe the new implementation. Verification is recorded in the continuation report; older pending lists below are historical.

Updated: 2026-09-09. Scope: agreed requirements, proposed behavior, and implementation preparation.

## Current delivery

- [x] [Saved supplier product endpoints](SUPPLIER_PRODUCT_ENDPOINTS.md) (2026-09-13): list, details, pricing categories and empty add-ons for saved options; locally verified. Notify remains unchanged.

- [x] [Supplier booking cancellation](BOOKING_CANCELLATION_ENDPOINT.md) (2026-09-13): atomic shared/private release, ownership, retries and permitted refusals; locally verified.

- [x] [Supplier booking confirmation](BOOKING_ENDPOINT.md) (2026-09-13): shared/private confirmations, stable retries and tickets; locally verified.

- [x] [Supplier reservation cancellation](RESERVATION_CANCELLATION_ENDPOINT.md) (2026-09-13): atomic shared/private release, ownership and concurrency checks; locally verified.

- [x] [Supplier reservation endpoint](RESERVATION_ENDPOINT.md) (2026-09-13): persistent shared/private holds, frozen prices, retries, expiry and pool concurrency.

- [x] [Supplier availability endpoint](AVAILABILITY_ENDPOINT.md) (2026-09-13): saved option departures, dated shared/category and private/GROUP prices, configured cutoff and GYG balances. Locally checked; source capacity is still simulated.

[Shared seat inventory implementation](SHARED_SEAT_INVENTORY_IMPLEMENTATION.md) (2026-09-13): canonical pools across options/products, capped/all-available limits, dated overrides, simulated source snapshots, admin inventory controls and transactional capacity operations. Live Supplier API wiring remains separate.

Design basis (2026-09-13): [shared seat inventory plan](SHARED_SEAT_INVENTORY_PLAN.md) defines shared option pools, capped/all-available policies, the fake gateway and future listener boundary. See the implementation report above for delivered behavior and remaining runtime integration.

[Supplier Portal and API responsibilities](SUPPLIER_PORTAL_AND_API_RESPONSIBILITIES.md) separates listing setup from connectivity requirements to avoid duplicate administration.

[Dated price preview](DATED_PRICE_PREVIEW.md): inspect source NET, grouped transfer and managed/source selling prices for a dated sample party.

[Option pricing configuration](OPTION_PRICING_CONFIGURATION.md): managed category/group prices and explicit source markup or commission policies.

[Option schedule configuration](OPTION_SCHEDULE_CONFIGURATION.md): inherit source departures or select multiple daily starts and optional date windows.

[Product details and next use cases](PRODUCT_DETAILS_AND_NEXT_USE_CASES.md): inspect saved content, options, grouping and configuration; continue with option configuration after draft editing.

[Saved product list and creation route](PRODUCT_LIST.md): the main admin route lists saved products; creation lives at `/admin/getyourguide/create`.

See [implementation status and API contract](IMPLEMENTATION_STATUS.md) and [module rules](MODULE_RULES.md). Draft creation and [saved-draft editing](DRAFT_EDITING.md) are implemented end to end. Other configuration sections and sales actions remain planned.

See [pickup-area grouping](PICKUP_AREA_GROUPING.md) for matching-price and highest-price groups within a draft option.

## Read in this order

1. [Admin user stories](ADMIN_USER_STORIES.md) — actions and acceptance criteria; ADMIN-26/27 cover creation from one or several excursions.
2. [Admin action endpoint plan](ADMIN_ACTION_ENDPOINTS_PLAN.md) — each proposed action mapped to an existing or missing use-case contract. No read endpoints are designed here.
3. [Frontend admin portal review](FRONTEND_ADMIN_PORTAL_REVIEW.md) — source inspection, reusable UI, and proposed implementation boundaries.
4. [Implementation handoff](IMPLEMENTATION_HANDOFF.md) — requirements to preserve, gaps, and suggested first delivery.
5. [Domain structure](domain-structure.md) and [use-case discussion](use-cases.md) — broader design baseline, including bookings and inventory.

The admin stories and endpoint plan contain the latest admin workflow decisions. Earlier designs are context, not evidence that business rules already run.

## Current implementation

- Five aggregate roots: GygProduct, GygInventoryPool, GygInventoryDay, GygReservation and GygBooking.
- GygProduct owns its options; GygInventoryDay owns its inventory claims. Children have no independent DDD repository.
- Domain structures and repository interfaces are annotation-free. Snapshot/restore supports persistence.
- The original 22 use-case interfaces are supplemented by two source-based creation interfaces. CreateProductHandler implements the three creation workflows; EditDraftProductHandler implements five draft actions; ConfigureOptionScheduleHandler implements schedule configuration; ConfigureOptionPricingHandler implements pricing configuration; other configuration sections and sales transitions remain future work.
- Five aggregate repository adapters use Spring JDBC and PostgreSQL. This persistence does not wire the new domain into the existing integration controllers.
- Admin creation and draft-edit POST actions, list/details reads and their frontend screens are implemented. An admin product-list read endpoint is available; later source-change listeners remain deferred.

Details: [domain](../internal/domain/README.md), [use-case interfaces](../internal/application/usecases/README.md), [repository adapters](../internal/infrastructure/persistence/README.md).

## Requirements carried forward

A local GYG product may start empty, from one excursion, or from several excursions. Creating from one excursion allows the admin to select exactly which title, description and individual media to copy, including none. Copied editorial content is a snapshot and remains editable.

Selected excursion/transfer combinations become options. For example, Cairo Overday can have a Hurghada option and a Safaga option. One option can contain several daily starting times; each booking selects one dated departure.

Catalog remains the owner of source excursion commercial facts. Each option can use source-derived or Managed retail pricing. Local creation, local sales intent and remote listing/publication are separate operations.

## Scope still awaiting discussion

Reactions to subsequent source excursion/catalog changes are explicitly deferred to later event listeners. Do not implement automatic parent disabling, sibling updates, source retargeting or refresh cascades in this delivery.

The product-list read endpoint is implemented. Product details are implemented; readiness reads remain deferred.

The [existing certification/integration documentation](../docs/README.md) is retained separately. It describes the earlier integration surface and must not be mistaken for implemented admin use-case behavior.

## Documentation locations

This folder is the canonical home for these plans. Older document locations contain relocation links. Both backend and frontend projects have a `doc/getyourguide/README.md` entry point. Review documentation together with relevant code when implementation changes a contract.

## Private package implementation

[Private packages — implemented Sandbox flow](PRIVATE_PACKAGES_IMPLEMENTATION.md) documents fixed group prices, shared private resources, persistent supplier requests and remaining live integration work.
