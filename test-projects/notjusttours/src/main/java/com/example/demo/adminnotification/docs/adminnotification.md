# notification/adminnotification — Sub-module Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 28 files reviewed · docs-only review, no code changed_
_Scope: `notification/adminnotification/{application,domain,infrastructure,listeners,web}`_

## Domain

### What's already good

- The broadcast/receipt split is the right model and is modeled cleanly: `AdminNotification` (created once, never mutated, no recipient) + `AdminNotificationRead` receipts with a unique `(admin_id, notification_id)` so "unread = followed notification with no receipt" needs no per-admin fan-out rows.
- Actor exclusion is designed in, not bolted on: `actorAdminId` lives on the aggregate, is excluded in the feed queries *and* in the push path, and the Javadoc explains the "don't tell me about my own reply" semantics precisely.
- `AdminPayload` mirrors the customer `Payload` pattern (sealed, `kind`-discriminated, cross-module refs as plain ids), and `AdminEventType` carries UI label/description so the frontend options come from one source of truth.

### Findings

#### Readability

#### D1 [LOW] `AdminSubscription` ctor's empty-set dance is convoluted
- **Where:** `notification/adminnotification/domain/AdminSubscription.java:37`
- **Problem:** `EnumSet.copyOf(followed.isEmpty() ? EnumSet.noneOf(AdminEventType.class) : followed)` copies an already-fresh empty `EnumSet` through `copyOf` — the ternary exists only to dodge `EnumSet.copyOf`'s empty-plain-`Collection` throw, and the double-wrap obscures that. `current()` (`:72-76`) repeats the same guard.
- **Fix:** `this.followed = followed.isEmpty() ? EnumSet.noneOf(AdminEventType.class) : EnumSet.copyOf(followed);` and a one-line comment on why empty needs the special case.
- **Effort:** S

## Application

### What's already good

- Every read is bounded (`LIMIT = 10`, `GetAdminNotificationsUseCase.java:23`) and "mark all read" is capped with a documented rationale (`MARK_ALL_CAP = 500`, `MarkAdminNotificationReadUseCase.java:22-23`) — no unbounded writes or fetches (CC-3 does not manifest).
- The followed-set resolution (`saved row → its set, no row → DEFAULTS`) is implemented identically in all three consumers, and the port contract "empty set → no results" is stated on `AdminNotificationRepository` and honored by the adapter's short-circuits.
- `RegisterAdminNotificationUseCase`'s typed methods pair each `AdminEventType` with its payload record so they cannot drift — same virtue as the customer factory.

### Findings

#### Performance

#### A2 [MED] Unread queries scan the entire notification history — no retention or cutoff, and the badge is polled
- **Where:** `notification/adminnotification/application/GetAdminNotificationsUseCase.java:49-51` (badge count); `notification/adminnotification/infrastructure/AdminNotificationJpaRepository.java:24-38` (`n.id not in (select r.notificationId … )` anti-join in `findUnread` and `countUnread`)
- **Problem:** `admin_notifications` is broadcast and append-only with no purge, so `countUnread` — the badge, i.e. the most frequently polled query — anti-joins every notification ever created against the admin's receipts, forever growing. It is also semantically off: a newly-created admin "has not read" the entire history, so their badge starts at the all-time event count, and with `MARK_ALL_CAP = 500` clearing a 5k backlog takes 10 calls.
- **Fix:** Add a `created_at >= :cutoff` (e.g. 30 days) to `findUnread`/`countUnread`, and/or a scheduled purge of old broadcast rows + their receipts. Both keep the anti-join bounded and fix the new-admin badge.
- **Effort:** M

## Listeners

### What's already good

- `SupportAdminListener` and `AdminNotificationPushListener` split responsibilities properly: the module listener persists (surviving redelivery semantics aside — A4), the `AFTER_COMMIT` push listener fans out without persisting, with the varchar(255) rationale documented on the class.
- The `openedByAdmin` skip (`SupportAdminListener.java:27-29`) and replier exclusion via `actorAdminId` (`:39-42`) encode the notify policy exactly where the Javadoc says it lives.

### Findings

#### Logic & correctness

#### A3 [MED] A customer opening a ticket produces two admin notifications for one action
- **Where:** `notification/adminnotification/listeners/SupportAdminListener.java:26-31` (`TicketOpened`) and `:34-36` (`CustomerMessagePosted`)
- **Problem:** `SupportTicket.openByCustomer` registers **both** `TicketOpened` and `CustomerMessagePosted` for the opening message (`support/internal/domain/SupportTicket.java:118-119`), and this listener converts each into its own broadcast — so every following admin gets "New support ticket" *and* "New support message" (same excerpt-worthy content), and the badge jumps by 2 for one customer action.
- **Fix:** In this module: drop the `CustomerMessagePosted` handler's registration when a `SUPPORT_NEW_TICKET` for the same `ticketId` was just created — awkward with async, unordered events. The clean fix is in `support` (don't raise `CustomerMessagePosted` for the opening message); flagged for the root summary. Until then, prefer suppressing the `TicketOpened` conversion here and keeping only per-message notifications (single code path, no ordering dependency).
- **Effort:** M

#### A4 [MED] `SupportAdminListener` is not idempotent under event redelivery
- **Where:** `notification/adminnotification/listeners/SupportAdminListener.java:25-42`
- **Problem:** Same defect as the customer side (`pushnotification.md` A5): each `@ApplicationModuleListener` redelivery (incomplete-publication resubmission) calls `RegisterAdminNotificationUseCase`, which unconditionally creates a new broadcast row with a random UUID — duplicate feed entries for every admin. The convention requires idempotent module listeners.
- **Fix:** Derive a dedup key from the event (e.g. unique `(type, ticket_id, occurred_at)`) and make the register an insert-on-conflict-do-nothing, or accept and document at-least-once.
- **Effort:** M

#### Performance

#### A5 [LOW] Push fan-out runs one subscription query per connected admin per event
- **Where:** `notification/adminnotification/listeners/AdminNotificationPushListener.java:34-41` (loop) and `:44-48` (`follows` → `subscriptions.findByAdmin` per admin)
- **Problem:** For every created notification, each connected admin costs a DB round-trip to load their follow set — N+1 against the SSE-connected population, amplified by the stale ids the registry never evicts (`pushnotification.md` W7). Admin counts are small today, so LOW.
- **Fix:** Add `findByAdminIn(Collection<UUID>)` to the port and resolve all connected admins' subscriptions in one query (or cache follow sets with eviction on save).
- **Effort:** S

## Infrastructure

### What's already good

- `AdminNotificationReadRepositoryAdapter.markRead` is genuinely race-tolerant: exists-check fast path plus `DataIntegrityViolationException` catch on the unique receipt constraint, with the race documented inline — idempotency done at the right layer.
- `AdminNotificationRepositoryAdapter` short-circuits empty follow sets and empty id collections (`:33, :41, :49, :54`), which both honors the port contract and avoids the classic `IN ()` JPQL failure.

### Findings

#### Performance

#### I6 [MED] Batch mark-read issues up to 1,000 statements per "mark all read"
- **Where:** `notification/adminnotification/infrastructure/AdminNotificationReadRepositoryAdapter.java:33-37` (per-id loop over `markRead`), each doing `existsBy…` (`:22`) + `save` (`:26`)
- **Problem:** `markAllRead` can hand this 500 ids (`MarkAdminNotificationReadUseCase.MARK_ALL_CAP`); the loop then runs an exists-query and an insert per id — up to ~1,000 round-trips in one transaction for a single button click.
- **Fix:** One set-based statement: native/jOOQ `INSERT INTO admin_notification_reads (…) SELECT … ON CONFLICT (admin_id, notification_id) DO NOTHING` for the batch (the unique constraint already makes it idempotent); keep the single-id path as is.
- **Effort:** S

## Web

### What's already good

- Gating and scoping are correct end-to-end: everything sits under `/api/admin/notifications/**`, covered by `AdminApiRules` (`/api/admin/**` → `hasRole("ADMIN")`, `security/internal/authorization/api/AdminApiRules.java:16`) — deliberately *not* under the CUSTOMER-only `/api/notifications/**` rule — and every endpoint keys reads/receipts by `@CurrentAdmin admin.id()`, so an admin can only touch their own read state. `AdminNotificationIntegrationTest.theSurfaceIsAdminOnly` proves the 403.
- `AdminSubscriptionsView.of` renders every enum value with label/description + current follow state — the frontend never hardcodes the kinds.

### Findings

#### Logic & correctness

#### W7 [MED] `pushTo()` lets `IllegalStateException` abort delivery to all remaining admins
- **Where:** `notification/adminnotification/web/AdminPushRegistry.java:63-70` (catches only `IOException`); contrast `:84` (`heartbeat` also catches `IllegalStateException`)
- **Problem:** `SseEmitter.send` throws `IllegalStateException` on a completed emitter (timeout race the heartbeat already anticipates). Uncaught in `pushTo`, it propagates into `AdminNotificationPushListener.on`'s loop over connected admins — one stale emitter stops **every remaining admin** from receiving that event's push. The customer twin has the same bug with a smaller blast radius (`pushnotification.md` W6).
- **Fix:** Catch `IllegalStateException` alongside `IOException` in `pushTo` and evict, as `heartbeat` does.
- **Effort:** S

#### Organization

#### W8 [MED] `AdminPushRegistry` is a ~95-line near-duplicate of `PushNotificationRegistry`, in the wrong layer
- **Where:** `notification/adminnotification/web/AdminPushRegistry.java:24-97` vs `notification/pushnotification/web/PushNotificationRegistry.java:27-101`
- **Problem:** Same map-of-emitters, same `open` (timeout/eviction/`connected` event), same `push`/`pushTo`, same `@Scheduled` heartbeat, same `remove` — differing only in the event-name enum and log wording. Two copies means bugs get fixed once (the heartbeat's `IllegalStateException` handling exists in both, the push-path gap too — W7), and both live in `web` although they are connection infrastructure used by listeners (layer inversion; see `pushnotification.md` W8). Both also share the empty-entry map leak (`pushnotification.md` W7).
- **Fix:** Extract one generic `SseStreamRegistry` (event name as `String`, or keyed by a small interface) into the module's shared infrastructure during the layout normalization (README priority 3); keep two thin, typed facades only if the distinct SSE event-name enums must stay.
- **Effort:** M

#### W9 [LOW] Receipts can be written for arbitrary, non-existent notification ids
- **Where:** `notification/adminnotification/web/AdminNotificationController.java:54-58` (`POST /{id}/read`) → `MarkAdminNotificationReadUseCase.markRead` → adapter insert; `db/create.sql:1` (`admin_notification_reads` has no FK to `admin_notifications`)
- **Problem:** `markRead` never checks the notification exists (nor that its type is followed); any authenticated admin can insert unbounded garbage receipt rows for random UUIDs. Harmless to other users (receipts are per-admin) but it is uncontrolled table growth and orphan data by construction.
- **Fix:** Cheapest: `existsById` before writing the receipt (404 otherwise); alternatively add the FK in the schema so the DB rejects orphans.
- **Effort:** S

## Minor items (uncurated)

- `AdminNotificationView` serializes the domain `AdminPayload` directly — same API/persistence coupling noted for the customer side (`pushnotification.md` minor items).
- `ManageAdminSubscriptionsUseCase.follow`/`unfollow` have a first-customization race (two concurrent calls both materialize the default row; last write wins, one toggle lost) — real but tiny stakes, self-healing on retry.
- `AdminNotificationCreated`'s five-arg canonical constructor (with `occurredAt`) is never used outside the convenience constructor — fine, but worth knowing it exists only for symmetry.
- `AdminFeedItem` (application) is a nice seam, but `unread()` wraps every item with a hardcoded `read=false` — correct today, silently wrong if `unreadForAdmin` ever changes semantics; a comment ties them together.

## Cross-cutting items affecting this sub-module

- **CC-2** — no `@RestControllerAdvice` anywhere under `notification/**`: errors from `AdminNotificationController`/`AdminSubscriptionController` (e.g. malformed UUID path variable, unknown `AdminEventType` in `AdminSubscriptionController.java:40`) fall through to Boot defaults, unlike the 7 module-scoped advices elsewhere.
- **CC-4** — `admin_subscriptions.followed_types` and `admin_notifications.payload` are `jsonb` via the app-wide format mapper (`db/create.sql:2-3`); `admin_notification_reads` has no FK (W9); all constraints exist only in the hand-maintained `create.sql`.
- **CC-7** — `AdminNotificationIntegrationTest` is a genuinely good `@SpringBootTest` (per-admin read state, actor exclusion, follow/unfollow, role gating) but is the only test; registries, push listener, and the mark-read race path are untested.
