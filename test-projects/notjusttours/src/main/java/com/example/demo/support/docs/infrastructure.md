# support — Infrastructure Layer Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 6 files reviewed · docs-only review, no code changed_
_Scope: `support/internal/infrastructure` (3 package-private `JpaRepository` interfaces + 3 `@Repository` adapters)_

## What's already good
- Textbook port/adapter split: every Spring Data interface is package-private, every adapter implements a plain domain port, and `SupportTicketRepository.Page` keeps Spring's `Page`/`Pageable` types out of the domain — exactly the module convention.
- `TicketMessageJpaRepository.findLatestConversationMessages` batch-loads the inbox previews in one query (greatest-per-ticket with notes excluded), a deliberate N+1 avoidance that matches its port Javadoc.
- Index design on the entities matches the read paths: `(ticket_id, created_at)` for threads/audit, `(status, waiting_state, updated_at)` for the inbox filter+sort.

## Findings

### Logic & correctness

#### I1 [LOW] Inbox ordering has no tie-breaker — pagination can skip/duplicate rows
- **Where:** `support/internal/infrastructure/SupportTicketJpaRepository.java:40` (`order by t.updatedAt desc` only)
- **Problem:** `updatedAt` is not unique (bulk-created tickets, same-instant writes); Postgres gives no stable order among ties, so rows can appear on two pages or on none while an admin pages through the inbox.
- **Fix:** Append a deterministic tie-break: `order by t.updatedAt desc, t.id desc`.
- **Effort:** S

#### I2 [LOW] "Keep the last (stable)" tie-break comment is wrong — the query is unordered
- **Where:** `support/internal/infrastructure/TicketMessageRepositoryAdapter.java:44-46`; query `TicketMessageJpaRepository.java:20-28`
- **Problem:** On an exact `created_at` tie the query returns two rows for a ticket and the merge function `(a, b) -> b` keeps whichever the DB happened to return last — the comment claims stability the unordered query cannot provide. Harmless for a preview, but the comment misleads.
- **Fix:** Either add `order by m.createdAt, m.id` to the query and keep `(a, b) -> b`, or reword the comment to "arbitrary winner on a tie".
- **Effort:** S

### Performance

#### I3 [LOW] Null-OR filter pattern in the inbox query defeats index selection
- **Where:** `support/internal/infrastructure/SupportTicketJpaRepository.java:36-44`
- **Problem:** `(:status is null or t.status = :status) and (...)` forces one generic plan that cannot use `idx_support_tickets_inbox` leading columns when filters are set, and the paged `Page<SupportTicket>` also issues its count query with the same shape on every page. Fine at support-ticket volumes today; will degrade linearly with ticket history since CLOSED rows accumulate forever.
- **Fix:** Build the query dynamically (Specification, jOOQ — the codebase's read-side norm — or three derived finders) so each filter combination gets a plannable predicate; consider skipping the count on subsequent pages.
- **Effort:** M

## Minor items (uncurated)
- `findByUserIdAndStatusLocked` (`SupportTicketJpaRepository.java:22-26`) locks nothing when no open ticket exists — correct behaviour for a lock, but it means the pessimistic lock alone never guards the *create* race; the partial unique index is the only real guard, and it is dev-only (see application A1 / README CC-4).
- `SupportTicketRepositoryAdapter.inbox` (`:44`) forwards raw `page`/`size` into `PageRequest.of`, which throws `IllegalArgumentException` on negatives — surfaces as an unmapped 500 (see queries-web W1).
