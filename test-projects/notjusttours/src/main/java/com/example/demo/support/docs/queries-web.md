# support — Queries & Web Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 15 files reviewed · docs-only review, no code changed_
_Scope: `support/internal/queries` (SupportQueriesHandler + 11 view records) · `support/internal/web` (CustomerSupportController, AdminSupportController, SupportErrors)_

## Queries

### What's already good
- **Notes never leak to customers**: every customer-facing read funnels through `customerVisible` (`SupportQueriesHandler.java:94-99`), which filters `ADMIN_NOTE` before mapping — applied consistently in `myChat` *and* the `myNewMessages` poll, the two places a leak would happen.
- **Per-principal scoping on the read side**: `myChat` / `myNewMessages` / `myChatStatus` all key off the caller's `userId` via `findOpenForUser` — a customer structurally cannot address another customer's ticket (there is no customer-facing ticket-id parameter at all).
- Lean poll endpoints: `inboxStats` is two `count(*)`s, `myChatStatus` skips the thread entirely — the badges don't pay for the data they don't show.
- `latestConversationMessages` is batch-fetched for the whole inbox page — no per-row query for previews.

### Findings

#### Performance

##### Q1 [MED] EAGER attachments make every thread read N+1 and load attachments the inbox never shows
- **Where:** `support/internal/domain/TicketMessage.java:52` (`fetch = FetchType.EAGER`); paid at `SupportQueriesHandler.java:41` (`myChat`), `:89` (`ticketDetail`), and `:65-70` (inbox previews)
- **Problem:** The eager unidirectional `@OneToMany` is loaded with one follow-up SELECT per message when messages come from a query, so a 50-message thread costs 51 queries — on the customer's `GET /api/customer/support` (every page load) and the admin detail. Worse, the inbox calls `latestConversationMessages` and maps only `excerpt/fromAdmin/createdAt` (`LastMessageView.from`) — the up-to-`size` attachment SELECTs are pure waste.
- **Fix:** Make the collection LAZY with `@BatchSize(size = 30)` (or a `join fetch` variant of `findByTicketIdOrderByCreatedAtAsc` for thread reads), and have the inbox preview use a scalar projection (id, kind, body, createdAt) that never touches the entity collection.
- **Effort:** M

#### Organization

##### Q2 [LOW] Read side is built on domain ports/aggregates, not the codebase's projection style
- **Where:** `support/internal/queries/SupportQueriesHandler.java:25-33` (injects the three domain repositories); views live directly in `internal/queries` rather than `queries/views`
- **Problem:** The module convention is jOOQ repositories or JPQL scalar projections feeding flat row records (with a documented exception for single-row aggregates). Support's inbox is a *list* read served by loading full `SupportTicket` entities + full `TicketMessage` entities and folding in memory — it works, but it is the direct cause of Q1's waste and diverges from how sibling modules' query layers are found and maintained.
- **Fix:** If Q1 is addressed with projections, move the row-shaping queries into a small queries-owned repository (JPQL constructor projections are enough; jOOQ optional) and keep the domain ports for the write side. Low urgency at current volumes.
- **Effort:** M

#### Readability

##### Q3 [LOW] `ChatStatusView.status` can only ever be `OPEN` (or null)
- **Where:** `support/internal/queries/SupportQueriesHandler.java:54-59`; record `ChatStatusView.java`
- **Problem:** `myChatStatus` sources from `findOpenForUser`, so `status` is `OPEN` whenever `hasOpenTicket` is true and `null` otherwise — the field carries no information and invites clients to branch on a value that never varies.
- **Fix:** Drop `status` from the view (coordinate with the frontend contract), or document it as redundant.
- **Effort:** S

## Web

### What's already good
- **Ownership on the customer surface is airtight by construction**: every `CustomerSupportController` handler derives the subject from `@CurrentCustomer` (`:41,46,52,57`) — no ticket id is ever accepted from the client, so cross-customer reads/writes are impossible regardless of CC-1's missing permission checks.
- Principal access follows the convention exactly (`@CurrentCustomer`/`@CurrentAdmin` resolvers, never `Principal`); both controllers are package-private; the advice is module-scoped via `assignableTypes`.
- Compose-and-refresh responses (`post` returns the updated `ChatView`, every admin write returns the refreshed `TicketDetailView`) give the SPA a consistent single round-trip contract.
- Role gating verified end-to-end in tests (customer surface 403s admins and vice versa — `SupportCustomerChatIntegrationTest`, `SupportAdminIntegrationTest`).

### Findings

#### Logic & correctness

##### W1 [LOW] Negative paging params on the admin inbox produce an unmapped 500
- **Where:** `support/internal/web/AdminSupportController.java:83-84` → `SupportTicketRepositoryAdapter.java:44` (`PageRequest.of`)
- **Problem:** `GET /api/admin/support?page=-1` (or `size=0`/negative) throws `IllegalArgumentException` from `PageRequest.of`, which no advice handles → 500 with a default body instead of a 400. (The missing upper bound on `size` is the separate, globally-known CC-3 item — see README.)
- **Fix:** `@Min(0)` on `page`, `@Min(1) @Max(100)` on `size` (with `@Validated` on the controller and a `ConstraintViolationException` → 400 mapping in `SupportErrors`), or clamp in the adapter.
- **Effort:** S

#### Organization

##### W2 [LOW] No audience sub-packages; request records inline in the controller
- **Where:** `support/internal/web` (flat); `AdminSupportController.java:181-197` (six nested request records)
- **Problem:** The codebase convention is `web/{admin,storefront}` sub-packages mirroring the URL prefixes and request records in `web/inputs`. With only two controllers this flat layout is harmless, but it is the only module-shape inconsistency a navigator will hit, and the nested records can't be shared if a supplier/other surface is ever added.
- **Fix:** Optional: split into `web/admin` + `web/storefront` and hoist the request records to `web/inputs` next time the layer is touched. Not worth a dedicated change.
- **Effort:** S

## Minor items (uncurated)
- Every admin metadata PATCH re-reads the full detail (thread + audit) as its response (`AdminSupportController.java:137-179`) — compounds Q1 on long threads; a header-only response would do for the metadata edits.
- `myNewMessages` uses a strictly-after `since` comparison against `timestamp(6)` — clients must echo the server's `createdAt` verbatim (they do); same-microsecond messages are a theoretical miss, not worth engineering around.
- `startChat` multipart endpoint accepts `targetEmail`/`targetName` free-form — the substantive issue is filed as application A2; the web layer adds no validation of its own (no `@Email`).
