# AuditLog — design note (2026-07 origin; BUILT 2026-09-06)

> **Built** — see `docs/features/audit-log.md` (repository root) for the design as shipped: the
> `AuditEntry` aggregate under `internal/domain/auditlog`, listeners per source module, V18, the
> `GET /api/admin/audit` ledger behind `VIEW_AUDIT_LOG`, and what was deliberately deferred (ip,
> before/after diffs, hash chain, iam sources). This note stays as the original reasoning.

Design captured 2026-07 for a future `AuditLog` aggregate in the `admin` module. It was carried as an empty
`internal/domain/auditlog/package-info.java` until 2026-08-17, when the module gained its first real code (the
`Admin` aggregate and its permissions) and the stub was moved here so the package tree only shows what exists.
Nothing below is built: no aggregate, no listener, no endpoint. Natural first sources when it is: the admin
module's own `AdminEvent`s (who provisioned / re-permissioned / revoked whom), the finance payout endpoints and
the credit cash-outs — the money moves an operator authorises.

The `AuditLog` aggregate — an immutable, append-only record of a privileged (admin-initiated)
action: the tamper-evident "who did what to whom, when, and from where" trail used for security
forensics, compliance, and accountability/support.

## Why it lives in `admin`, not `iam`
Auditing is an administrative, cross-cutting concern that spans many modules — a suspended user, a
deactivated currency, a changed role. `iam` owns identity and authentication; the audit trail
merely *observes* privileged actions, so coupling it to iam would be wrong. It references the
acting admin `User` by id through iam's public API, nothing more.

## Why its own aggregate

  - **Immutable &amp; append-only** — an entry is never updated or deleted; that is the
      integrity guarantee that makes the trail trustworthy.
  - **High volume** — every action adds a row, which must not bloat the aggregates it
      describes (e.g. `User`).
  - **Independent lifecycle** — archived / partitioned / retention-purged on its own
      schedule.

Each entry is its own aggregate root ("one row per action") and refers to other aggregates by id, never
by object reference.

## What an entry records
The action performed, the target entity (type + id), before/after snapshots of the change, the origin
ip address, the acting admin `User` id, and the timestamp. Behaviour is deliberately minimal: a
factory that builds a fully-populated entry plus read accessors — no mutators.

## How it is populated
Event-driven and decoupled from the use cases: an `@ApplicationModuleListener` reacts to the
relevant domain events other modules publish (e.g. iam's `UserSuspended` / `UserDeactivated`
/ `UserRoleChanged`, several of which already carry a `reason`) and appends an entry. The
acting admin id and ip address are request-scoped context, so they must be threaded through the
originating command/event rather than read from a (possibly gone) request context in the async listener.

## What it is not
Not Spring Modulith's `event_publication` table (infrastructure for reliable event delivery) and
not the `notification` module's user-facing event log — this is the security/compliance record of
administrative actions.
