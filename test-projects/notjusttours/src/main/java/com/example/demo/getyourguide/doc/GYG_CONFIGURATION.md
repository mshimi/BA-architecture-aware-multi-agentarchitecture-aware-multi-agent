# GYG module configuration

The product list opens **GYG settings** in a dialog. Settings belong to one environment: Sandbox, Certification or Production. Each starts unconfigured; there is no assumed commission or lead time.

## Admin settings

- **Commission percentage:** the agreed deduction from the selling price, from 0 to less than 100 with at most four decimal places. This records the agreement locally; it does not change the GYG contract.
- **Minimum booking lead hours:** 0–8760 whole hours before a departure. A resolved departure offset determines the deadline. New bookings close exactly at the deadline; zero means at departure.

`GygConfiguration` is the domain aggregate; `GygConfigurationRepository` is its DDD repository. `GygConfigurationUseCase` documents the application boundary. V29 adds only `gyg_configuration`. Saves record actor/time and use optimistic versions to reject stale concurrent writes. GET/PUT `/api/admin/getyourguide/environments/{environment}/configuration` require the existing admin authorization.

## Source-cost pricing

New source policies use **profit markup on cost after commission**:

`selling = round_up(complete_source_cost × (1 + profit_percentage / 100) / (1 - commission_percentage / 100))`

Complete cost includes pickup once. Commission comes from the current environment configuration for every new dated price calculation. Zero profit covers cost and commission only. The backend rejects missing commission, invalid inputs and any calculated receipt below complete source cost. Rounding up protects the cost floor at currency precision. Existing legacy percentage policies remain readable; new previews also check their cost floor against current commission. Editing a legacy policy explicitly changes it to the new profit method; its old percentage is not silently treated as profit.

Managed selling prices remain as entered. Configuration changes never rewrite booked prices or product snapshots. The current preview includes configuration revision, commission and booking deadline in its notices.

## Integration boundary

This first configuration implementation supplies **environment defaults**. Per-option commission/lead-time overrides are not implemented yet. Lead time is calculated and reported in the dated admin preview; the existing certification Supplier API and future booking orchestration still need to consume this rule to enforce live cutoffs. No listener, outbound push or automatic remote configuration change is introduced here.

## Validation

Focused tests cover commission recovery, profit after deduction, current-rate recalculation, missing configuration, legacy loss-making prices, rounding, deadline boundaries, environment isolation, persistence, stale writes and existing pricing/product behavior. Browser verification covers dialog validation, save/reopen, environment switching, cancel and mobile layout. Test commercial settings must be removed after browser verification; the administrator supplies actual values.
