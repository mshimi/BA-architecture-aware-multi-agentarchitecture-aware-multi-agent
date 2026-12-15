# support — Domain Layer Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 15 files reviewed · docs-only review, no code changed_
_Scope: `support/internal/domain` (SupportTicket aggregate, TicketMessage + MessageAttachment, TicketAuditEntry, Subjects, SupportException, 3 repository ports, 5 enums)_

## What's already good
- **Small-header aggregate design**: `SupportTicket` deliberately owns only conversation state; the high-volume thread (`TicketMessage`), attachments and audit log are independent entities with their own ports — no giant collection on the root, no accidental thread loads on every state change.
- **`Subjects` is a genuinely careful text utility**: code-point-aware truncation (emoji-safe), word-boundary preference at ≥40 cp, trailing-whitespace strip before the ellipsis — and it has a dedicated unit test (`SubjectsTest`), rare in this codebase (CC-7).
- **Lifecycle guards live in the aggregate**: every mutator calls `requireOpen()` (`SupportTicket.java:227`), `close()` is idempotent and terminal (`SupportTicket.java:171-181`), and events are registered inside the factories/mutators so no caller can forget them.
- **Sealed `SupportException`** with one obvious HTTP mapping per subtype, matching the sealed-hierarchy error convention.

## Findings

### Logic & correctness

#### D1 [HIGH] Chat message bodies are capped at varchar(255) — longer messages 500 ✅ Fixed 2026-07-26

> **What landed:** `body` is `columnDefinition = "text"` with migration `V9` retyping the existing column, and the application now enforces its own ceiling — `AttachmentIngest.MAX_BODY_LENGTH` (10 000 **code points**, so an emoji-heavy message is not rejected at half the advertised length) raising `SupportException.MessageTooLong`, which the existing `SupportErrors` advice already maps to 400. The database no longer needs an arbitrary bound and the client gets a limit it can act on instead of a 500 that also rolled back the ticket-header change.
- **Where:** `support/internal/domain/TicketMessage.java:46-47` (confirmed by `src/main/resources/db/create.sql:60`: `body varchar(255) not null`)
- **Problem:** `body` has no `length`/`columnDefinition`, so Hibernate (`ddl-auto=update`) creates `varchar(255)` in **every** environment — dev `schema.sql` does not widen it either. A support message longer than 255 characters (entirely normal in a chat describing a booking problem) fails the insert with `DataIntegrityViolationException` at flush → an unhandled 500, after the ticket header was already mutated in the same transaction (all rolled back, message lost). No layer validates body length, so the client has no way to know the limit.
- **Fix:** `@Column(name = "body", nullable = false, columnDefinition = "text")`; hand-edit `db/create.sql` (jOOQ source — per repo process, do not re-run SchemaExportTest) and add an idempotent `ALTER TABLE ... TYPE text` to dev `schema.sql` since `ddl-auto=update` will not retype an existing column. Additionally enforce an explicit max body length (e.g. 10 000 code points) in `AttachmentIngest.validate` so oversized input becomes a clean 400.
- **Effort:** M

#### D2 [MED] No optimistic locking — a racing admin reply can silently resurrect a closed ticket
- **Where:** `support/internal/domain/SupportTicket.java:38` (no `@Version` field); write path `support/internal/application/ReplyToTicketUseCase.java:37-40` (unlocked `findById`)
- **Problem:** Hibernate's default UPDATE writes **all** columns from the loaded snapshot. If admin A loads a ticket to reply while admin B closes it, A's `requireOpen()` passes (loaded before B's commit) and A's flush rewrites `status='OPEN'`, `closed_at=null`, `closed_by=null` — the close is silently undone with no `TicketClosed` event compensation and an audit log that now contradicts the row. The same mechanism makes any two concurrent metadata edits last-writer-wins across *all* fields, not just the edited one. Customer posts are serialized by `lockOpenForUser`, but every admin write path uses unlocked `findById`.
- **Fix:** Add a `@Version long version` field to `SupportTicket` (schema: new column, see CC-4 process) and map `ObjectOptimisticLockingFailureException` → 409 in `SupportErrors`. Alternatively lock `findById` for admin writes, but `@Version` also protects the metadata edits.
- **Effort:** M

#### D3 [LOW] The ≤3-attachments invariant is not enforced by the entity that states it
- **Where:** `support/internal/domain/TicketMessage.java:72-74` (`attach()` appends unbounded); Javadoc at `TicketMessage.java:25` promises "(≤3)"
- **Problem:** Only `AttachmentIngest.validate` (application layer) enforces the bound; any future caller of `attach()` can exceed it and the Javadoc becomes wrong. Domain invariants are supposed to live in the domain per this codebase's own style.
- **Fix:** In `attach()`, throw `SupportException.TooManyAttachments(3)` when `attachments.size() >= 3` (move/share the constant, e.g. `TicketMessage.MAX_ATTACHMENTS`, and let `AttachmentIngest` reference it).
- **Effort:** S

### Readability

#### D4 [LOW] `SupportException.NotOwner` neither means nor checks ownership
- **Where:** `support/internal/domain/SupportException.java:68-72`; thrown at `support/internal/application/PostSupportMessageUseCase.java:41` and `StartCustomerChatUseCase.java:41`
- **Problem:** The name suggests an ownership violation, but it is only thrown for a null actor id ("missing or invalid actor") — a state the `@CurrentCustomer`/`@CurrentAdmin` resolvers arguably never produce. A reader auditing ownership enforcement (CC-1) is misled into thinking a check exists that doesn't.
- **Fix:** Rename to `MissingActor` (message already matches), or delete the subtype and the two dead null-checks.
- **Effort:** S

### Organization

#### D5 [LOW] `MessageAttachment` uses a public constructor instead of a static factory
- **Where:** `support/internal/domain/MessageAttachment.java:43`
- **Problem:** Sibling entities (`TicketMessage.of`, `TicketAuditEntry.record`, `SupportTicket.openByCustomer/openByAdmin`) follow the codebase convention of static factories + no public constructors; this one deviates for no reason.
- **Fix:** Make the constructor private and add `MessageAttachment.of(...)`.
- **Effort:** S

## Minor items (uncurated)
- `SupportTicket.bookingId` is a free-form ≤255 string with no normalization — blank `""` and `null` are both storable and mean the same thing (see application A3).
- `ensureCustomerContact` (`SupportTicket.java:155-168`) only fills nulls — a wrong email captured once is sticky forever; there is no admin operation to correct the denormalized contact.
- `MessageKind.fromAdmin()` returns true for `ADMIN_NOTE` — correct for bubble alignment, but the name reads like "is a reply to the customer"; fine as long as `isNote()` is always checked alongside.
