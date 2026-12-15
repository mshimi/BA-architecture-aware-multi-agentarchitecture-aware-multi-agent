# geography — Domain Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 12 files reviewed · docs-only review, no code changed_
_Scope: `geography/internal/domain/**` (Country, City, Area, Location, Site aggregates + repository ports, `Coordinates`, `Slugs`)_

## What's already good
- All five aggregates share one disciplined shape: static factory (`Country.register`, `City.add`, …), private fields with record-style accessors, `@NoArgsConstructor(access = PROTECTED)` as the only Lombok, and a private `touch()` that bumps `updatedAt` and registers exactly one coarse `GeographyEvent.*StateChanged` per mutation — including no-op guards in `activate()`/`deactivate()` so idle toggles don't spam events.
- Repository ports are plain interfaces in the domain package (`country/CountryRepository`, `area/AreaRepository`, …) with only the methods handlers need — no Spring Data types leak into domain, exactly per convention.
- Invariants live in the aggregate, not the handler: `Country.normalizeIso` (`country/Country.java:109-116`) trims/uppercases and pattern-checks the ISO code; `requireSlug`/`requireText` guard empty identity fields; `Site` defensively copies its activity set on the way in (`site/Site.java:164-166`) and out (`Set.copyOf`, `site/Site.java:155-157`).
- Slug uniqueness is backed by real DB constraints matching the stated scopes: global `unique` on countries/cities/sites slugs, composite `@UniqueConstraint(city_id, slug)` on areas and `(area_id, slug)` on locations (`area/Area.java:22`, `location/Location.java:28`).

## Findings

### Logic & correctness

#### D1 [MED] Coordinate validation accepts NaN ✅ Fixed 2026-08-04

> **What landed:** `Double.isFinite` guards ahead of the range comparison in `Location.validateCoordinates`, the `Coordinates` constructor, and the xlsx parser's own range check (so a literal `NaN` cell is a clean per-row skip, not a persisted value).
- **Where:** `geography/internal/domain/location/Location.java:152-161`, `geography/internal/domain/site/Coordinates.java:21-27`
- **Problem:** Both range checks are written as `lat < -90 || lat > 90 || …`. Every comparison with `Double.NaN` is false, so `NaN` passes validation and is persisted (`latitude float(53)` accepts it in Postgres). The JSON admin path is shielded by `@DecimalMax` (rejects NaN) and Jackson's refusal of NaN literals, but the xlsx import path is not: a text cell containing `NaN` reaches `Double.parseDouble` in `LocationExcelParser.number()` and then sails through the identical range check at `geography/internal/web/LocationExcelParser.java:144`.
- **Fix:** In both validators, require `Double.isFinite(lat) && Double.isFinite(lng)` before the range comparison (this also rejects ±Infinity explicitly instead of relying on the range check).
- **Effort:** S

#### D2 [LOW] No optimistic locking on any geography aggregate
- **Where:** `geography/internal/domain/country/Country.java:27-49` (same for City, Area, Location, Site)
- **Problem:** None of the aggregates carries `@Version`. Every use case is load-modify-save of the whole row, and Hibernate updates all columns by default, so two concurrent admin edits (e.g. one renames while another sets a cover image) silently last-write-wins on the losing field. Booking aggregates in this codebase do use `version` — geography doesn't.
- **Fix:** Add `@Version private Long version;` to the five aggregates. Use the boxed `Long` (not `long`): under `ddl-auto=update` existing rows get a NULL version column and a primitive would break loading (same trap as the known primitive-boolean issue). Also add the column to `db/create.sql`.
- **Effort:** M

### Organization

#### D3 [LOW] Location re-implements the coordinate pair instead of reusing `Coordinates`
- **Where:** `geography/internal/domain/location/Location.java:50-54, 152-161` vs `geography/internal/domain/site/Coordinates.java`
- **Problem:** `Site` models its point as the validated `Coordinates` embeddable; `Location` carries raw `Double latitude/longitude` plus a private static duplicate of the same validation. Two representations (and two column-naming schemes: `lat`/`lng` vs `latitude`/`longitude`) for the same concept in one module.
- **Fix:** Either move `Coordinates` up to `internal/domain` and embed it in `Location` with `@AttributeOverride`s preserving the existing `latitude`/`longitude` column names (needs a nullable embeddable since location coordinates are optional), or at minimum extract the shared range validation into one static helper next to `Slugs`.
- **Effort:** M

### Readability

#### D4 [LOW] Slug immutability on rename is undocumented ✅ Fixed 2026-08-04

> **What landed:** the one-sentence Javadoc on all five `rename` methods ("The slug is fixed at creation — a stable external identifier").
- **Where:** `geography/internal/domain/country/Country.java:67-70` (same pattern: `city/City.java:71-74`, `area/Area.java:64-67`, `location/Location.java:91-94`, `site/Site.java:93-96`)
- **Problem:** The slug is derived from the English name once, at creation (in the handlers), and `rename(...)` deliberately never touches it — a renamed country keeps its old URL slug forever. That is a sound stable-identifier choice, but no Javadoc on `rename` or the aggregates says so; a future maintainer could "fix" it and break stored cross-module slug references (`excursion_slug` in bookings, storefront URLs).
- **Fix:** One sentence on each `rename` (or on the class Javadoc): "The slug is fixed at creation and never changes on rename — it is a stable external identifier."
- **Effort:** S

## Minor items (uncurated)
- `Sea.java:3` and `Activity.java:3` (public API files) Javadoc-link into the internal class `geography.internal.domain.site.Site` — public docs pointing at types API consumers can't see.
- `Slugs.from` returns `""` for null/blank input instead of failing fast (`internal/domain/Slugs.java:16-18`); every caller then relies on a downstream `requireSlug` throwing a less specific `IllegalArgumentException("slug is required")`.
- `GeographyException`'s Javadoc promises handlers "can exhaustively switch" over the sealed interface, but all six web controllers map variants with per-class `@ExceptionHandler`s instead — the sealed design's payoff is currently unused (see queries-web.md W6).
