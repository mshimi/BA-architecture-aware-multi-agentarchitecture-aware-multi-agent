# GetYourGuide aggregate persistence

Four DDD ports in the domain are implemented by four RepositoryAdapter classes here.
Spring JDBC uses the application's existing DataSource and transaction-bound connections.
The domain does not implement a framework repository and has no persistence annotations.

## Storage and mapping

Flyway V26 creates five gyg_domain_* tables: four aggregate stores and an option identity index.
Complete State documents use PostgreSQL JSONB. Indexed relational fields support command lookups,
environment-scoped unique identities, remote option mapping, expiry scanning and optimistic versions.
Owned options/claims are saved with their parent; option index replacement and owner writes are atomic.

The private Jackson 3 mapper uses explicit named subtype mixins for all six sealed value-object
families, including both pricing modes and multi-start schedules. It does not change the application's
global mapper. schema_version = 1 identifies the stored format; changing record shape or discriminator
names requires an explicit migration/compatibility plan.

## Save and transaction contract

- Version -1 means insert-only; successful insertion returns version 0.
- Updates compare the supplied version in SQL and return the next version. A missing/stale row fails.
- Save returns a detached reconstructed aggregate and does not mutate the supplied instance.
- Saves and findByIdForUpdate require a caller-owned read-write transaction (MANDATORY).
- Use one transaction across reservation, inventory and booking repositories. Use a deterministic
  lock order, for example product, inventory days ordered by identity, reservation, booking.
- Finding a missing row cannot lock it. Competing creates use database uniqueness; retry the whole
  transaction after a conflict, never continue a failed PostgreSQL transaction.
- Domain GygRepositoryConflictException reports stale versions and duplicate identities.
- No delete API is exposed. Lifecycle and capacity invariants belong to the future domain/use cases.

The option supplier ID, option UUID and remote option ID are unique within an environment.
A remote activity ID is likewise unique within an environment. One reservation can produce one
booking, enforced by a database constraint. Multiple bookings may share a GYG booking reference,
as required by amendment flows. Reservation-to-booking ownership is enforced within the environment.

## Scope and validation

The existing certification controllers/store remain separate. This adds persistence only: it does
not implement use cases, claim storefront capacity, issue payments/refunds or deliver notifications.
Read-model filtering/pagination, pool definitions and command idempotency storage remain separate work.

GygRepositoriesIntegrationTest uses an isolated PostgreSQL 17 Testcontainer and applies V26 there.
It checks aggregate round trips, sealed alternatives, owned children, environment isolation,
uniqueness, optimistic conflicts, rollback and row locks. It never connects to the application's
configured development/production database.

