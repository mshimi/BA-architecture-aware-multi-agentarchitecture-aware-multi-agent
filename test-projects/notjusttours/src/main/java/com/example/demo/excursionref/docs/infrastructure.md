# excursionref — Infrastructure Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 10 files reviewed · docs-only review, no code changed_
_Scope: `excursionref/internal/infrastructure` — five `XJpaRepository` + `XRepositoryAdapter` pairs (Category, Tag, InfoItem, ReviewPoint, BookingField)_

This layer is deliberately thin and almost entirely convention-conformant; the findings below are correspondingly small. There are no caching decorators or module config classes here — the module's caching correctly lives on the read side (`internal/queries`), and the write path needs none.

## What's already good
- Textbook port/adapter conformance: every `XJpaRepository` is a package-private `JpaRepository` used only by its package-private `@Repository` adapter, which implements the plain domain port — no Spring Data type escapes the layer (e.g. `CategoryJpaRepository.java:8` + `CategoryRepositoryAdapter.java:11`).
- Uniqueness checks are derived `existsBySlug`/`existsByCode` queries (`TagJpaRepository.java:10`, `BookingFieldJpaRepository.java:10`) — index-friendly, no entity load.
- `InfoItemJpaRepository` correctly omits `existsBySlug` (info items have no slug) — the five copies are at least accurate copies.

## Findings

### Organization

#### I1 [LOW] Five identical adapter pairs — mechanical duplication
- **Where:** `excursionref/internal/infrastructure/CategoryRepositoryAdapter.java:11` … `BookingFieldRepositoryAdapter.java:11` (ten files, each ~10-34 lines, differing only in type names)
- **Problem:** every adapter is the same three-method delegation; each new reference type costs two more copies. On its own this is the accepted price of the ports convention — it only becomes worth touching as part of the module-wide consolidation (see `queries-web.md` Q1).
- **Fix:** none in isolation; if Q1's generic reference-type design lands, a parameterized adapter base (or direct generic port) folds these ten files into two.
- **Effort:** M (only as part of Q1)

#### I2 [LOW] Uniqueness ports lack a self-excluding variant
- **Where:** `excursionref/internal/domain/tag/TagRepository.java:13` + `excursionref/internal/application/TagHandler.java:38`
- **Problem:** because the port only offers `existsBySlug`, the rename path must express "slug used by *another* tag" as `slug-changed && existsBySlug` in the handler. That works, but the invariant lives in the wrong place and would silently break if two different names ever normalized to the tag's current slug.
- **Fix:** add `existsBySlugAndIdNot(String slug, UUID id)` (a derived query) to the port and use it in `updateName`.
- **Effort:** S

_Schema note (belongs to the README's cross-cutting section, recorded here for locality): the five tables' unique constraints and enum checks exist only via `ddl-auto` and the hand-maintained `db/create.sql:18-29` — no migrations (CC-4)._
