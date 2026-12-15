# support — Application Layer Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 13 files reviewed · docs-only review, no code changed_
_Scope: `support/internal/application` (PostSupportMessage, StartCustomerChat, ReplyToTicket, AddTicketNote, CloseTicket, 6 Set* metadata use cases, MetadataEdit, AttachmentIngest)_

## What's already good
- **`MetadataEdit`** collapses six admin edits into one load → `requireOpen` → change-detect → conditional save + audit template; the `null`-means-no-op contract keeps the audit log free of non-changes, and each `Set*UseCase` stays ~15 lines.
- **`AttachmentIngest`** is one shared, unit-tested component for all four message-writing paths (customer post, admin reply, note, start-chat); uploads go through the media module's public `UploadMediaUseCase` with `privateTo(customer)` so attachment bytes are owner/admin-gated at serve time — verified against `media/internal/web/MediaController` + `MediaContentResolver`.
- **Idempotent close**: `CloseTicketUseCase` writes nothing (no save, no audit row, no event) when the ticket is already closed — the aggregate's `close()` boolean drives it cleanly.
- Consistent `@UseCase` + package-private constructor injection + `@Transactional` public method across all 13 classes.

## Findings

### Logic & correctness

#### A1 [HIGH] The one-open-ticket race "recovery" can never execute — and in prod the invariant has no backstop at all
- **Where:** `support/internal/application/PostSupportMessageUseCase.java:55-64` and `StartCustomerChatUseCase.java:55-63`; index: `src/main/resources/schema.sql:16-17` (dev-only), absent from `src/main/resources/db/create.sql`
- **Problem:** Three stacked flaws. (1) `tickets.save()` does not flush — the insert of a freshly-opened ticket reaches PostgreSQL at a later auto-flush (inside `attachments.ingest`'s media writes or at commit), so a `uq_support_one_open_per_user` violation surfaces **outside** the `try`, making the `catch (DataIntegrityViolationException)` effectively dead code. (2) Even if it were caught, PostgreSQL aborts the transaction after a constraint error — the recovery `lockOpenForUser` re-query would itself fail ("current transaction is aborted"); recovery inside the same `@Transactional` cannot work. (3) The partial unique index exists **only** in the dev-profile `schema.sql` (`spring.sql.init.mode=always` is dev-only) and is missing from the jOOQ source schema — in production the create-create race succeeds twice, leaving one user with **two OPEN tickets**, after which every `findOpenForUser` (`findByUserIdAndStatus` returning `Optional`) throws `IncorrectResultSizeDataAccessException` and the customer's entire chat surface 500s permanently (cites CC-4).
- **Fix:** (a) Ship the partial index as a real, all-environments artifact (add to `db/create.sql` and whatever runs in prod — this is the invariant's only true guard, since `PESSIMISTIC_WRITE` on a zero-row result locks nothing). (b) Flush inside the guarded region (`saveAndFlush` via the port). (c) Move the retry outside the failed transaction: wrap `execute` in a `TransactionTemplate`-per-attempt or `@Retryable(DataIntegrityViolationException)` on a delegating bean so the second attempt runs in a fresh transaction and takes the append branch. (d) Defensively make `findOpenForUser` tolerate duplicates (`order by created_at limit 1`) so a historical violation degrades instead of bricking the chat.
- **Effort:** M

#### A2 [MED] `StartCustomerChatUseCase` trusts admin-typed target identity — orphan tickets and misdirected sticky emails
- **Where:** `support/internal/application/StartCustomerChatUseCase.java:39-53, 77-79` (fed raw from `AdminSupportController.java:102-113` request params)
- **Problem:** Nothing verifies `targetUserId` is a real customer, nor that `targetEmail`/`targetName` belong to that user. A mistyped/stale UUID opens a ticket **no customer can ever see** (customer reads key off the principal id) yet it sits in the inbox awaiting a reply forever; a wrong `targetEmail` is denormalized onto the ticket and becomes the permanent notification address — `ensureCustomerContact` only fills nulls, and no admin operation can correct the contact afterwards. Every subsequent `AdminReplied` event carries that wrong email (privacy leak once the mail stub is wired, CC-9).
- **Fix:** Resolve the target through a user-directory port (SPI interface on the support module root, implemented by an `internal/external` gateway over iam) — look up email/name by `targetUserId`, reject unknown ids with a 404-mapped failure; stop accepting email/name from the request.
- **Effort:** M (new SPI port + gateway; crosses a module boundary)

#### A3 [LOW] `originBookingId`/`bookingId` stored verbatim — blank vs null ambiguity and no shape check
- **Where:** `support/internal/application/PostSupportMessageUseCase.java:51-53, 73-75`; `SetTicketBookingLinkUseCase.java:21-31`
- **Problem:** The customer-supplied `originBookingId` is stored as-is: `category(...)` treats blank as "no booking" but `openByCustomer` still persists the blank string; any ≤255-char garbage (or another customer's booking id) becomes the admin console's booking link with no existence/format check. The admin edit path has the same blank/null ambiguity.
- **Fix:** Normalize (`strip`, blank → null) in both paths and validate the shape (booking ids are UUID strings elsewhere in this codebase); optionally verify existence via the audit-only admin UI instead of a cross-module call.
- **Effort:** S

#### A4 [LOW] `AttachmentIngest.validate`'s zero-size branch is unreachable and mislabeled
- **Where:** `support/internal/application/AttachmentIngest.java:44-47` with `present()` at `:70-73`
- **Problem:** `present()` already filters `file.isEmpty()` (size 0), so `file.getSize() <= 0` can never be true; if it ever fired it would report an *empty* file as `AttachmentTooLarge`, which is the wrong error.
- **Fix:** Drop the `<= 0` half of the condition (keep `> MAX_BYTES`).
- **Effort:** S

### Readability

#### A5 [LOW] Dummy `TicketAuditType.ASSIGNED` passed for the un-audited waiting-state edit
- **Where:** `support/internal/application/SetTicketWaitingStateUseCase.java:24`
- **Problem:** `edit.apply(..., TicketAuditType.ASSIGNED /* unused: not audited */, false, ...)` forces a misleading enum value plus an explanatory comment because `MetadataEdit.apply` couples the type parameter to the `audited` flag.
- **Fix:** Add an `apply(ticketId, adminId, Change)` overload (no type, never audited) in `MetadataEdit` and call that; or make the type parameter `@Nullable` when `audited` is false.
- **Effort:** S

### Security

#### A6 [LOW] Attachment allow-list trusts the client-declared Content-Type
- **Where:** `support/internal/application/AttachmentIngest.java:48-51, 75-78`
- **Problem:** The MIME check reads `MultipartFile.getContentType()` — entirely client-controlled. A file of any real content can be stored by labeling it `image/png`/`application/pdf`, and `/api/media/{id}` later serves the bytes with the spoofed type. Impact is bounded (no `image/svg+xml` or HTML in the allow-list, private media is owner/admin-gated and `no-store`), but admins will open these attachments, and a "PDF" that is actually something else is a phishing/AV vector aimed at staff.
- **Fix:** Verify magic bytes for the four allowed types (PNG/JPEG/GIF signatures, `%PDF-`) before upload; keep the declared type only as a hint.
- **Effort:** S

## Minor items (uncurated)
- `PostSupportMessageUseCase.Posted` carries `messageId` that no caller uses (`CustomerSupportController` discards the return and re-queries) — fine as an API, just unused today.
- The two null-actor guards (`PostSupportMessageUseCase.java:40-42`, `StartCustomerChatUseCase.java:40-42`) are dead in practice — argument resolvers never yield null ids (see domain D4).
- `AttachmentIngest` Javadoc (`:18`) relies on the media module's orphan sweep for rolled-back uploads — the sweepers are disabled by default (CC-9, see README cross-cutting).
