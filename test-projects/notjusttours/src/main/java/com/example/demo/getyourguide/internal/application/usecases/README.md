# GetYourGuide application use-case contracts

These annotation-free interfaces correspond to [the 22 documented use cases](../../../docs/use-cases.md).
Most interfaces still declare contracts only. CreateProductHandler now implements empty creation and the two new source-based creation interfaces. See [implementation status](../../../doc/IMPLEMENTATION_STATUS.md) for persistence, transactions and the admin adapter. EditDraftProductHandler implements product content editing, adding options, option wording, removal and splitting; see [draft editing](../../../doc/DRAFT_EDITING.md). ConfigureOptionScheduleHandler implements the schedule section; ConfigureOptionPricingHandler implements the pricing section (managed complete prices or explicit source markup/commission); other configuration and sales handlers remain deferred.

PreviewOptionPriceHandler implements the read-only dated pricing slice of UC-06; full readiness and GYG capacity preview remain deferred. See [dated preview](../../../doc/DATED_PRICE_PREVIEW.md).

ConfirmOptionBooking implements UC-14 for standard shared/private booking confirmation with persisted tickets and transactional inventory conversion; see [booking verification](../../../doc/BOOKING_ENDPOINT.md). CancelOptionBooking implements UC-15 with atomic claim release and ownership/redemption/departure validation; see [cancellation verification](../../../doc/BOOKING_CANCELLATION_ENDPOINT.md).

DiscoverSavedSupplierProducts implements UC-10; QuerySupplierReferencePrices supplies current prepared onboarding prices. The four standard product endpoints use these saved queries. See [supplier product verification](../../../doc/SUPPLIER_PRODUCT_ENDPOINTS.md).

Each interface documents its intended behavior and open decisions. Shared application views,
failures, paging and target types live in `UseCaseContract`; they are not new domain aggregates.
Unimplemented contracts remain structural shapes; creation and draft-edit inputs have implemented boundary/domain validation.
Methods use the project's existing `Result` type and never return mutable aggregate instances.
Authenticated environment/actor values must come from trusted adapters. An admin command key is
required for duplicate-safe creation, draft edits and remote requests; the shared shape allows it to be absent
for queries. Contract inputs are not proof of authorization.

| Use case | Interface |
|---|---|
| UC-01 | [CreateDraftProductUseCase](CreateDraftProductUseCase.java) |
| UC-02 | [EditProductContentUseCase](EditProductContentUseCase.java) |
| UC-03 | [AddDraftOptionUseCase](AddDraftOptionUseCase.java) |
| UC-04 | [ConfigureOptionUseCase](ConfigureOptionUseCase.java) |
| UC-05 | [ConfigureInventoryAllotmentUseCase](ConfigureInventoryAllotmentUseCase.java) |
| UC-06 | [PreviewOptionUseCase](PreviewOptionUseCase.java) |
| UC-07 | [RecordRemoteLinksUseCase](RecordRemoteLinksUseCase.java) |
| UC-08 | [EnableLocalSalesUseCase](EnableLocalSalesUseCase.java) |
| UC-09 | [DisableOrArchiveSalesUseCase](DisableOrArchiveSalesUseCase.java) |
| UC-10 | [DiscoverSupplierProductsUseCase](DiscoverSupplierProductsUseCase.java) |
| UC-11 | [QueryAvailabilityUseCase](QueryAvailabilityUseCase.java) — implemented by QueryOptionAvailability; [checked scope](../../../doc/AVAILABILITY_ENDPOINT.md) |
| UC-12 | [ReserveDepartureUseCase](ReserveDepartureUseCase.java) — implemented by ReserveOptionDeparture; [checked scope](../../../doc/RESERVATION_ENDPOINT.md) |
| UC-13 | [ReleaseReservationUseCase](ReleaseReservationUseCase.java) — implemented by ReleaseOptionReservation; [checked scope](../../../doc/RESERVATION_CANCELLATION_ENDPOINT.md) |
| UC-14 | [ConfirmBookingUseCase](ConfirmBookingUseCase.java) |
| UC-15 | [CancelBookingUseCase](CancelBookingUseCase.java) |
| UC-16 | [HandleBookingAmendmentUseCase](HandleBookingAmendmentUseCase.java) |
| UC-17 | [InspectBookingsAndHoldsUseCase](InspectBookingsAndHoldsUseCase.java) |
| UC-18 | [ExpireHoldsUseCase](ExpireHoldsUseCase.java) |
| UC-19 | [HandleRemoteDeactivationUseCase](HandleRemoteDeactivationUseCase.java) |
| UC-20 | [RequestRemoteReactivationUseCase](RequestRemoteReactivationUseCase.java) |
| UC-21 | [RefreshEligibilityAndAvailabilityUseCase](RefreshEligibilityAndAvailabilityUseCase.java) |
| UC-22 | [RecordTicketRedemptionUseCase](RecordTicketRedemptionUseCase.java) |

Discovery and inspection have separate query methods within their documented use case.
Amendment has separate reserve/confirm/cancel methods; it is not a new wire endpoint or an
atomic replacement command. Refresh and outbound delivery are also separate operations.
Single-day inventory changes are atomic; batch results describe partial progress.

Before implementation, settle pricing/FX/tolerance, inventory pool definitions and allocation,
source eligibility, retry identity, hold duration and operational ownership as described in the
use-case document. No manual on-request approval or supplier-initiated refund operation is
introduced by these contracts. Supplier cancellation/recovery would need its own agreed workflow.

Additional delivered contracts: EditDraftOptionContentUseCase, RemoveDraftOptionUseCase and SplitDraftPickupOptionUseCase. Product/option content edits and additions return the saved ProductView; they do not calculate readiness.

ConfigureOptionScheduleUseCase is the implemented schedule-only part of UC-04. It preserves all other OptionConfiguration sections and does not calculate readiness. See [schedule delivery](../../../doc/OPTION_SCHEDULE_CONFIGURATION.md).
