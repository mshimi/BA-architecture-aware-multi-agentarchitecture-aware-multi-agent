# excursionref — Domain Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 12 files reviewed · docs-only review, no code changed_
_Scope: `excursionref/internal/domain/**` — `Slugs` plus the five aggregate sub-packages (`category`, `tag`, `infoitem`, `reviewpoint`, `bookingfield`) with their ports and the `SelectOptionsConverter`_

## What's already good
- Uniform aggregate discipline across all five roots: `AbstractAggregateRoot` + `registerEvent`, static factories (`Category.register`, `InfoItem.create`), record-style accessors, and `@NoArgsConstructor(access = PROTECTED)` as the only Lombok — exactly the house convention.
- The `touch()`/`contentTouched()` pattern makes `activate()`/`deactivate()` idempotent (`Category.java:73-85`): a no-op state change registers no event, so the cache eviction listener and the catalog reconciliation listener stay quiet on redundant writes.
- Repository ports are plain, minimal interfaces (`CategoryRepository`, `TagRepository`, …) with only the operations the handlers need — no Spring Data types in the domain.
- `Slugs.from` (`Slugs.java:15-23`) is a tight, correct normalizer (NFD diacritic strip, collapse, trim), and `BookingField.optionsFor` (`BookingField.java:148-153`) trims and drops blank options at the boundary.

## Findings

### Logic & correctness

#### D1 [MED] Inconsistent slug stability across aggregates ✅ Fixed 2026-08-04

> **What landed:** one policy — slugs are frozen at creation everywhere. `Tag.rename` no longer re-derives (name-only change), `TagHandler.updateName` dropped the now-impossible uniqueness re-check, and the policy is documented on `TagUseCase`/`CategoryUseCase` (slugs are stable storefront reference keys). Integration-tested (`renamingATagKeepsItsSlugStable`).
- **Where:** `excursionref/internal/domain/tag/Tag.java:55` (+ `excursionref/internal/application/TagHandler.java:35-43`) vs `excursionref/internal/application/CategoryHandler.java:42-47`, `excursionref/internal/domain/reviewpoint/ReviewPoint.java:70-74`, `excursionref/internal/domain/bookingfield/BookingField.java:103-110`
- **Problem:** `Tag.rename` re-derives the slug from the new name, while a `Category`/`ReviewPoint` rename and a `BookingField` label edit keep the slug/code frozen at creation. Both slugs are exposed to the storefront as reference keys (`catalog/internal/web/storefront/StorefrontExcursionMapper.java:284,299` builds `NamedRef(id, slug, name)`), so tag slugs are unstable (renaming breaks any frontend URL/filter keyed on them) while category slugs silently drift away from their display name. Neither behaviour is documented on the use-case interfaces.
- **Fix:** pick one policy — freeze all slugs at creation (drop the re-derivation from `Tag.rename`, keep only the name change), or re-derive everywhere and treat slugs as display-only. Document the choice in `TagUseCase`/`CategoryUseCase` Javadoc so the frontend team knows whether slugs are stable keys.
- **Effort:** M

#### D2 [MED] A SELECT booking field with zero options is representable ✅ Fixed 2026-08-03

> **What landed:** `BookingField.optionsFor` now requires at least one non-blank option for option-carrying types at registration — the same rejection `configure()` already applied — so the empty-dropdown state can no longer be created. Test in `BookingFieldTest`.
- **Where:** `excursionref/internal/domain/bookingfield/BookingField.java:148-153` (used from `register`:87 and `configure`:114)
- **Problem:** `optionsFor(SELECT, null)` and `optionsFor(SELECT, [blank…])` both return `List.of()` — a SELECT field with no options persists happily. The definition flows to the checkout form via the cart gateway (`cart/internal/external/ExcursionRefGateway.java:36`), where a required empty dropdown can block a customer from completing a booking.
- **Fix:** in `register`/`configure`, when `type.hasOptions()` require at least one non-blank option (`IllegalArgumentException`, already mapped to 400 by the controllers).
- **Effort:** S

### Organization

#### D3 [MED] ContentChanged event variants have no distinguishing consumer but double the event rows
- **Where:** `excursionref/ExcursionRefEvent.java:14-16` (stated rationale), `excursionref/internal/domain/category/Category.java:110-114` (double registration; same pattern in all five aggregates), `excursionref/internal/queries/ExcursionRefCacheEvictionListener.java:39-50`
- **Problem:** every content edit registers both `XxxStateChanged` and `XxxContentChanged`. The Javadoc names the read-side cache as the `ContentChanged` consumer, but the cache must (and does) evict on `StateChanged` too — activation changes the cached `active` flag — so `ContentChanged` distinguishes nothing for it. The only other subscriber, catalog's `ExcursionRefDeactivationListener`, explicitly ignores `ContentChanged` (`default -> { }`), yet as an `@ApplicationModuleListener` on the sealed supertype it still gets an `event_publication` registry row and a no-op async invocation per `ContentChanged`. Net effect today: doubled registry rows and 10-variant exhaustive switches for zero behavioural value.
- **Fix:** drop the five `ContentChanged` records (or stop registering them) until a consumer actually needs content-only granularity; the eviction listener and its test shrink to five cases.
- **Effort:** L (public event API; touches the catalog listener switch and the eviction listener/test)

### Readability

#### D4 [LOW] BookingField Javadoc claims reads coalesce null prefill to NONE — the module's own projection doesn't ✅ Fixed 2026-08-04

> **What landed:** a compact constructor on `BookingFieldView.Detail` coalesces a null `prefillSource` to `NONE`, so every consumer of the module's own read side sees one shape (the gateways' coalescing became redundant but harmless).
- **Where:** `excursionref/internal/domain/bookingfield/BookingField.java:63` vs `excursionref/internal/queries/BookingFieldReadRepository.java:17-19`
- **Problem:** the field Javadoc says "reads coalesce null → NONE", but `BookingFieldReadRepository` projects `b.prefillSource` raw into `BookingFieldView.Detail`, so a legacy row with a NULL `prefill_source` surfaces as `null` through the module's own admin API. Only the catalog and cart gateways coalesce (`catalog/internal/external/ExcursionRefGateway.java:124`, `cart/internal/external/ExcursionRefGateway.java:58`).
- **Fix:** coalesce in the query handler / view mapping (or a compact constructor on `BookingFieldView.Detail`), or correct the Javadoc to say consumers must coalesce.
- **Effort:** S

#### D5 [LOW] Empty slug from non-Latin names fails with the misleading message "slug is required" ✅ Fixed 2026-08-04

> **What landed:** `RequiredEnglish.slugOf` (used by the category / review-point / booking-field handlers) and an equivalent check in `TagHandler.create` reject an empty derivation with "must contain Latin letters or digits — the slug is derived from it" (400). Integration-tested.
- **Where:** `excursionref/internal/domain/Slugs.java:19-22`; `excursionref/internal/domain/category/Category.java:116-121` (same guard in `Tag.java:94-99`, `ReviewPoint.java:109-114`, `BookingField.java:155-160`)
- **Problem:** an English name containing no ASCII letters/digits (non-Latin script, emoji, symbols) normalizes to `""`; the aggregate then rejects it with `"slug is required"` — confusing for an admin who submitted a name, not a slug (surfaced as 400 `INVALID_INPUT` via the controllers' `IllegalArgumentException` handler).
- **Fix:** detect the empty derivation in the handlers and throw with an actionable message ("name must contain Latin letters or digits to derive a slug").
- **Effort:** S

## Minor items (uncurated)
- `requireSlug`/`requireText`/`normalize` are re-implemented per aggregate (`Category.java:116`, `Tag.java:94`, `ReviewPoint.java:105`); a tiny shared guard next to `Slugs` would do.
- `SelectOptionsConverter` (`bookingfield/SelectOptionsConverter.java:16`) is `public` though only referenced from its own package, and builds a private `JsonMapper` instead of the app-configured one (the shared `TranslatedStringConverter` does the same, so at least it is consistent).
- `createdAt`/`updatedAt`/`createdBy` carry no `nullable = false`/`updatable = false` column constraints, and timestamps are direct `Instant.now()` calls (no `Clock`), which keeps time-sensitive behaviour untestable.
- No `@Version` optimistic locking on any aggregate — concurrent admin edits are silent last-write-wins (acceptable for reference data, but worth stating in the aggregate Javadoc).
