# promocode — Domain Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 10 files reviewed · docs-only review, no code changed_
_Scope: `promocode/internal/domain` (PromoCode, PromoCodeRedemption, Partner, TravelAgency, Codes, PromoCodeException, 4 repository ports)_

## What's already good

- `PromoCode.checkEligibility` implements the exact fixed rule order the public port documents (deactivated → booking window → travel date → service type → supplier → fully redeemed), and `PromoCodeTest` proves the precedence (`aDeactivatedCodeIsRejectedFirst`, `bookingWindowIsCheckedBeforeTravelDateAndServiceType`) — port contract, implementation and tests all agree.
- `Codes` is a genuinely careful value helper: look-alike-free 32-symbol alphabet (`I/O/0/1` excluded) for printed sheets, `SecureRandom`, 32^8 space, and a single normalize-once convention (stored uppercase + resolver normalizes input) that makes case-insensitive lookup fall out of a plain unique index.
- The sealed `PromoCodeException` hierarchy gives `PromoCodeErrors` an exhaustive switch that breaks at compile time when a new violation is added — the closed-set pattern used exactly as the codebase conventions intend.
- `Partner` unifies agency workers and street promoters behind one entity with factory-enforced invariants (`worker()` requires `agencyId`, `promoter()` forbids it), avoiding two nullable FKs with an XOR check.
- All four repository ports are plain interfaces in domain (no Spring Data types) — clean conformance.

## Findings

### Logic & correctness

#### D1 [HIGH] Redemption counting is lost-update prone and uncapped at write time ✅ Fixed 2026-07-26

> **What landed:** `PromoCodeRepository.tryRedeem(id)` — a single conditional `update … set redeemed_count = redeemed_count + 1 where id = ? and active and (max_redemptions is null or redeemed_count < max_redemptions)`. It replaces load-`redeem()`-save, so concurrent redemptions can no longer lose updates and the cap is enforced at *redemption* time rather than only at apply time. `PromoCode.redeem()` is gone as a public mutator; what remains is a package-private `countRedemptionInMemory()` used by domain tests, with a Javadoc saying why it must not be the production path. The entity Javadoc's "overshoot by one … accepted marketing cost" claim is replaced with a description of the real guard.
>
> **Deliberate consequence:** when a redemption lands over-cap, `redeemed_count` stops at the cap while a `promo_code_redemptions` audit row is still written. The rows stay the truth of what was spent; the counter is now a guard, not a tally. `RedeemPromoCodeHandler` logs a WARN naming code and order so ops sees it.
- **Where:** `promocode/internal/domain/PromoCode.java:207-209` (`redeem()`), Javadoc claim at `promocode/internal/domain/PromoCode.java:28-30`; schema evidence `src/main/resources/db/create.sql:47` (`promo_codes` has no `version` column — contrast `orders` at line 43, which has `version bigint`).
- **Problem:** `redeem()` is an unconditional `redeemedCount++` on a JPA entity with no `@Version` and no conditional guard. Two consequences: (a) concurrent redemptions of the same code are read-modify-write races — the counter silently undercounts (lost update), so `FULLY_REDEEMED` fires late; (b) nothing enforces `maxRedemptions` at write time — the cap lives only in `checkEligibility` (line 192-194), which is evaluated at *apply* time, potentially hours before payment triggers `redeem()`. The entity Javadoc's claim that "two concurrent checkouts can each pass the limit check and overshoot by one" materially understates the window: any number of orders can hold the same last-slot code at checkout and all of them pay later, so the overshoot is unbounded, not ±1. The "rebuildable from the audit rows" escape hatch is also theoretical — nothing in the module rebuilds the counter (see infrastructure I2).
- **Fix:** Replace load-modify-save with an atomic conditional update on the repository port, e.g. `boolean tryRedeem(UUID id)` backed by `update promo_codes set redeemed_count = redeemed_count + 1 where id = ? and active and (max_redemptions is null or redeemed_count < max_redemptions)`; have `RedeemPromoCodeHandler` record the audit row regardless (the customer already paid) but log a WARN when the guard reports over-cap so ops sees it. At minimum add `@Version` so concurrent increments can't silently swallow each other. Update the entity Javadoc to describe the real window. (Companion findings: application A1, infrastructure I1.)
- **Effort:** M

### Organization

#### D2 [LOW] No aggregate events / `AbstractAggregateRoot` — deliberate but undocumented deviation
- **Where:** `promocode/internal/domain/PromoCode.java:42`, `promocode/internal/domain/Partner.java:26`, `promocode/internal/domain/TravelAgency.java:22`.
- **Problem:** The house convention is JPA aggregates extending `AbstractAggregateRoot` publishing public event records; none of the three aggregates does, and no `PromoCodeEvent` interface exists. Today that is harmless — the module has no listeners, no read-side caches to evict, and no consumers of lifecycle changes — but the deviation is nowhere stated, so a future reader can't tell "deliberately eventless" from "not done yet".
- **Fix:** One sentence in `package-info.java` (which needs updating anyway, see README CC-8): the module publishes no events because resolution is deliberately uncached and no other module reacts to promo-code lifecycle. Introduce events only when that changes (e.g. a redemption-stats cache).
- **Effort:** S

### Readability

#### D3 [LOW] Validation altitude is inconsistent across the three aggregates
- **Where:** `promocode/internal/domain/PromoCode.java:146-153` (validates percentage/windows/cap in the factory) vs `promocode/internal/domain/TravelAgency.java:71-76` and `promocode/internal/domain/Partner.java:84-96` (`name.trim()` NPEs on null; blank-name rejection delegated entirely to web `@NotBlank`, acknowledged only in a Javadoc aside at `TravelAgency.java:71`).
- **Problem:** `PromoCode` is self-defending; `TravelAgency`/`Partner` are not — calling their factories programmatically (tests, future batch import, another use case) with a null/blank name either NPEs or persists a blank name. Same layer, two different trust models.
- **Fix:** Add a tiny `requireName(String)` guard (non-null, non-blank after trim) to both factories and `TravelAgency.update`, mirroring how `PromoCode.create` owns its invariants.
- **Effort:** S

### Security

#### D4 [LOW] 4-character custom codes are enumerable
- **Where:** `promocode/internal/domain/Codes.java:23` (`^[A-Z0-9-]{4,32}$`).
- **Problem:** Generated codes are effectively unguessable (32^8), but admins may mint custom codes as short as 4 characters ("SALE", "NILE"). The storefront apply endpoint (cart module) is unauthenticated-guest-reachable and unlimited, and `PromoCodeProvider.Failure` distinguishes `CODE_NOT_FOUND` from every other reason, confirming existence to a prober. Discounts are percent-off marketing codes, so impact is margin leakage plus mis-attribution of a partner's commission stats, not data exposure.
- **Fix:** Raise the custom minimum to 6–8, or keep 4 but document the trade-off on `requireCustom` and rely on cart-side rate limiting (see README notes for the root summary — the endpoint belongs to cart).
- **Effort:** S

## Minor items (uncurated)

- `PromoCode.covers` (`PromoCode.java:199-204`): a null date against a set window fails the window — correct and documented, but only reachable when a caller passes null `departureDate`/`bookingDate`; worth an assert-style comment if the port ever admits nullable dates.
- `PromoCodeException.InvalidCode` echoes the raw admin-supplied value into the message (`PromoCodeException.java:42`) — fine for an admin API, would need escaping if ever surfaced to storefront.
- `PromoCodeRedemption` has no released/reversed marker; if application A2 (release operation) is implemented, decide row-deletion vs. a `released_at` column here first.
