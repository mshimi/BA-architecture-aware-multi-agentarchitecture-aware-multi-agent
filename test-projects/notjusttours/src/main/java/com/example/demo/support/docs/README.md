# support — Module Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 51 source files + 6 test files reviewed · docs-only review, no code changed_

## Purpose

The support module is a customer↔admin support chat over an internal ticket model. Customers see a single chat surface (`/api/customer/support` — they never see the word "ticket"); staff get a full inbox with filters, a per-ticket detail (thread incl. private notes + audit log), and metadata edits (`/api/admin/support`). Its **only public API** is the sealed `SupportEvent` (TicketOpened / CustomerMessagePosted / AdminReplied / TicketClosed), consumed by the `notification` module's listeners; it consumes `media` (attachment storage, `UploadMediaUseCase`), `security` (`@CurrentCustomer`/`@CurrentAdmin`) and `shared`. Core invariants: at most one OPEN ticket per user, and closure is terminal (a post after close opens a fresh ticket). Guests cannot reach it — `/api/customer/**` requires `ROLE_CUSTOMER`, and `GuestRole` is a separate principal type, so guest-checkout users have no support channel (see notes).

## Current-state map

```
support/
├── SupportEvent.java            sealed events — the sole public API (package-info is accurate & current)
├── package-info.java
└── internal/
    ├── application/  (13)       concrete public @UseCase classes (no root interfaces) + 2 helpers:
    │                            MetadataEdit (shared edit/audit template), AttachmentIngest (validate+upload)
    ├── domain/       (15)       SupportTicket aggregate (small header, AbstractAggregateRoot, registerEvent)
    │                            TicketMessage + MessageAttachment (EAGER ≤3), TicketAuditEntry, Subjects,
    │                            sealed SupportException, 3 plain repository ports, 5 enums
    ├── infrastructure/ (6)      package-private JpaRepository ×3 + @Repository adapters ×3 (Spring-free Page)
    ├── queries/      (12)       SupportQueriesHandler (@Queries) folding domain ports into 11 view records —
    │                            no jOOQ, no JPQL projections; views live flat (no queries/views subpackage)
    └── web/          (3)        CustomerSupportController, AdminSupportController (flat — no audience
                                 subpackages), SupportErrors advice (module-scoped, own ErrorResponse record)
```

Write model: JPA aggregate + independently persisted child rows. Read model: entity-folding (no CQRS projections). Tests: 3 `@SpringBootTest` integration + 3 real unit tests. Notifications: events published, but all sends are stubs (CC-9).

## Top 5 priorities

| # | Sev | Finding | Where |
|---|-----|---------|-------|
| 1 | HIGH | Chat message bodies capped at `varchar(255)` — longer messages 500 in every environment ([D1](domain.md#d1-high-chat-message-bodies-are-capped-at-varchar255--longer-messages-500)) | `internal/domain/TicketMessage.java:46` |
| 2 | HIGH | One-open-ticket race recovery is dead code, and prod has no unique index at all — a race leaves two OPEN tickets and permanently bricks that customer's chat ([A1](application.md#a1-high-the-one-open-ticket-race-recovery-can-never-execute--and-in-prod-the-invariant-has-no-backstop-at-all)) | `internal/application/PostSupportMessageUseCase.java:55-64` |
| 3 | MED | No `@Version` — a racing admin reply silently resurrects a just-closed ticket via full-column UPDATE ([D2](domain.md#d2-med-no-optimistic-locking--a-racing-admin-reply-can-silently-resurrect-a-closed-ticket)) | `internal/domain/SupportTicket.java:38` |
| 4 | MED | `start-chat` trusts admin-typed target id/email — orphan tickets, wrong sticky notification address ([A2](application.md#a2-med-startcustomerchatusecase-trusts-admin-typed-target-identity--orphan-tickets-and-misdirected-sticky-emails)) | `internal/application/StartCustomerChatUseCase.java:39-53` |
| 5 | MED | EAGER attachments: N+1 on every thread read, wasted loads on every inbox page ([Q1](queries-web.md#q1-med-eager-attachments-make-every-thread-read-n1-and-load-attachments-the-inbox-never-shows)) | `internal/domain/TicketMessage.java:52` |

Layer files: [domain.md](domain.md) · [application.md](application.md) · [infrastructure.md](infrastructure.md) · [queries-web.md](queries-web.md)

## Cross-cutting items affecting this module

- **CC-1 (authorization):** Support relies solely on path-rule role gating (`AdminApiRules`/`CustomerApiRules`), but its customer surface adds real ownership scoping by construction — every customer read/write keys off `@CurrentCustomer` and no ticket id is client-supplied (`internal/web/CustomerSupportController.java:41-63`), so no ownership check is missing. The admin surface is intentionally tenant-wide; no `PERM_*` granularity exists (any ADMIN can close/assign/edit any ticket, `internal/web/AdminSupportController.java:46`).
- **CC-2 (error contract):** `SupportErrors` (`internal/web/SupportErrors.java:23`) declares yet another module-local `ErrorResponse{error}` record and handles only `SupportException` — `@Valid` PATCH failures, bad enum values in bodies (`HttpMessageNotReadableException`), missing `since` param, and multipart-limit errors all bypass it and return Spring-default bodies in a different shape. No `Result` failures are discarded (the module throws, not returns, failures).
- **CC-3 (unbounded pagination):** `GET /api/admin/support` takes `size` with `defaultValue="20"` and no `@Max` (`internal/web/AdminSupportController.java:84`); a huge `size` loads the whole ticket table plus an equally huge `IN (...)` preview query (`internal/queries/SupportQueriesHandler.java:65`). Related negative-param 500 filed as [W1](queries-web.md).
- **CC-4 (schema management):** Three local manifestations. (a) The `uq_support_one_open_per_user` partial unique index lives only in dev-only `src/main/resources/schema.sql:16-17` (with a stub-table hack, `:13-16`) and is absent from `db/create.sql` — production has **no** singleton guard (drives finding A1). (b) `event_publication.serialized_event` is widened to TEXT only in dev (`schema.sql:7`, `create.sql:17` shows `varchar(255)`), while `SupportEvent` payloads embed a 120-code-point excerpt plus ids/email (`SupportEvent.java:29-47`, `Subjects.java:14`) — in prod, a customer message of roughly ≥95 chars serializes past 255 and aborts the posting transaction. (c) `support_ticket_messages.body varchar(255)` (`create.sql:60`) — finding D1.
- **CC-7 (test shape):** 6 test files — 3 broad `@SpringBootTest` (customer chat, admin surface, events/start-chat) plus, unusually for this codebase, 3 genuine unit tests (`SupportTicketTest`, `SubjectsTest`, `AttachmentIngestTest`). Uncovered: the `GET /messages?since=` poll endpoint, attachment upload over HTTP, five of the six metadata edits (only priority is exercised), start-chat's append-to-existing branch, and the create-race path.
- **CC-9 (dead/unwired):** Both email sends in `notification`'s `SupportListener` are TODO stubs (`notification/email/listeners/SupportListener.java:26,35`) — customers are never emailed about admin replies and staff never alerted about new tickets, so the whole turn-based flow currently depends on both sides polling. Also, `AttachmentIngest`'s rollback story (`internal/application/AttachmentIngest.java:18`) presumes the media orphan sweep, which is disabled by default — rolled-back posts leak private blobs.

## Notes for the root summary

- Verified outside this module: private support attachments ARE owner/admin-gated at serve time (`media/internal/web/MediaController` + `MediaContentResolver`) — the media access model holds up for support's use.
- Product/API gap to confirm with the owner: guests (`GuestRole`, guest checkout) have no support channel at all — `/api/customer/**` requires `ROLE_CUSTOMER`; if guest bookings need support contact, that is a new surface, not a support-module bug.
- The dev-only `ALTER ... serialized_event TYPE text` (schema.sql:7) papers over a platform-wide Modulith constraint; a real migration story (Flyway) would fix this for every module at once.
