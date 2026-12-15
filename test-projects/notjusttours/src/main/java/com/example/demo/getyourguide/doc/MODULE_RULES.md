# GetYourGuide module rules

Owner decisions: 2026-09-08; dependency and inventory direction revised 2026-09-13.

1. GetYourGuide must not import other business modules or export Java contracts for them to consume. Source integration uses GYG-owned internal gateways and DTOs; transport adapters must not introduce foreign Java dependencies. This replaces the earlier permission to import public catalog APIs. Shared technical value types remain subject to rule 3. Existing source preparation gateways now use authenticated HTTP; the new seat gateway remains simulated.
2. Keep the channel's aggregates, entities, value objects and repository interfaces inside GYG. Its domain remains free of Java framework annotations.
3. Reuse the existing shared `Translated<String>` object for product and option titles/descriptions. Keep every available translation when copying; do not flatten to one locale or create another translated-text type.
4. Validate selected sources at creation time. Reactions to subsequent excursion/catalog changes are deferred until later event listeners. No listeners or automatic parent/sibling updates are part of this delivery.
5. Source aggregates are read-only during GYG setup. Source prices, transfer rules and schedules remain owned by their existing modules.
6. Create the product and all selected options atomically. A repeated identical command must replay its original result.
7. Local draft creation does not publish a remote activity, allocate seats, or enable sales.
8. Product and inventory admin reads are implemented. Additional readiness and live integration reads remain separate work.

Enforcement locations: backend `GetYourGuideDependencyTest` now checks both directions and the module declaration permits only shared dependencies. Modulith's `ModularityTests` and the frontend GYG dependency test provide additional checks. Frontend app routes may compose the GYG public UI; other business modules may not import it.

Inventory: [implementation and remaining integration](SHARED_SEAT_INVENTORY_IMPLEMENTATION.md), based on the [shared seat inventory plan](SHARED_SEAT_INVENTORY_PLAN.md). GYG persists shared pool balances and channel sales limits bounded by source facts. The source adapter is a documented fake; real listeners and cross-channel seat-claim coordination remain future work.
