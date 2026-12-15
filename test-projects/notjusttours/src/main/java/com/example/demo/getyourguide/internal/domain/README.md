# GetYourGuide domain

Aggregate roots: GygProduct, GygInventoryDay, GygReservation, GygBooking.
Each has a framework-free DDD repository interface in its own package.

GygProduct owns GygOption; GygInventoryDay owns InventoryClaim. There is no independent repository
for either child entity. Options can expose multiple daily starts, and commitments retain their
selected departure and complete configuration/price snapshots.

The domain remains annotation-free. Aggregates/entities expose detached State records via snapshot()
and reconstruction via restore(). Aggregate restore takes a persistence version: -1 for unsaved state,
then 0 or greater after saving. Repository.save returns a new instance with the advanced version;
callers must use that returned instance for later writes. Collections are copied at the state boundary.
Reconstruction is for persistence, not a substitute for validated business factories.

Persistence is implemented under ../infrastructure/persistence using Spring JDBC and PostgreSQL.
See its README for transaction requirements, schema and tests. Saves and locking reads require a
caller-owned read-write transaction so multi-aggregate inventory changes can commit together.

Draft factories and product-owned content/add/wording/remove/split/schedule/pricing transitions are implemented, using shared Translated text.
RetailPricingPolicy.FromSource applies explicit markup or commission to a complete NET amount with one rounding. PreviewPriceCalculation composes dated source unit NET and transfer costs or managed ticket quantities for admin samples. Sales transitions, GYG inventory arithmetic and remaining configuration handlers are deferred. Repository persistence does not make the certification
controllers use this domain. No source catalog/fulfilment/payment records are written.

Design: ../../doc/domain-structure.md. Current delivery: ../../doc/IMPLEMENTATION_STATUS.md.
