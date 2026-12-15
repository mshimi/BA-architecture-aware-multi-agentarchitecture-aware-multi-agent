# booking — Cart Sub-module Review

_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 40 files reviewed · docs-only review, no code changed_
_Scope: `cart/internal/cart/**` — sub-packages `application/`, `domain/`, `infrastructure/`, `web/` (+ `web/inputs`, `web/views`). Contract records in the `cart` module root, `cart/internal/shared`, `cart/internal/external` gateways and `cart/internal/order` were read for context only (owned by other reviewers)._

> **Scope adaptation:** the brief located this sub-module at `booking/internal/cart/**`. That package no longer exists — the cart (and order) sub-modules live in the top-level **`cart` module** (`com.example.demo.cart.internal.cart`), which the fulfilment module consumes via `OrderEvent.Paid` + the `PaidOrders` port. This file reviews the real location; all paths below are relative to `src/main/java/com/example/demo/`. Several in-code Javadocs still say "booking module" (see D4 / CC-8), which is likely why the brief's map was stale.

---

## Domain

### What's already good

- `State` is a genuinely encapsulated value object: the `Status` enum is `private` (`domain/State.java:21`), callers only get `isActive()/isExpired()/expire()`, and `expire()` is idempotent — the soft-delete semantics of `CartItem.remove()` fall out of it cleanly.
- Duplicate detection by *booking selection* is a deliberate, well-documented `equals` design: `ExcursionCartItem.equals` compares type + party + departure + excursion id and explicitly ignores id/owner/priced snapshots (`domain/ExcursionCartItem.java:163-179`); `TransferCartItem` mirrors it with an ordered `(tripId, date, time)` selection key (`domain/TransferCartItem.java:165-170`).
- `TransferContextualFields` is a model piece of pure domain logic: deterministic field ids via `UUID.nameUUIDFromBytes` so the seed→fill round trip is stable (`domain/TransferContextualFields.java:100-109`), leg-prefixed trilingual labels with English fallback, and per-leg de-duplication (hotel→airport asks for one room number).
- `TransferCartItem.bookingComplete()` re-derives completeness live instead of trusting the stored column, so items persisted before a rule change are re-judged at the pay gate — and the Javadoc says exactly that (`domain/TransferCartItem.java:113-122`).
- Price-staleness is a designed-for problem: quotes are frozen at add (breakdown + `CommercialsRefs` snapshots), and staleness is bounded by the 30-minute hold TTL (`CartConfig.holdMinutes`) plus the checkout-side extension budget (`CartItem.extendedCount`, `domain/CartItem.java:168-177`).

### Findings

#### Logic & correctness

##### D1 [MED] `CartConfig.maxValue` is never enforced anywhere
- **Where:** `cart/internal/cart/domain/CartConfig.java:43-49`, `cart/internal/cart/domain/Cart.java:59-75`
- **Problem:** `CartConfig`'s Javadoc promises the cart is validated against "how much it may be worth" (`CartConfig.java:19-21`) and a `maxValue` (default 3 000 EUR) is stored and schema'd (`db/create.sql:8`), but `Cart.addNewItem` checks only the three count limits — no code in the main source tree reads `maxValue` (verified by grep). A cart can reach 20 × any price.
- **Fix:** enforce it in `Cart.addNewItem` (sum of `item.breakdown().grandTotal()` — items are all quoted in the supplier cost currency, so a conversion step via the currency gateway is needed if currencies can mix), throwing a new `CartException.CartValueExceeded`; or delete the field and its columns if the limit is not wanted.
- **Effort:** M

##### D2 [MED] A non-default `CartConfig` cannot be created — the "tunable limits" feature is unreachable
- **Where:** `cart/internal/cart/domain/CartConfig.java:58-78`, `cart/internal/cart/infrastructure/CartConfigRepositoryAdapter.java:29-31`
- **Problem:** `CartConfig`'s only factory is `defaultConfig()` (fixed singleton id, `CartConfig.java:70`), the constructor is private, and the repository adapter's `save` refuses anything carrying the default id — so no code path can ever persist a row into `cart_configs`; `findActiveOrDefault` will return the built-in default forever. The Javadoc ("so the limits can be tuned and stored per deployment", `CartConfig.java:20`) is an unimplemented promise, and the tests say so out loud: "The count/value limits need a configurable CartConfig, which has no public factory yet" (`src/test/.../AddCartItemCartRulesIntegrationTest.java:18`).
- **Fix:** add a `CartConfig.of(...)` factory with a fresh id (mirroring `TransferBookingFieldsConfig.of`, `domain/TransferBookingFieldsConfig.java:59-61`) and an admin endpoint on the currently empty `CartAdminController`; until then the entity + table are dead weight.
- **Effort:** M

#### Readability

##### D3 [LOW] `Cart.config` is a public field with a duplicate accessor
- **Where:** `cart/internal/cart/domain/Cart.java:21`, `:100-102`
- **Problem:** `public final CartConfig config;` breaks the module's otherwise strict encapsulation style, and `config()` exists three lines further down doing the same job — two ways to read the same thing, one of them a public field on an aggregate-style class.
- **Fix:** make the field private; keep `config()`.
- **Effort:** S

##### D4 [LOW] Javadoc still attributes the cart domain to the booking module
- **Where:** `cart/internal/cart/domain/CartEvent.java:11`, `cart/internal/cart/domain/CommercialsRefs.java:15-16`, `cart/internal/cart/application/AddCartItemUseCase.java:48-49`
- **Problem:** `CartEvent` says "Internal to the booking module (no other module consumes them)", `CommercialsRefs` says the snapshot is "owned by the booking module", and `AddCartItemUseCase` routes reads "through the booking module's `external` … gateways" — all three are leftovers from before the cart was extracted into its own top-level module and are now factually wrong (the events *are* consumed cross-sub-module by `internal/order/application/OrderCartRemovalListener`).
- **Fix:** s/booking module/cart module/ in the three Javadocs; while there, correct CartEvent's "no other module consumes them" claim.
- **Effort:** S

##### D5 [LOW] Accessor style drifts from the codebase convention (`getX()` vs `x()`)
- **Where:** `cart/internal/cart/domain/CartItem.java:180-192`, `cart/internal/cart/domain/ExcursionCartItem.java:113-146`
- **Problem:** the stated domain convention is record-style accessors (`id()`, not `getId()`); `CartItem` follows it for `id()`/`breakdown()`/`validUntil()` but then adds `getParty()`, `getMarkupId()`, `getBreakdown()` — including a *pair* `party()` (package-private, `CartItem.java:180`) and `getParty()` (public, `:185`) for the same field. The subtype getters (`getExcursion`, `getCommercials`, …) follow the get-style throughout.
- **Fix:** pick one style (the convention says `x()`); the `party()`/`getParty()` pair should collapse to one accessor.
- **Effort:** S

### Minor items (uncurated)

- `ExcursionCartItem.fillBookingFields` overrides `CartItem.fillBookingFields` without `@Override` (`domain/ExcursionCartItem.java:155`); the transfer sibling has it (`domain/TransferCartItem.java:125`).
- After `Cart.removeItem`, the expired item deliberately stays in the in-memory collection (`domain/Cart.java:80-89`) — but `countOf` and `isDuplicate` still count it, so a hypothetical remove-then-add in one aggregate lifetime would wrongly hit `DuplicateItem`/limits. Latent only (every request loads a fresh cart today).
- `CartItem.remove()` dereferences `state` unguarded (`domain/CartItem.java:104`) while `isExpired()`/`validUntil()` right above are null-tolerant — inconsistent defensiveness.
- Duplicate detection ignores the pickup place: same excursion/date/party with a *different* pickup hotel is rejected as a duplicate (`domain/ExcursionCartItem.java:163-179`). Looks intentional ("selection"), but worth a Javadoc sentence since pickup arguably is part of the selection.
- For a round-trip transfer with different suppliers per leg, `CartItem.markupId` records only the outbound leg's markup (`application/AddCartItemUseCase.java:257-260`) while the breakdown correctly prices each way with its own percentage — the column's Javadoc ("The markup applied when pricing this item", `domain/CartItem.java:146`) oversells it.
- `CartRepository` has no Javadoc and redundant `public` modifiers on interface methods (`domain/CartRepository.java:8-10`); naming is also inconsistent with its sibling (`getByUserIdAndType` vs `findAllActiveByOwner`). `CartConfigRepository` has stray indentation (`domain/CartConfigRepository.java:7`).

---

## Application

### What's already good

- Ownership scoping is uniform and correct: every command carries `userId + OwnerType` and every use case loads *the owner's* cart before touching an item (`RemoveCartItemUseCase.java:36-37`, `FillBookingFieldsUseCase.java:52`), so an item id from another owner's cart simply isn't found — no cart endpoint relies on the missing global authorization (see CC-1).
- The guest→customer merge is a textbook Modulith flow: `CartMergeListener` reacts to `security`'s `GuestAuthenticated` (whose `guestId` comes from a *verified* guest token, per its Javadoc), the use case is idempotent under event redelivery, and duplicate selections are skipped via the domain `equals` (`MergeGuestCartUseCase.java:31-44`).
- `AddCartItemUseCase`'s sealed `Command` hierarchy pattern-matched in `buildItem` (`AddCartItemUseCase.java:107-112`) keeps one entry point while the two service kinds stay fully typed; prices are always re-quoted server-side and never taken from the client (`web/inputs/AddToCartInput.java:137`).
- `FillBookingFieldsUseCase.fillMany` is genuinely all-or-nothing — every referenced id is validated before any mutation (`FillBookingFieldsUseCase.java:58-66`) — and the record-not-reject answer semantics are documented consistently from use case to input to view.

### Findings

#### Logic & correctness

##### A1 [HIGH] Cart rules are enforced only in memory — concurrent adds bypass duplicate/limit checks, and whole-cart saves lose concurrent updates ✅ Fixed 2026-07-26 (parts 1 and 3; part 2 open)

> **What landed:**
> - **(1) `@Version Long` on `CartItem`** (migration `V14`) — the whole-cart rewrite can no longer silently clobber a concurrent single-item change; the stale write fails instead.
> - **(3) the duplicate/limit race** is closed by a locking read: `AddCartItemUseCase` loads through `getByUserIdAndTypeForUpdate`, the `FOR UPDATE` variant added for checkout in order-shared A2. The second simultaneous add waits, re-reads, sees the first item and refuses it. Chosen over the suggested partial unique index, which would have had to span seven columns including a JSON `children` field — brittle, and it cannot express "same party" reliably.
>
> **(2) is still open:** `CartRepositoryAdapter.save` still re-persists every item rather than only what changed. With `@Version` in place the consequence is now a loud optimistic-lock failure rather than silent data loss, so it is a performance and ergonomics fix rather than a correctness one.
- **Where:** `cart/internal/cart/application/AddCartItemUseCase.java:82-91`, `cart/internal/cart/infrastructure/CartRepositoryAdapter.java:31-35`, `cart/internal/cart/domain/CartItem.java` (no `@Version`), `db/create.sql:9` (no unique constraint)
- **Problem:** `execute` is load → check-in-memory → save with no locking, no optimistic `@Version` on `CartItem`, and no DB uniqueness over the selection. Two concurrent adds (a double-click on "Add to cart" — exactly the case `DuplicateItem` exists for) both load the cart before either saves, both pass `isDuplicate`/`maxElements`, and both insert: duplicate items and limit overshoot, and the customer can pay twice for the same excursion at checkout if they don't notice. Separately, `CartRepositoryAdapter.save` re-persists **every** item in the cart, so a concurrent single-item change (e.g. a `fillBookingFields` on item X racing an add) can be overwritten by the stale copy of X carried in the other request's cart — a silent lost update on booking data.
- **Fix:** (1) add `@Version` to `CartItem` so stale writes fail instead of clobbering; (2) persist only what changed (the new item on add, the touched items on fill/remove) instead of `saveAll(cart.items())`; (3) back the duplicate rule with a partial unique index on active rows (e.g. `(owner_id, owner_type, excursion_id, departure_date, time_slot, adults, children)` where `status='ACTIVE'`) or take a per-owner advisory lock in `execute`.
- **Effort:** M

##### A2 [MED] Guest-cart merge ignores every cart limit
- **Where:** `cart/internal/cart/application/MergeGuestCartUseCase.java:31-44`
- **Problem:** the merge works on raw `CartItemRepository` lists and never consults `Cart`/`CartConfig` — a customer cart with 20 items merged with a guest cart of 20 becomes a 40-item cart, breaching `maxElements` and the per-kind caps that `AddCartItemUseCase` enforces. Duplicates are skipped, limits are not.
- **Fix:** after the duplicate filter, cap the moved list so `customerItems.size() + moved.size()` stays within the active `CartConfig` limits (drop the overflow — oldest guest items first — and log it), or route the merge through `Cart.addNewItem` semantics.
- **Effort:** S

#### Performance

##### A3 [MED] Single-item operations rewrite the whole cart
- **Where:** `cart/internal/cart/application/RemoveCartItemUseCase.java:41`, `cart/internal/cart/application/FillBookingFieldsUseCase.java:67`, `cart/internal/cart/infrastructure/CartRepositoryAdapter.java:32`
- **Problem:** removing one item or filling one item's fields calls `cartRepository.save(cart)`, which `saveAll`s every active item — for a 20-item cart that is 20 Hibernate merges, each re-serializing up to ~10 `jsonb` columns (breakdowns, ways, booking fields, snapshots), to change one row. It also maximizes the lost-update window described in A1.
- **Fix:** have `Cart.removeItem`/`fillBookingFields` return the touched item(s) and persist only those via `CartItemRepository.save/saveAll`; keep `save(cart)` for the add path if convenient (it still only *needs* the new item).
- **Effort:** M

#### Organization

##### A4 [LOW] `@Transactional` at class level on the add use case, spanning all quoting
- **Where:** `cart/internal/cart/application/AddCartItemUseCase.java:51-53`
- **Problem:** the module convention is `@Transactional` on public methods; here it sits on the class, and the single transaction wraps every cross-module read (catalog quote, transfer quote per leg, markup, geography, customer profile) before the first write — a long-held connection for what is mostly read work. Sibling use cases annotate methods (`TransferBookingFieldsConfigUseCase.java:24,30`).
- **Fix:** move the annotation to `execute` (convention), and consider quoting outside the write transaction if add-to-cart latency ever matters.
- **Effort:** S

#### Readability

##### A5 [LOW] The prefill machinery is duplicated wholesale for the two gateway enums
- **Where:** `cart/internal/cart/application/AddCartItemUseCase.java:209-228` vs `:313-332`
- **Problem:** `isProfileSource` + `prefillValue` exist twice, structurally identical, because `CatalogGateway.Quote.Prefill` and `ExcursionRefGateway.Prefill` are two copies of the same enum. Any change to prefill semantics must be made twice; the two `switch`es have already started to drift only in whitespace.
- **Fix:** map both gateway enums onto one internal `Prefill` enum at the gateway boundary (or share a single enum in the module root) and keep one resolver.
- **Effort:** S

### Minor items (uncurated)

- `MergeGuestCartUseCase.Command` (`MergeGuestCartUseCase.java:47-48`) is the only command record without `Objects.requireNonNull` guards.
- `buildTransferItem` called with zero ways (possible only if the web validation is bypassed — `@NotEmpty` guards it today) dies in `MarkedUpPrice.sum`'s `IllegalArgumentException` and would otherwise insert a null `markup_id` into a NOT NULL column (`AddCartItemUseCase.java:241-271`); a `requireNonEmpty(ways)` in the command's compact constructor would make the invariant local.
- `transferFieldsSnapshot` resolves assignments one gateway call per field (`AddCartItemUseCase.java:286-288`) and `TransferBookingFieldsAdminController.toAssignment` does the same (`web/TransferBookingFieldsAdminController.java:67`) — N+1 in shape, harmless at admin-config sizes, worth a batch `bookingFields(List<UUID>)` on the gateway if the set grows.
- `FillBookingFieldsUseCase`'s class Javadoc still opens with "Fills **excursion** cart items' booking fields" (`FillBookingFieldsUseCase.java:20`) although the code (and its own inline comment at `:53-54`) now fills transfers too.

---

## Infrastructure

### What's already good

- Clean port/adapter discipline throughout: plain domain interfaces, package-private `*JpaRepository`s reached only through `@Repository` adapters (`CartItemJpaRepository.java:16`, `CartItemRepositoryAdapter.java:17`), exactly per the module conventions.
- The native-query escape hatch is *documented with its reason*: `State.Status` is private to the value object, so HQL can't reference it and the adapter matches row values instead (`CartItemJpaRepository.java:18-22`) — a deliberate trade in favor of domain encapsulation.
- The two config singletons (`CartConfig`, `TransferBookingFieldsConfig`) share one coherent newest-row-wins pattern with never-persisted built-in defaults, and the transfer variant is fully wired end-to-end (`TransferBookingFieldsConfigRepositoryAdapter.java:22-33`).

### Findings

#### Logic & correctness

##### I1 [LOW] SQL and domain disagree at the exact expiry instant
- **Where:** `cart/internal/cart/infrastructure/CartItemJpaRepository.java:28` vs `cart/internal/cart/domain/State.java:70-73`
- **Problem:** the query keeps items with `valid_until >= :now` (active *at* the deadline) while `State.isExpired()` returns true when `!Instant.now().isBefore(validUntil)` (expired *at* the deadline). An item loaded in that one instant is in the cart yet reports `isExpired() == true`.
- **Fix:** change the SQL to `c.valid_until > :now`.
- **Effort:** S

#### Organization

##### I2 [MED] Cart infrastructure hard-codes the order sub-module's tables and status literal
- **Where:** `cart/internal/cart/infrastructure/CartItemJpaRepository.java:29-32`
- **Problem:** `findActiveByOwner`'s `NOT EXISTS` reaches into `order_items`/`orders` and matches `o.status = 'PAID'` as a string. The cart sub-module now silently depends on the order sub-module's table names and enum spelling — a rename or a new "settled" status breaks the *cart* query at runtime with no compile-time signal, and the "shared-row order model" rule is duplicated in SQL where nobody owning `OrderStatus` will look for it.
- **Fix:** expose the rule from the order side — e.g. an order-owned repository method `paidItemIds(Collection<UUID>)` composed in `CartRepositoryAdapter`, or a DB view `paid_order_items` owned by the order sub-module that this query joins; at minimum add a test pinning `OrderStatus.PAID.name()` to the literal.
- **Effort:** M

##### I3 [LOW] Saving a cart also "saves" the config
- **Where:** `cart/internal/cart/infrastructure/CartRepositoryAdapter.java:33`, `cart/internal/cart/infrastructure/CartConfigRepositoryAdapter.java:27-34`
- **Problem:** `save(cart)` calls `cartConfigs.save(cart.config())` on every add/remove/fill, though a cart operation never changes the config. Today it happens to be a no-op (the config in play is always the built-in default, which the guard refuses — see D2), but the moment D2 is fixed every cart write re-merges the config row. The config is read-only context for the cart, not part of its change set. (Also style: `if(cartConfig.id().equals(...) )` at `CartConfigRepositoryAdapter.java:29` breaks the formatting conventions.)
- **Fix:** delete the `cartConfigs.save` line from `CartRepositoryAdapter.save`.
- **Effort:** S

#### Performance

##### I4 [MED] ~~No index supports the cart's only query~~ ✅ fixed 2026-08-10
- **Was:** `findActiveByOwner` filtered `owner_id, owner_type, status, valid_until` and anti-joined
  `order_items.order_item_id` with no index on any of it — a sequential scan on every storefront page
  (the cart badge), against a table that only grew (I5).
- **Fixed as proposed:** `idx_cart_items_owner_active` (partial, `(owner_id, owner_type) where
  status = 'ACTIVE'`) and `idx_order_items_cart_item` (`order_item_id`), in `db/create.sql` and the
  dev database.

##### I5 [MED] ~~`cart_items` grows forever — expired guest rows are never purged~~ ✅ fixed 2026-08-10
- **Was:** soft deletes by design + expiry as a status/timestamp flip + a fresh guest id per visitor =
  an append-only table of garbage, scanned by every I4 query.
- **Fixed as proposed:** `PurgeCartItemsJob` (nightly, 03:20) deletes rows that are expired past a
  3-day retention AND referenced by no `order_items` line — the anti-join keeps ordered rows as the
  order's history, with the FK as the database-level backstop.

---

## Web

### What's already good

- `CartView` is a deliberately *sales-only* read model with the security rationale written where it matters: supplier cost, markup and FX internals never cross the wire "because the endpoint is reachable by every guest and anything serialized here is visible in the browser. … never widen this one" (`web/views/CartView.java:35-49`). The cancellation view even strips policy ids/names (`:165-187`).
- `ownerOf` is a tight, defensive sealed-switch mapping of the principal to a cart owner — guests and customers only, `AccessDeniedException` for anything else even though path rules already block it (`web/CartStorefrontController.java:186-197`).
- `AddToCartInput` validation is genuinely strong where it counts: cross-field `@AssertTrue` payload/serviceType match, ways bounded 1..2, 5-minute-step `timeSlot` pattern, child ages 0–17 (`web/inputs/AddToCartInput.java:75-84`, `:141-144`, `:101-104`, `:42-43`).
- The polymorphic `serviceType` discriminator on `CartItemView` mirrors the domain hierarchy one-to-one, with the naming collision against the excursion's own `type` thought through and documented (`web/views/CartView.java:81-92`).

### Findings

#### Logic & correctness

##### W1 [MED] The badge count loads and hydrates the entire cart — and counts items the cart view hides
- **Where:** `cart/internal/cart/web/CartStorefrontController.java:77-81`
- **Problem:** `getCartCount` (called by the AppBar on effectively every storefront page) runs the full `findActiveByOwner` — materializing every item entity including ~10 `jsonb` columns of breakdowns/ways/booking fields — to call `.size()`. Its Javadoc claims "a lightweight read … no pricing / enrichment", which is only true of what it *returns*. Additionally it counts *all* active items, while `CartViewAssembler` drops excursions that are no longer live (`web/CartViewAssembler.java:48-49`) and checkout excludes them too (`internal/order/application/CheckoutCartUseCase.java:124`) — so the badge can say 3 while the cart page renders 2, indefinitely.
- **Fix:** add `long countActiveByOwner(UUID, OwnerType)` to the `CartItemRepository` port backed by a `select count(*)` (same predicate as I4's index); either accept the liveness mismatch with a Javadoc note or fold the live-card check into a periodic sweep — don't quote per badge render.
- **Effort:** S

##### W2 [MED] Every add-to-cart failure collapses to a bare 409, every fill/remove failure to a bare 404 ✅ Fixed 2026-07-26
- **Where:** `cart/internal/cart/web/CartStorefrontController.java:119-121`, `:144-145`, `:165-166`, `:178-179`
- **Problem:** the sealed `CartException` hierarchy exists precisely so failures can be mapped distinctly, yet `addToCart` folds `DuplicateItem`, `CartFull`, `TooManyExcursions`, `TooManyTransfers` *and* `NotPriceable` into `409 Conflict` with an **empty body** (`.build()`). The SPA cannot tell "you already have this" from "cart full" from "this pickup isn't served" — and `NotPriceable` (unknown pickup place, excursion not bookable) is not a conflict at all (422 or 404 territory). The module also has no `@RestControllerAdvice`, so nothing else recovers the detail. This is the local face of CC-2.
- **Fix:** exhaustively switch on the failure in the controller (the sealed type makes it a compiler-checked mapping): duplicate/limits → 409, `NotPriceable` → 422, always with a small error body (`code` + message) shaped like the module-advice pattern used elsewhere; same for the fill/remove 404s.
- **Effort:** S
- **Fixed as:** the four folds throw the sealed `CartException` and one `CartExceptionAdvice` maps it — duplicate/limits → 409, `NotPriceable` → **422**, `ItemNotFound` → 404 — each with the shared `ApiProblem` body (`code` + `message`). Chosen over switching inside the controller because the same mapping then serves all four endpoints, which is how catalog already does it (`ExcursionEdits.orThrow`). Throwing after the use case returned rolls nothing back: it has already committed or not. Pinned by `CartFailureResponseIntegrationTest`.


#### Security

##### W3 [MED] No size caps on party or on booking-field answer values — arbitrarily large payloads are persisted and echoed
- **Where:** `cart/internal/cart/web/inputs/AddToCartInput.java:38-43`, `cart/internal/cart/web/inputs/FillBookingFieldsInput.java:15-18`, `cart/internal/cart/web/inputs/FillCartBookingFieldsInput.java:16-19`
- **Problem:** `adults` has `@Positive` but no upper bound and `children` no `@Size` — `adults` directly drives a per-adult `PaxNet` allocation loop (`application/AddCartItemUseCase.java:132-139`), gated only by whatever capacity checks the catalog quote applies (PRIVATE group quotes take the head count as-is). `Answer.value` has no `@Size` at all and the answers/items lists are unbounded — a multi-megabyte string per answer slot is accepted, stored into the item's `jsonb` `booking_fields` column, and re-serialized back out in every subsequent `CartView` (and re-written on every whole-cart save, A3). Guests can do all of this anonymously.
- **Fix:** `@Max` on `adults` (e.g. 50) and `@Size(max=20)` on `children` to match plausible party sizes; `@Size(max≈500)` on `Answer.value`; `@Size` on the `answers`/`items` lists (the answer slots are bounded server-side by `BookingFields.withAnswers`, but reject absurd requests at the door).
- **Effort:** S

#### Readability

##### W4 [LOW] Debug leftover logs the caller's id at INFO on every add
- **Where:** `cart/internal/cart/web/CartStorefrontController.java:96`
- **Problem:** `log.info("addToCart: user id is {} and role is {}", …)` is prose-style debug output on the hottest write path, logging the guest/customer id (an online identifier — personal data in the GDPR sense) into the general log — and it is fully redundant: the domain flow logger already narrates every successful add as structured `CartItemAdded item=… owner=…` (`internal/logging/DomainFlowLogger.java:27`).
- **Fix:** delete the line (or demote to `debug` if the pre-command trace is wanted).
- **Effort:** S

##### W5 [LOW] Web Javadoc drift: phantom FX rate, wrong endpoint path
- **Where:** `cart/internal/cart/web/CartStorefrontController.java:64` , `cart/internal/cart/web/inputs/AddToCartInput.java:19`
- **Problem:** `getCartItems`' Javadoc promises "the FX rate surfaced per item" but no rate field exists anywhere in `CartView`; `AddToCartInput` documents itself as the body of `POST /api/cart/items` while the actual mapping is `POST /api/cart` (`CartStorefrontController.java:91-92`).
- **Fix:** fix both sentences (or, if the SPA expects it, actually surface the rate — the assembler has it in hand).
- **Effort:** S

##### W6 [LOW] Admin replace of the transfer field set accepts unknown and duplicate field ids silently
- **Where:** `cart/internal/cart/web/TransferBookingFieldsAdminController.java:50-56`
- **Problem:** `PUT` stores whatever `bookingFieldId`s arrive: a typo'd id round-trips as `resolved=false` and is then silently dropped from every future transfer's fields (`application/AddCartItemUseCase.java:299-301`); the same id listed twice asks the customer the same question twice. Nothing tells the admin at save time.
- **Fix:** in `set`, resolve each id via the already-injected `ExcursionRefGateway` and 400 on unknowns; de-duplicate by id keeping the first occurrence.
- **Effort:** S

#### Performance

##### W7 [LOW] Cart view assembly is N+1 over the gateways
- **Where:** `cart/internal/cart/web/CartViewAssembler.java:45-49`, `:53-57`
- **Problem:** one `catalog.liveCard` per excursion item and one `geography.city` per card (uncached at this call site; repeated cities re-resolve), plus one `currency.convert` per amount in the views — up to ~40 gateway hops for a full cart, run again after every fill PATCH since those endpoints return the whole re-assembled cart. Bounded by `maxElements = 20`, so LOW — but the shape is quadratic-ish work for a read.
- **Fix:** batch the card lookup (`liveCards(Set<UUID>)`), memoize city resolutions per assemble call, and resolve the FX rate once per (from → display) pair instead of per amount.
- **Effort:** M

### Minor items (uncurated)

- `CartAdminController` is an empty registered `@RestController` scaffold (`web/CartAdminController.java:10-13`) — harmless, but it advertises `/api/admin/carts` in route dumps while serving nothing (pairs with D2's missing admin config surface).
- `BreakdownView` converts each component and the total independently (`web/views/CartView.java:272-279`), so after FX rounding `excursion − offer + transfer` may differ from `total` by a cent; the storefront should always display the converted `total`, never re-derive it — worth a Javadoc sentence.
- `AddToCartInput`'s Javadoc claims it must be a class "so it can carry the `@AssertTrue` cross-field check" (`web/inputs/AddToCartInput.java:23-24`) — records can carry `@AssertTrue` methods just as well; the class form is fine, the justification isn't.
- `@PostMapping()` with empty parens (`web/CartStorefrontController.java:91`) — plain `@PostMapping` everywhere else in the codebase.

---

## Cross-cutting items affecting this module

- **CC-1 (authorization):** no missing ownership check found in this sub-module — every storefront endpoint derives the owner from the verified principal (`web/CartStorefrontController.java:186-197`) and every use case scopes by `userId + ownerType`; path rules restrict `/api/cart/**` to GUEST/CUSTOMER (`security/internal/authorization/api/CartApiRules.java:18`). The cart is the *positive* example of the codebase's ad-hoc-in-use-case ownership pattern.
- **CC-2 (error contract):** all four storefront mutation/fill endpoints discard `Result` failure detail and return empty bodies — `web/CartStorefrontController.java:121, 145, 166, 179`; no cart `@RestControllerAdvice`, no `ErrorResponse`. Module-specific mapping fix written up as W2.
- **CC-4 (schema management):** `cart_items` carries 10 `jsonb` columns and a `columnDefinition`-default hack for `extended_count` specifically to survive `ddl-auto=update` (`domain/CartItem.java:173-177`); no indexes beyond the PK and an unindexed FK exist in the hand-maintained `db/create.sql:9,100` (see I4); the duplicate rule and the newest-config-wins rule have no DB-level constraints.
- **CC-7 (test shape):** this sub-module is comparatively well tested — six `AddCartItem*IntegrationTest` suites plus remove/response/enrichment flows and three domain unit tests — but all integration tests boot the full context via `@SpringBootTest` (`src/test/.../CartPricingFixtures.java:69`); `MergeGuestCartUseCase`, `FillBookingFieldsUseCase` (direct) and the count endpoint have no dedicated tests, and the cart-limit rules are untestable until D2's factory exists (`AddCartItemCartRulesIntegrationTest.java:18`).
- **CC-8 (stale docs):** the `cart` module-level `package-info.java` is accurate and current; the staleness here is *class-level* Javadoc still attributing the cart to the booking module (`domain/CartEvent.java:11`, `domain/CommercialsRefs.java:15`, `application/AddCartItemUseCase.java:48`) — written up as D4.
- **CC-9 (dead/unwired):** `web/CartAdminController.java:10-13` is an empty controller scaffold; the `cart_configs` table + `CartConfigRepositoryAdapter.save` path are unreachable dead machinery until D2 is fixed.

## Notes for the root summary

- The review brief's module map is stale: the cart/order sub-modules were extracted from `booking` into the top-level `cart` module; this doc lives at `booking/docs/cart.md` as instructed but reviews `cart/internal/cart/**` — consider relocating it to `cart/docs/` when the consolidated README lands.
- Contract-module (other reviewer): `CatalogGateway.Quote.Prefill` and `ExcursionRefGateway.Prefill` are duplicate enums forcing the duplication in A5 — a shared `Prefill` in the module root would fix both sides.
- Order-side (other reviewer): checkout correctly re-excludes non-live excursions (`internal/order/application/CheckoutCartUseCase.java:124`) — the cart/count mismatch in W1 is view-vs-count only, not a payment risk.
