# promocode — Infrastructure Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 9 files reviewed · docs-only review, no code changed_
_Scope: `promocode/internal/infrastructure` (4 package-private `*JpaRepository` interfaces, 4 `@Repository *RepositoryAdapter` classes, `PromoCodeDiscountResolver`)_

## What's already good

- Textbook port/adapter layout: every JPA interface is package-private, every adapter is a thin `@Repository` pass-through implementing the domain port, and nothing outside `infrastructure` ever sees a Spring Data type.
- `PromoCodeDiscountResolver` being deliberately **uncached** — with a written rationale (freshness of `redeemedCount`/`active` matters, checkout is not a page render) contrasted against `MarkupResolver` — is exactly the kind of documented judgment call reviews hope to find. Its placement in `infrastructure` also matches the markup module's resolver (`markup/internal/infrastructure/MarkupResolver.java`), so the codebase stays consistent.
- The two business-critical unique indexes (`ux_promo_codes_code`, `ux_promo_redemptions_order`) are declared on the entities *and* present in the hand-maintained `db/create.sql:46-47`, so the jOOQ source and runtime schema agree today.

## Findings

### Logic & correctness

#### I1 [MED] The persistence layer offers no atomic counter update — the enabler of D1/A1
- **Where:** `promocode/internal/domain/PromoCodeRepository.java:8-26` (only `save`-style methods), `promocode/internal/infrastructure/PromoCodeJpaRepository.java:10-21`; schema `src/main/resources/db/create.sql:47` (`promo_codes` has no `version` column).
- **Problem:** The only way to change `redeemedCount` is load-entity → `redeem()` → `save`, a read-modify-write with neither optimistic locking nor a conditional guard. The domain/application findings (D1, A1) describe the consequences; the fix physically lands here.
- **Fix:** Add to the port something like `boolean incrementRedeemedIfAllowed(UUID id)` and implement it in the JPA interface as `@Modifying @Query("update PromoCode p set p.redeemedCount = p.redeemedCount + 1 where p.id = :id and p.active = true and (p.maxRedemptions is null or p.redeemedCount < p.maxRedemptions)")`, returning `updateCount == 1`. `RedeemPromoCodeHandler` then acts on the boolean (record + WARN on `false`, per A1). This keeps the domain port free of Spring types (a plain `boolean` method) and eliminates the race in one statement.
- **Effort:** S (in this layer; M end-to-end with handler + tests)

### Organization

#### I2 [LOW] `countByPromoCodeId` is a dead three-layer chain
- **Where:** `promocode/internal/domain/PromoCodeRedemptionRepository.java:13-14`, `promocode/internal/infrastructure/PromoCodeRedemptionRepositoryAdapter.java:28-31`, `promocode/internal/infrastructure/PromoCodeRedemptionJpaRepository.java:12`.
- **Problem:** The method is declared through port, adapter and JPA interface but has zero callers. Its Javadoc sells it as "the source of truth `redeemed_count` can be rebuilt from" — but no rebuild/reconcile job exists anywhere in the module, so the safety net it advertises is aspirational.
- **Fix:** Either wire it (a small admin stats/reconcile usage — pairs naturally with queries Q4 and the over-cap logging of A1) or delete the chain until needed.
- **Effort:** S

### Readability

#### I3 [LOW] Resolver Javadoc undercounts its own call frequency
- **Where:** `promocode/internal/infrastructure/PromoCodeDiscountResolver.java:14-16` ("resolution is one indexed lookup per checkout — not per page render"); actual caller `cart/internal/order/application/ApplyPromoUseCase.java:58-66` (one `discountFor` per excursion line, in a loop).
- **Problem:** The apply flow calls the resolver once **per order line**, each doing its own `findByCode` for the same code — for a 5-line order that's 5 identical indexed lookups per apply, not 1. Harmless at these volumes, but the Javadoc's cost claim (the stated justification for skipping the cache) is factually off.
- **Fix:** Reword to "a handful of indexed lookups per checkout"; if line counts ever grow, the cart-side loop is the place to hoist the lookup, not a cache here.
- **Effort:** S

### Performance

#### I4 [LOW] `findAllByOrderByCreatedAtDesc` is the unbounded feeder of the in-memory code listing
- **Where:** `promocode/internal/infrastructure/PromoCodeJpaRepository.java:20`, exposed as `findAllNewestFirst` (`PromoCodeRepositoryAdapter.java:55-58`).
- **Problem:** The only listing query materializes every promo code ever created, on every unfiltered admin list request. Batches are up to 500 codes per worker, so the table grows structurally, not incidentally. The pagination consequence is written up as queries Q1; this is the repository-level note that any fix needs a paged/filterable finder here (derived query with `Pageable`, or jOOQ).
- **Fix:** When Q1 is addressed, add a paged finder and retire this method rather than layering filtering on top of it.
- **Effort:** S (this layer)

## Minor items (uncurated)

- `TravelAgencyJpaRepository` is an empty `JpaRepository` extension — fine, but a one-line comment ("inherited CRUD is sufficient") would prevent "is this unfinished?" double-takes.
- Adapters do not declare `@Transactional`; they correctly rely on the application layer owning boundaries and `SimpleJpaRepository`'s own transactions for single calls — consistent with the rest of the codebase, no change wanted.
