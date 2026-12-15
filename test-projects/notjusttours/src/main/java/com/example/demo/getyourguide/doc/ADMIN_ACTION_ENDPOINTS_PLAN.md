# GetYourGuide admin action endpoints — investigation and plan

> Implementation update (2026-09-08): the three draft-creation workflows are delivered. See [current status](IMPLEMENTATION_STATUS.md). Other actions below remain planned. [Module rules](MODULE_RULES.md) supersede the old shared-only dependency restriction: GYG may consume other public module APIs; no business module may import GYG. Text uses the existing Translated object. Subsequent source-change reactions are deferred to event listeners.


Date: 2026-09-08  
Status: Planning only. No controllers, request DTOs, use-case implementations or domain changes are introduced.  
Target package: `com.example.demo.getyourguide.internal.web.admin`

## 1. Recommendation and scope

Use the existing catalog excursion as the source of the tour and its commercial rules.
GYG administration creates a channel product, selects excursions as options, chooses channel-specific
settings, records remote links, and controls local sales. Creation can start empty, from one excursion
with selected transfer variations, or from several excursions with administrator-authored shared content.

Do not build a second catalog administration API inside GetYourGuide. An administrator edits the
source excursion's rates, schedules, transfer costs, child policies and other source-owned facts through
the existing catalog administration actions. The GYG application resolves those facts through its source
gateway and applies the option's channel choices.

Keep both previously agreed pricing modes. Source-derived pricing is the recommended default for this
workflow; Managed remains an explicit channel retail override. The latest request to reuse catalog
behavior is not treated as cancellation of the earlier decision to support both modes.

This plan includes mutation endpoints only. Product lists, excursion selectors, details, readiness
previews, quote previews, booking searches and operation-status reads are excluded, even if a preview
could technically be exposed as POST. Returning IDs, versions or validation findings from an action
does not create a separate read endpoint.

## 2. What exists in the code today

| Finding | Evidence and implication |
|---|---|
| The target admin directory contains no controllers | Every endpoint below is proposed. Existing GYG controllers are inbound certification endpoints. |
| There are 22 GYG use-case interfaces | [Interface index](../internal/application/usecases/README.md). No implementation of these contracts was found. “Existing” below means interface exists, not working behavior. |
| Persistence exists | [Repository documentation](../internal/infrastructure/persistence/README.md). Repositories and reconstruction methods do not implement business transitions. |
| UC-03 accepts source UUID and title | [AddDraftOptionUseCase](../internal/application/usecases/AddDraftOptionUseCase.java) creates a draft mapping. It does not yet define complete source enrichment. |
| UC-04 takes a complete OptionConfiguration | [ConfigureOptionUseCase](../internal/application/usecases/ConfigureOptionUseCase.java). A request should not make the browser reconstruct and resubmit catalog-derived configuration. Revise this command boundary before implementation. |
| The source gateway is currently too narrow | [ExcursionCalendarGateway](../internal/external/ExcursionCalendarGateway.java) returns live identity/type and departure time/open/seats. It has no NET quotation, transfer rules, category bands, cancellation terms, source revision or numeric cutoff. |
| The HTTP adapter ignores richer fields | [StorefrontCalendarGateway](../internal/external/StorefrontCalendarGateway.java) keeps only those narrow fields. Merely linking an excursion does not currently merge its commercial behavior into GYG. |
| Catalog has a public pricing port | [BookingPricing](../../catalog/BookingPricing.java) prices a dated party in NET and returns source references, transfer information, cancellation terms, zone and on-request status. This can inform the integration contract. |
| Module isolation still applies | [GYG package contract](../package-info.java) currently allows only shared dependencies. The presence of BookingPricing does not authorize imports of catalog internals or make a direct catalog dependency already available. |
| Existing outbound client has narrower capabilities than an admin API | [GygSupplierApiClient](../internal/external/GygSupplierApiClient.java) includes availability notification, reactivation and redemption. It is not an implementation of UC-20/21/22 and does not create remote listings. |

The older [use-case discussion](use-cases.md) predates repository implementation.
Use the current interfaces and this investigation when interpreting “existing.”

## 3. Ownership: what the administrator edits where

| Setting/action | Source of truth | GYG administrator's action |
|---|---|---|
| Excursion identity, supplier, tour type, itinerary, duration, city | Catalog excursion | Select the stable excursion UUID. Never use the replaceable LiveExcursion row ID. |
| Base NET price rules and seasonal rates | Catalog commercials | Edit in catalog. GYG resolves the applicable price for the dated party. |
| Transfer areas, costs and operational rules | Catalog excursion/transfer configuration | Select supported pickup areas or meeting-point attendance. Do not re-enter transfer prices in source mode. |
| Departure calendar, recurrence, actual start times, booking horizon | Catalog schedules | Inherit all starts or choose a supported subset/date restriction. Never create source departures from GYG. |
| Booking cutoff | Source schedule leadHours by default | No independent cutoff action in the first version. A stricter channel cutoff would be a later policy addition. |
| Stop-sales and source publication | Catalog | Respect source eligibility; source edits stay in catalog. Local GYG disablement is a separate channel decision. |
| Children rules, fare bands and permitted group sizes | Catalog | Derive compatible GYG ticket categories. Configure only channel mappings/restrictions where necessary. |
| Guide languages | Catalog | Inherit, or restrict to a language supported by that excursion. |
| Source cancellation policy | Catalog | Resolve and freeze compatible channel terms; do not duplicate source policy authoring. GYG portal terms still need alignment. |
| Source confirmation requirement | Catalog | Inspect as an eligibility constraint. Do not silently convert an on-request excursion into a guaranteed GYG booking. |
| Channel product title/description/media selection | GYG module | For a single-source creation, copy only the source fields/media selected by the admin. For multiple sources, author shared content deliberately. Copied wording becomes local content and is not silently overwritten by later source edits. |
| Option title/description | GYG module, optionally prefilled from source | Edit channel wording without changing source excursion content. |
| GYG markup, retail currency and rounding | GYG option | Configure the channel pricing policy. These are not source NET price rules. |
| Complete retail price override | GYG option in Managed mode only | Set complete category/group selling prices including attendance/transfer. |
| Remote activity and option references | GYG module records portal mapping | Record links; do not describe this as creating/publishing a remote listing. |
| Capacity allocation | Still a business decision | Keep dedicated GYG allotment actions conditional. Copying catalog seat counts is not shared atomic inventory. |

Source inheritance means resolving source facts and using catalog behavior. It does not mean copying
all source fields once and maintaining a second editable copy.

For future bookings, ordinary source price/calendar changes should be reflected through resolution
and refresh. Existing holds and bookings keep their promised snapshots. A removed transfer area,
incompatible ticket band, missing source or changed material promise must cause an explicit eligibility
problem, not a silent remap. An upstream failure must not be pushed as genuine zero stock.

### Existing catalog actions to reuse

These are existing catalog endpoints and use cases, not new GYG routes.

| Source action family | Existing catalog route | Existing catalog use cases |
|---|---|---|
| Create/replace/retire price rules | `/api/admin/excursions/{id}/commercials/price-rules` | IntroducePriceRuleUseCase, ReplacePriceRuleUseCase, RetirePriceRuleUseCase |
| Create/replace/close schedules | `/api/admin/excursions/{id}/commercials/schedules` | OpenScheduleUseCase, ReplaceScheduleUseCase, CloseScheduleUseCase |
| Configure transfer and area assignments | `/api/admin/excursions/{id}/transfer` | ConfigureTransferUseCase, SetTransferRequirementUseCase, AssignAreaTransferUseCase, UnassignAreaTransferUseCase |
| Add/replace/remove stop-sales | `/api/admin/excursions/{id}/commercials/stop-sales` | AddStopSaleUseCase, ReplaceStopSaleUseCase, RemoveStopSaleUseCase |
| Edit source offers | `/api/admin/excursions/{id}/commercials/offers` | LaunchOfferUseCase, ReplaceOfferUseCase, WithdrawOfferUseCase |
| Set/remove source cancellation policy | `/api/admin/excursions/{id}/cancellation-policy` | SetCancellationPolicyUseCase, RemoveCancellationPolicyUseCase |
| Configure child policies | `/api/admin/excursions/{id}/children-policies` | AddChildrenPolicyUseCase, SetChildrenPoliciesUseCase, RemoveChildrenPolicyUseCase |
| Configure commercial resolution strategies | `/api/admin/excursions/{id}/commercials/config` | AdjustCommercialConfigUseCase, ResetCommercialConfigUseCase |

Source offers require an explicit channel-pricing decision: applying the catalog's offer resolution
does not automatically create a GYG promotion. Do not apply a discount or transfer twice.

Evidence: [catalog admin controllers](../../catalog/internal/web/admin).

## 4. Proposed action routes and use-case mapping

Proposed base: `/api/admin/getyourguide/environments/{environment}`.

All paths below are relative to that base. The environment is selected explicitly and checked against
server configuration and the administrator's permitted scope. It cannot change an existing aggregate's
environment. Local `productId` and `optionId` are UUIDs. The option's `supplierProductId` is a different,
server-issued connectivity identifier.

Status legend:

- **Existing interface:** the command shape already covers the action; implementation is still missing.
- **Revise existing interface:** the use case exists, but its command needs the specified extension.
- **Missing:** no matching GYG use-case interface exists; the name below is a proposal.

### Core product and option administration

| ID | What the administrator can do | Proposed method/path | Use case | Contract status | Input / outcome |
|---|---|---|---|---|---|
| A01 | Create an empty, single-excursion or multi-excursion draft product | POST `/products` | UC-01 for EMPTY; proposed CreateProductFromExcursionUseCase / CreateProductFromExcursionsUseCase for source-based creation | Existing interface for EMPTY only; source-based orchestration interfaces missing | Explicit creation mode, command key, source/variation selections and appropriate content input; returns product and any created option IDs. See section 4.1. |
| A02 | Edit local product content | PUT `/products/{productId}/content` | UC-02 EditProductContentUseCase | Existing interface | Expected product version and replacement channel title/description/media selection. |
| A03 | Add an excursion as another draft option | POST `/products/{productId}/options` | UC-03 AddDraftOptionUseCase | Existing interface | Expected product version, excursionId and option title; returns option ID, supplierProductId and new parent version. |
| A04 | Edit option title and description | PATCH `/products/{productId}/options/{optionId}/content` | Proposed EditOptionContentUseCase | Missing | Expected parent version and explicit channel text edits. UC-02 edits parent content; UC-04 contains no option title/description. |
| A05 | Change channel settings for a mapped excursion | PATCH `/products/{productId}/options/{optionId}/configuration` | UC-04 ConfigureOptionUseCase | Revise existing interface | Source-aware channel patch described in section 5. Source facts are resolved on the server. |
| A06 | Enable the product's local sales intent | POST `/products/{productId}/enable` | UC-08 EnableLocalSalesUseCase, ProductTarget | Implemented | Expected parent version. Requires a ready enabled option; does not activate GYG remotely. |
| A07 | Disable new sales for the product | POST `/products/{productId}/disable` | UC-09 DisableOrArchiveSalesUseCase, ProductTarget + DISABLE | Implemented | Expected version and reason; gates children while preserving their individual desired states. |
| A08 | Archive the product | POST `/products/{productId}/archive` | UC-09 DisableOrArchiveSalesUseCase, ProductTarget + ARCHIVE | Implemented | Expected version and reason; keeps history and commitments. |
| A09 | Enable an option's local sales intent | POST `/products/{productId}/options/{optionId}/enable` | UC-08 EnableLocalSalesUseCase, OptionTarget | Implemented | Expected parent version; effective new sales also require the parent enabled. |
| A10 | Disable an option | POST `/products/{productId}/options/{optionId}/disable` | UC-09 DisableOrArchiveSalesUseCase, OptionTarget + DISABLE | Implemented | Expected parent version and reason; preserves other options and existing commitments. |
| A11 | Archive an option | POST `/products/{productId}/options/{optionId}/archive` | UC-09 DisableOrArchiveSalesUseCase, OptionTarget + ARCHIVE | Implemented | Expected parent version and reason; no physical delete or source excursion deletion. |
| A12 | Record portal activity/option links | PATCH `/products/{productId}/remote-links` | UC-07 RecordRemoteLinksUseCase | Existing interface | Expected parent version, optional remoteActivityId and explicit option-link entries. Omission leaves links unchanged. Clearing is unsupported. |
| A13 | Request remote reactivation of an option | POST `/products/{productId}/options/{optionId}/reactivation-requests` | UC-20 RequestRemoteReactivationUseCase | Existing interface | Expected parent version and command key; report confirmed, rejected, pending or uncertain outcome truthfully. |
| A14 | Request refreshed source eligibility/availability | POST `/products/{productId}/availability-refresh-requests` | Proposed RequestAdminAvailabilityRefreshUseCase coordinating UC-21.refresh | Missing admin wrapper; system interface exists | Parent-scoped selected option IDs, date range, actor, command key and optional reason. Server resolves supplier IDs; queues bounded durable work. |

A13/A14 belong in the intended admin surface but should be delivered after durable remote-operation
tracking and notification scheduling exist. Do not expose a button backed only by an HTTP client.
A14 re-evaluates derived data and availability; it does not overwrite local authoring choices or
create a second editable source configuration.

### 4.1. Three product-creation workflows

The administrator needs distinct creation experiences. They may share the proposed POST `/products`
route using an explicit creation-mode discriminator; this is an API recommendation, not implemented code.

| Creation mode | Administrator supplies | Product content | Options created | Use-case coverage |
|---|---|---|---|---|
| EMPTY | Optional initial channel content | Empty or manually authored | None | Existing UC-01 CreateDraftProductUseCase |
| FROM_EXCURSION | One excursionId, explicit copy-field/media selections, supported attendance/transfer selections, and any authored content | Copy only selected source fields/media; apply explicit admin-authored values | One draft option per selected variation, all referencing the same excursion | Proposed CreateProductFromExcursionUseCase — missing |
| FROM_EXCURSIONS | Two or more selected excursion IDs, explicitly chosen excursion/attendance variations, shared product content and option labels | Administrator authors the common title/description/media selection | Draft options for the selected combinations only | Proposed CreateProductFromExcursionsUseCase — missing |

For example, the single excursion **Cairo Overday** becomes the product **Cairo Overday**, with options
**Cairo Overday from Hurghada** and **Cairo Overday from Safaga**. Each option combines the source excursion
with the selected transfer arrangement. Different start times remain occurrences inside that option.

For multiple source excursions, such as Grand Egyptian Museum and Egyptian Museum variations, no single
excursion automatically supplies the parent product’s identity or wording. The admin defines the shared
offer and explicitly chooses which excursion–transfer combinations to include.

Proposed creation rules:

- Let the admin select content field by field: title, description and applicable media. Media selection can identify individual items.
- Accept an explicit copy selection, including an empty selection. Do not interpret omission as permission to copy every field.
- Copy selected values as initial local content, then apply explicit admin-authored values. An explicitly authored value takes precedence over the copied value.
- Unselected content remains empty unless the admin supplies a value. Incomplete required selling content is allowed in a draft and blocks enablement until completed.
- Content-copy choices do not remove source identity, attendance selections or commercial inheritance from the options.
- Copy source product content as an initial local value, not a permanently live editorial link.
- Keep source commercial inheritance distinct: NET pricing, transfer costs and schedules continue to be resolved from the selected source for future promises.
- Only create supported, explicitly selected variations. Do not generate a Cartesian product of excursions, areas and start times.
- Each option still references one excursion and one attendance configuration; this does not introduce multi-excursion package options.
- Create the parent and all requested draft options in one application transaction after resolving/validating the source selections. A failure leaves no partial product.
- Protect the whole creation command against duplicate retries; return the original complete set of created identities for an identical replay.
- Leave new records in DRAFT. Creation does not imply complete commercial configuration, local enablement or remote publication.
- Store selected draft attendance references without inventing a complete OptionConfiguration. The draft representation needs an explicit design before implementation.
- Reuse shared domain construction/resolution logic when implemented. Do not simulate this workflow with separate browser calls that can leave half the options created.
- UC-01 remains an empty-product command. Do not quietly change its contract to create options.
- UC-03 remains the action for adding options later. Its current command accepts no transfer selection, so source-based batch creation is not already covered by simply calling UC-03 unchanged.

See [ADMIN-26 and ADMIN-27 in the admin stories](ADMIN_USER_STORIES.md) for user-facing acceptance criteria.

### Conditional/later admin actions

| ID | Action | Proposed method/path | Use case | Contract status / dependency |
|---|---|---|---|---|
| A15 | Create a named GYG inventory pool | POST `/inventory-pools` | Proposed CreateInventoryPoolUseCase | Missing, including a pool-definition model. Needed only if dedicated channel allotments are retained. Do not ask admins to invent arbitrary pool UUIDs. |
| A16 | Set/change dated pool allotments | POST `/inventory-pools/{poolId}/allotment-changes` | UC-05 ConfigureInventoryAllotmentUseCase | Existing interface, conditional on the pool policy/definition. Bind the path pool ID server-side; list dates, per-day expectedVersion, unit/zone and quantities. Return per-day outcomes. |
| A17 | Record use of an issued ticket | POST `/bookings/{bookingReference}/ticket-redemptions` | UC-22 RecordTicketRedemptionUseCase | Existing interface, later operational phase. Expected booking version, ticket code, observed time and authenticated actor. |

Changing the pool binding itself is a channel configuration choice under A05. Altering pool quantities
is A16, against GygInventoryDay. A16 must not reduce capacity below commitments. A single day is atomic;
a batch must disclose partial success rather than implying all dates committed together.

## 5. A05: one channel configuration action, not another catalog editor

The UI can have attendance, schedule and pricing sections while submitting the same action.
The use-case application layer loads the owning product, resolves source facts, merges the requested
channel choices, validates them and saves the product in one version-checked change.
The controller must not perform a read/modify/write of the aggregate itself.

| Channel choice accepted by the proposed patch | Facts resolved from the source | Existing shape / required adjustment |
|---|---|---|
| Meeting point or selected pickup area group | Source attendance support, addresses, transfer rules and costs | Attendance exists, but the request should carry selected IDs rather than authoritative source addresses/costs. |
| Inherit starts or restrict to selected local times/date ranges | Valid source schedules, recurrence, zone, cutoff and horizon | OptionSchedulePolicy already models inherit/restrict and multiple starts. Validation needs richer source schedule facts. |
| Inherit language or select a supported language | Source guide-language set | LanguageSelection exists; define explicit reset-to-inherit semantics. |
| GYG category mapping and optional stricter party restrictions | Source age bands, per-person/private-group pricing and constraints | TicketingPolicy exists, but mapping must be derived/validated rather than independent age-policy authoring. |
| Pricing mode = FromSource; channel currency, markup, rounding | Dated source NET and selected transfer, source fare/offer interpretation | RetailPricingPolicy.FromSource exists. Formula, FX, tiers and offer treatment need a precise resolver contract. No source prices accepted in this mode. |
| Pricing mode = Managed; complete channel retail prices | Source eligibility and supported ticket/attendance configuration still apply | RetailPricingPolicy.Managed exists. Override includes transfer; no additional transfer/markup calculation. |
| Named inventory pool selection | Pool definition and compatible resource/capacity unit | InventoryBinding exists, but pool-definition validation is missing. Conditional on the inventory policy. |
| Reset an overridable selection to inherited behavior | Current valid source facts | A patch must represent keep/set/reset explicitly. Existing Optional/nullable configuration fields are insufficient as a patch protocol. |

Keep the name ConfigureOptionUseCase and revise its command to accept channel selections/changes.
Construct the complete resolved OptionConfiguration inside the application/domain boundary.
A patch that only changes pricing must preserve pickup and schedule choices. A partial draft remains
a draft with missing configuration findings; first editing one section must not require invented
defaults for every other section.

Raw source NET prices, transfer costs, source cancellation tiers, source recurrence and source
confirmation mode are not writable through this endpoint. A new source excursion mapping is also
excluded: for a material source/attendance change on a used/connected option, create a new option.

### Pricing and pickup example

One existing Cairo Grand Museum excursion can supply:

- Option A: the selected Hurghada pickup configuration.
- Option B: the selected Makadi pickup configuration.

An administrator changes the source NET/transfer rules in catalog once. In FromSource mode the GYG
resolver computes each option's retail quote using its own selected attendance and channel pricing policy.
Do not mark up the storefront retail output again. Different source prices must not be collapsed into
one pickup group with an ambiguous selling price; split the options or define an explicit common promise.

The catalog BookingPricing request uses actual children ages, while the GYG participant contract has
category counts. Category mapping must yield a deterministic source fare; do not invent an age to obtain
a quote. Unsupported age/group tiers are readiness failures until a suitable pricing mapping exists.

Changing either source prices or an option's pricing mode affects future promises. Existing reservations
and bookings keep their original resolved prices and terms.

## 6. Missing contracts and integration work

| Gap | Classification | Planned treatment |
|---|---|---|
| Source facts and pricing integration | Missing GYG-side capabilities, not a new admin endpoint | Extend/add a module-owned source gateway for source identity, schedules/cutoffs, transfer selections, categories, NET quotes and compatible terms. Existing calendar gateway alone cannot implement inheritance. |
| Access across the module boundary | Architecture decision | Preserve current isolation as the default: obtain needed facts through supported HTTP contracts. If those do not expose enough information, add a suitable source contract later or explicitly revise allowedDependencies to use catalog's public port. Never import catalog.internal or call its admin controllers as a pricing service. |
| Create from one excursion and selected transfers | Missing creation orchestration interface | Add the proposed CreateProductFromExcursionUseCase, selective source-content copying and draft attendance selection. Existing UC-01 creates no options. |
| Create from several excursions | Missing creation orchestration interface | Add the proposed CreateProductFromExcursionsUseCase for shared authored content and explicitly selected variations, with atomic creation/replay semantics. |
| Editing option text after creation | Missing use-case interface | Add EditOptionContentUseCase for A04 in a later implementation task. Optional initial text prefilling belongs to A03's future application logic. |
| Partial/source-aware option configuration | Existing UC-04 needs revision | Replace client-supplied complete domain configuration with explicit channel selection changes and server-side resolution. No extra price-rule/schedule CRUD interfaces in GYG. |
| Named pool creation and validation | Missing model and use case; conditional | Decide dedicated vs shared inventory. If dedicated, define pool identity/resource ownership before A15/A16. Source calendar counts alone cannot supply atomic shared stock. |
| Audited refresh request | Missing admin wrapper | UC-21 accepts environment, supplier IDs and dates but no admin identity/request key or durable operation result. Add the wrapper for A14; retain delivery/retries in workers. |
| Durable outbound scheduling and operation state | Missing infrastructure/application behavior | Repository implementation added aggregate storage, not an outbox. A13/A14/A17 must not claim delivery just because local state was saved. |
| Creation replay semantics | Existing shared utility is only partial support | Shared IdempotencyClaims rejects duplicate keys; UC-01 promises the original result for an identical retry. Add scoped request fingerprint/result lookup or deliberately revise the contract later. A bare duplicate claim is not that replay implementation. |
| Source cancellation inheritance | Existing snapshot shape needs review | ChannelBookingTerms contains reference/text/redemption flag, not structured source refund tiers or explicit inheritance selection. Define the mapping and align advertised channel terms before confirmations/cancellations are implemented. |
| Independent GYG cutoff override | No current writable policy | Inherit the source cutoff for the first version. OptionDeparture.cutoff is a resolved read value, not an editable cutoff policy. Add a stricter override only if required later. |
| On-request source excursions | Source eligibility decision | A source onRequest flag cannot be blindly inherited as a delayed GYG confirmation mode. Define a guaranteed-capacity arrangement or treat the source as ineligible for channel sales. |

Other actions are intentionally not first-version routes: unlink/remap remote IDs, change an option's
source excursion, restore archived records, clone products, change bookings manually, request a
supplier-initiated cancellation/refund, or force-release active commitments. Dedicated safe contracts
for these actions do not currently exist. UC-15 is an inbound cancellation handler, not an administrator's
remote cancellation/refund request.

## 7. Disposition of all 22 current use cases

All rows below refer to existing interfaces; none has a new-domain application implementation yet.

| UC | Interface | Admin action disposition |
|---|---|---|
| 01 | CreateDraftProductUseCase | A01 EMPTY only; source-based creation needs the proposed orchestration contracts |
| 02 | EditProductContentUseCase | A02 |
| 03 | AddDraftOptionUseCase | A03 |
| 04 | ConfigureOptionUseCase | A05, command revision required |
| 05 | ConfigureInventoryAllotmentUseCase | A16, conditional inventory workflow |
| 06 | PreviewOptionUseCase | Read-only; excluded from this action plan |
| 07 | RecordRemoteLinksUseCase | A12 |
| 08 | EnableLocalSalesUseCase | A06 and A09 |
| 09 | DisableOrArchiveSalesUseCase | A07/A08/A10/A11 |
| 10 | DiscoverSupplierProductsUseCase | Inbound/read; excluded |
| 11 | QueryAvailabilityUseCase | Read-only; excluded |
| 12 | ReserveDepartureUseCase | GYG inbound flow; no admin route |
| 13 | ReleaseReservationUseCase | GYG inbound flow; no manual force-release route |
| 14 | ConfirmBookingUseCase | GYG inbound flow; no admin “approve paid booking” action |
| 15 | CancelBookingUseCase | GYG inbound flow; not supplier cancellation/refund |
| 16 | HandleBookingAmendmentUseCase | GYG replacement orchestration; no admin overwrite route |
| 17 | InspectBookingsAndHoldsUseCase | Read-only; excluded |
| 18 | ExpireHoldsUseCase | Background cleanup; no ordinary admin action |
| 19 | HandleRemoteDeactivationUseCase | Remote notification; admin disable uses UC-09 |
| 20 | RequestRemoteReactivationUseCase | A13, after durable operation support |
| 21 | RefreshEligibilityAndAvailabilityUseCase | A14 via new wrapper; deliverPending remains a worker |
| 22 | RecordTicketRedemptionUseCase | A17, optional later operations |

## 8. Shared endpoint behavior

- Follow the existing `/api/admin/**` role protection. The current [AdminApiRules](../../security/internal/authorization/api/AdminApiRules.java)
  requires ADMIN and has no GYG-specific permission. Do not describe a proposed permission as existing.
- Derive actor identity from the authenticated principal, not request JSON. Catalog's CurrentAdmin
  mechanism imports the security module; reusing it would require accounting for the GYG dependency rule.
  An adapter using Spring Security's authenticated principal can keep the current business-module boundary.
- Every product/option mutation carries expectedVersion of the owning GygProduct. Option configurationRevision
  identifies a configuration snapshot and does not replace the parent's concurrency version.
- Allotment changes carry versions per inventory day; redemption carries the booking version.
- Require Idempotency-Key for creates and durable requests. Scope it by environment, action and actor/resource;
  the same key with different request facts must fail. Preserve UC-01's documented replay behavior.
- PATCH omission means unchanged. Reset/clear must be explicit and supported per field; do not let null accidentally
  unlink a remote option, erase pricing, or change source identity.
- Proposed responses: 201 for creation, 200 for completed edits with IDs/versions and relevant findings,
  202 only for durably accepted asynchronous work with an operation ID. Do not return Location URLs for
  nonexistent read endpoints. A16 returns a documented per-day result list for mixed outcomes.
- Proposed errors: 400 malformed input, 401 unauthenticated, 403 unauthorized, 404 scoped target missing,
  409 stale version/identity conflict/incompatible lifecycle, 422 unsupported source/channel configuration,
  503 transient source/remote unavailability. Align serialization with the existing shared ApiProblem style.
  GYG Supplier API's business-error-over-HTTP-200 convention does not govern these admin endpoints.
- A successful local edit is not proof of GYG publication, link verification or remote delivery.
- Disabling/archiving stops new reservations and preserves valid holds/bookings. Source changes never rewrite
  previously sold snapshots. Reject conflicting edits to enabled promises instead of silently changing them.
- Application use cases own source resolution, aggregate behavior, transactions, audit and durable work scheduling.
  Controllers adapt requests/results; repositories do not supply the missing business rules.

## 9. Proposed controller organization and delivery order

No Java files are created by this plan.

| Future controller responsibility | Actions |
|---|---|
| Product admin actions | A01/A02/A06/A07/A08/A12 |
| Option admin actions | A03/A04/A05/A09/A10/A11 |
| Connection/refresh admin actions | A13/A14 |
| Inventory admin actions, if dedicated allotments retained | A15/A16 |
| Booking operations admin actions, later | A17 |

Suggested order:

1. Agree the inheritance/source gateway contract, channel price calculation and inventory policy.
2. Define single-excursion and multi-excursion creation contracts, including explicit copy selections, content overrides and draft attendance selections. Revise UC-04 and add the option-content contract. Implement domain/application behavior before controllers.
3. Implement A01–A12 with command validation, version checks, source compatibility and correct replay semantics.
4. Implement the conditional inventory workflow if dedicated channel stock is retained.
5. Add durable outbound operation tracking and the audited refresh wrapper, then A13/A14.
6. Add A17 when operational ownership and redemption workflow are settled.

Decisions still open: how source NET/offer/transfer/FX values form GYG retail; which category/group mappings
are priceable; dedicated vs shared stock; exact copied content fields/default option labels; and the exact gateway
transport allowed by the module boundary. These do not require duplicating catalog editing endpoints.
