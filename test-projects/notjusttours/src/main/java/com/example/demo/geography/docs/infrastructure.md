# geography — Infrastructure Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 10 files reviewed (+ `db/create.sql` geography tables) · docs-only review, no code changed_
_Scope: `geography/internal/infrastructure/**` (5 × `XJpaRepository` + 5 × `XRepositoryAdapter`)_

## What's already good
- Textbook port/adapter layout: each package-private `XJpaRepository extends JpaRepository` is visible only to its `@Repository XRepositoryAdapter`, which implements the plain domain port one-to-one — no Spring Data type ever crosses into domain or application.
- The derived-query surface is exactly as small as the ports demand (`existsBySlug`, `existsByCityIdAndSlug`, `existsByAreaIdAndSlug`, `existsByIsoCode`) — no speculative finder methods.
- Uniqueness scopes in JPA metadata line up with the domain rules and are present in the jOOQ source schema: global slug uniques on `countries`/`cities`/`sites`, composite `(city_id, slug)` / `(area_id, slug)` on `areas`/`locations` (`db/create.sql:5,11,12,37,51`).

## Findings

### Logic & correctness

#### I1 [MED] No foreign keys anywhere in the geography hierarchy
- **Where:** `db/create.sql:5` (`areas.city_id`), `db/create.sql:11` (`cities.country_id`), `db/create.sql:37` (`locations.area_id`), `db/create.sql:51` (`sites.country_id`)
- **Problem:** Parent references are raw `uuid not null` columns with no `references` clause (the only FK in the module is `site_activities → sites`, `db/create.sql:102`). Integrity currently rests entirely on the application-side parent-exists checks at create time and on the fact that no delete path exists. Anything that deletes or edits rows outside the app (manual SQL cleanup, a future delete use case, a bad migration) can orphan children silently — and because every read-side projection inner-joins the ancestry (`geography/internal/queries/CityReadRepository.java:21-22`, `AreaReadRepository.java:22-24`, `LocationReadRepository.java:23-26`), orphaned rows would simply vanish from every list and detail view instead of failing loudly. Cross-module raw-UUID references (catalog/cart/transfers holding `areaId`/`locationId`) make silent disappearance extra costly to debug.
- **Fix:** Add `foreign key` constraints for the four intra-module parent columns to `db/create.sql` (hand-edit — it is the jOOQ codegen source) and to the dev `schema.sql`, with `on delete restrict`. Cross-module references stay FK-free by design; this is only the module-internal hierarchy.
- **Effort:** M

## Minor items (uncurated)
- `CountryRepository.existsByIsoCode` is case-sensitive at the DB level and relies on every caller normalizing to uppercase first (`CountryHandler.java:31` does); the port's Javadoc (`geography/internal/domain/country/CountryRepository.java:18`) doesn't state that contract.
- There are no caching decorators or module config classes in this layer — fine here (the read side owns caching), noted only because other modules keep such classes in `infrastructure` and a future maintainer may look for them here first.
