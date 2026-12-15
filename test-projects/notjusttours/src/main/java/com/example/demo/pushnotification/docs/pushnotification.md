# notification/pushnotification — Sub-module Review

> **State has moved since this review (2026-08-03).** The `booking` module was deleted; its events are
> now `fulfilment.FulfilmentEvent` (per-service variants, which DO carry `ownerId`), and the email
> listeners are no longer stubs — `EmailVerificationListener`, `PasswordListener`, `SupportListener` and
> `FulfilmentListener` send through `SmtpEmailSender`/`LoggingEmailSender`. `BookingListener` no longer
> exists. Findings below that hinge on "TODO stub" or "`BookingEvent` carries no owner" are historical.

_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 22 files reviewed · docs-only review, no code changed_
_Scope: `notification/pushnotification/{application,domain,infrastructure,listeners,web}`_

## Domain

### What's already good

- `CustomerNotification` is a textbook small aggregate: private ctor + static factory registering `CustomerNotificationCreated`, record-style accessors, `@NoArgsConstructor(access = PROTECTED)`, idempotent `markRead()` that keeps the first read time, and two well-chosen indexes (`recipient_id, created_at` and `recipient_id, read_at`) matching exactly the three queries run against it.
- The sealed, `@JsonTypeInfo`-discriminated `Payload` hierarchy (one record per `NotificationType`, cross-module references as plain strings/ids) is clean, decoupled, and proven by `PayloadJsonTest` to round-trip through the shared Jackson mapper.
- `CustomerNotificationFactory` pairing each `NotificationType` with its payload record makes a type/payload mismatch unrepresentable.
- `CustomerNotificationRepository` is a plain domain port; the Spring Data types stay behind the package-private adapter.

### Findings

#### Logic & correctness

#### D1 [MED] Three dead, half-wired persistence fields — one of them a `NOT NULL` column ddl-auto cannot add
- **Where:** `notification/pushnotification/domain/CustomerNotification.java:61-68` (`hiddenAt`, `needsEmailNotification`, `notifiedByEmailAt`); `src/main/resources/db/create.sql:15` (`needs_email_notification boolean not null`)
- **Problem:** None of the three fields has an accessor, a mutator, a query, or a Javadoc (`hiddenAt` has none at all); no code path can ever set `needsEmailNotification` to `true`, so the email flow they scaffold can never trigger. Worse, the column is `NOT NULL` with no DB default: under `ddl-auto=update` the `ALTER TABLE ... ADD COLUMN ... NOT NULL` fails on any non-empty existing `customer_notifications` table, after which every INSERT (which lists the column) fails — notification creation breaks on existing dev databases. Also note the stray formatting `= false ;` on line 65.
- **Fix:** Delete the three fields (and their columns from `create.sql`) until the hide/email features are actually built; when reintroducing, follow the codebase's own rule (nullable wrapper + backfill, or DB default).
- **Effort:** S

## Application

### What's already good

- Both list reads are hard-capped at 10 (`GetCustomerNotificationsUseCase.java:19`) — no unbounded fetch (CC-3 does not manifest here).
- `RegisterCustomerNotificationUseCase`'s sealed `Command` + exhaustive `switch` is exactly the right shape: adding a `NotificationType` without a command variant fails to compile, and both use cases carry real unit tests (`GetCustomerNotificationsUseCaseTest`, `RegisterCustomerNotificationUseCaseTest`) — the only pure unit tests in a `@SpringBootTest`-heavy codebase.

### Findings

#### Logic & correctness

#### A2 [HIGH] Nothing can ever mark a customer notification read — the unread badge only grows ✅ Fixed 2026-07-26
- **Where:** `notification/pushnotification/application/` (no mark-read use case exists); `notification/pushnotification/web/CustomerNotificationController.java:31-46` (GET-only surface); `notification/pushnotification/domain/CustomerNotification.java:92` (`markRead()` — zero callers); `notification/pushnotification/domain/CustomerNotificationRepository.java:12` (`findById` — zero callers)
- **Problem:** The read-state lifecycle is half-built: `readAt`, `markRead()`, `isRead()`, the unread index, the unread list/count endpoints and the `read` flag in `NotificationView` all exist — but no use case or endpoint ever flips a notification to read. `findById` on the port exists solely for that missing use case. Every notification stays unread forever, so the badge count increases monotonically for the life of the account and the "unread" list is just "all, capped at 10". The admin side has exactly this feature (`MarkAdminNotificationReadUseCase` + `POST .../read`, `POST .../read-all`); the customer side stops at reads.
- **Fix:** Add `MarkCustomerNotificationReadUseCase` (load via `findById`, verify `recipientId` equals the caller — the ownership check matters, cite CC-1 — then `markRead()` + save; plus a bulk mark-all bounded like the admin cap) and `POST /api/notifications/{id}/read` + `POST /api/notifications/read-all` on `CustomerNotificationController`.
- **Effort:** M

#### A3 [MED] Four of six `NotificationType`s can never be produced — no booking/marketing wiring
- **Where:** `notification/pushnotification/listeners/` (only `NotificationListener` + `SupportNotificationListener` exist); `notification/pushnotification/domain/NotificationType.java:16-25` (`PICKUP_INFO`, `BOOKING_UPDATE`, `PROMOTION`, `GENERAL`); `notification/pushnotification/application/RegisterCustomerNotificationUseCase.java:68-85` (commands with zero producers)
- **Problem:** Only support events create customer notifications. `BookingEvent.PickupInfoAdded` — which carries everything the `PickupInfo` command needs (`ownerId`, `bookingReference`, `pickupAt`, `pickupPoint`) — is consumed only by the email stub (`notification/email/listeners/BookingListener.java:21`), so pickup details never reach the notification centre; no listener produces `BOOKING_UPDATE` for confirmations/cancellations; `PROMOTION`/`GENERAL` have no producer (no admin endpoint, no listener). The types, factory methods, commands and even their unit tests are dead scaffolding.
- **Fix:** Add a `BookingNotificationListener` mapping `PickupInfoAdded` → `Command.PickupInfo` (straightforward today). `BOOKING_UPDATE` needs `BookingEvent.Confirmed`/`Cancelled` to carry an owner id first (booking-module change — see Notes in `email.md`); `PROMOTION`/`GENERAL` need an admin-facing send endpoint or should be removed until one exists.
- **Effort:** M (pickup part S)

#### Readability

#### A4 [LOW] Use-case Javadoc promises pagination and clearing that don't exist
- **Where:** `notification/pushnotification/application/GetCustomerNotificationsUseCase.java:12` ("a customer with more paginates or clears them")
- **Problem:** The page is fixed at 0 (`:29, :34`), no page parameter is exposed anywhere up the stack, and there is no clear/hide operation (the `hiddenAt` field is dead, D1). Javadoc/code drift.
- **Fix:** Reword to "shows only the newest 10" — or actually expose the port's `page` argument on the controller.
- **Effort:** S

## Listeners

### What's already good

- The `NotificationListener` design note is exemplary: it explains *why* it is a `@TransactionalEventListener(AFTER_COMMIT)` and not `@ApplicationModuleListener` (push must reflect a committed row; the fat `Payload` must never be squeezed into `event_publication.serialized_event`'s varchar(255)) — a deliberate, documented dodge of a known platform trap.
- `SupportNotificationListener`'s Javadoc matches reality, including the subtle case that `AdminReplied` also fires for the first message of an admin-started ticket while `TicketClosed` carries no email.

### Findings

#### Logic & correctness

#### A5 [MED] `SupportNotificationListener` is not idempotent under event redelivery
- **Where:** `notification/pushnotification/listeners/SupportNotificationListener.java:25-35`
- **Problem:** The house convention requires idempotent `@ApplicationModuleListener`s, and Modulith's incomplete-publication resubmission (e.g. after a crash mid-listener, or an operator replaying `IncompleteEventPublications`) will re-run `on(...)`. `RegisterCustomerNotificationUseCase.execute` unconditionally creates a fresh aggregate with a random UUID — each redelivery yields a duplicate notification row and a duplicate SSE push. Same defect on the admin side (`adminnotification.md` A4).
- **Fix:** Give notifications a producer-side dedup key (e.g. unique `(recipient_id, type, ticket_id/occurred_at)` derived from the event) and make `execute` an upsert/no-op on conflict — or document/accept at-least-once explicitly.
- **Effort:** M

## Infrastructure

### What's already good

- `CustomerNotificationJpaRepository` + `CustomerNotificationRepositoryAdapter` follow the house pattern exactly: package-private Spring Data interface, `@Repository` adapter implementing the domain port, derived queries that map 1:1 onto the two indexes. No findings.

## Web

### What's already good

- Per-user scoping is airtight: both controllers key every read by the id inside the verified token (`@CurrentCustomer` / `@CurrentUser`), `PushNotificationController.customerId` re-checks the role defensively even though `NotificationApiRules` (`/api/notifications/**` → `CUSTOMER`) already gates the URL — a customer cannot read or stream another user's notifications.
- `PushNotificationRegistry` gets the hard SSE details right: self-evicting emitters (completion/timeout/error), an initial `connected` event to flush proxy buffers, and a scheduled `:keepalive` comment (`@EnableScheduling` is on via `shared/infrastructure/SchedulingConfig`).

### Findings

#### Logic & correctness

#### W6 [MED] `push()` lets `IllegalStateException` escape and abort the fan-out
- **Where:** `notification/pushnotification/web/PushNotificationRegistry.java:67-74` (catches only `IOException`); contrast `:88` where `heartbeat()` also catches `IllegalStateException`
- **Problem:** `SseEmitter.send` throws `IllegalStateException` once the emitter has completed — a real race the heartbeat already defends against (timeout/complete between `streams.get` and `send`). In `push()` it is uncaught: it aborts the loop over the customer's remaining emitters and propagates into `NotificationListener.on`, killing that event's delivery. The same asymmetry exists in `AdminPushRegistry.pushTo`, where the blast radius is worse (see `adminnotification.md` W7).
- **Fix:** Catch `IllegalStateException` alongside `IOException` in `push()` and evict, exactly as `heartbeat()` does.
- **Effort:** S

#### Performance

#### W7 [MED] The streams map never drops empty entries — it grows with every user who ever connected
- **Where:** `notification/pushnotification/web/PushNotificationRegistry.java:95-100` (`remove` empties the `CopyOnWriteArrayList` but never removes the map key); `:37`
- **Problem:** Each unique customer id leaves a permanent `Map` entry holding an empty collection after their streams close. Beyond the slow memory leak, on the admin twin this makes `connectedAdminIds()` report long-gone admins, and the push listener then runs a subscription DB query per stale admin per event (`adminnotification.md` A5 compounds this).
- **Fix:** In `remove`, drop the key when the collection empties (`streams.computeIfPresent(id, (k, c) -> { c.remove(emitter); return c.isEmpty() ? null : c; })`).
- **Effort:** S

#### Organization

#### W8 [LOW] The registry is infrastructure living in `web`, and its Javadoc claims an `internal` package that doesn't exist
- **Where:** `notification/pushnotification/web/PushNotificationRegistry.java:23-27` ("Public within the module … still `internal`, so it is not part of the notification module's API"); `notification/pushnotification/listeners/NotificationListener.java:4` (listeners importing `web.*`)
- **Problem:** The registry is stateful connection infrastructure, not web-layer code; parking it in `web` forces a listeners→web dependency, and the Javadoc's "still internal" is factually wrong — this module has no `internal/` package (see README priority 3). It is only shielded by Spring Modulith's default sub-package rule.
- **Fix:** Move it (and its admin twin) to `infrastructure/` — ideally as one shared class (see `adminnotification.md` W8) — as part of the module-layout normalization.
- **Effort:** S (M if folded into the layout move)

## Minor items (uncurated)

- `NotificationView` exposes both `readAt` and `read` — redundant (`read` = `readAt != null`); harmless but the API now has two sources of truth.
- `NotificationView`/`AdminNotificationView` serialize the **domain** `Payload` records straight into the API — the HTTP contract and the `jsonb` persistence format are the same Jackson shape, so renaming a payload field silently changes both the API and how stored rows deserialize. Worth an explicit round-trip test per field rename, or a mapped web view if the contracts should diverge.
- `PayloadJsonTest.everyKindKeepsItsConcreteTypeThroughTheBaseType` covers 5 of 6 payloads — `SupportClosedPayload` is missing from the array despite the test's name; its Javadoc also mentions `@JsonProperty` annotations the records don't have.
- `CustomerNotificationCreated` carries the whole `Payload` — fine for the in-memory `@TransactionalEventListener`, but anyone later "upgrading" it to `@ApplicationModuleListener` would hit the varchar(255) limit; the class Javadoc could warn about that.

## Cross-cutting items affecting this sub-module

- **CC-4** — `needs_email_notification boolean not null` (`db/create.sql:15`) cannot be added by `ddl-auto=update` to a populated table (finding D1); `payload jsonb` relies on the app-wide Jackson format mapper; no FK anywhere (`recipient_id` is a raw UUID by design).
- **CC-7** — 3 real unit tests + 1 JSON round-trip test here (a bright spot), but zero coverage of `PushNotificationRegistry` (eviction races, heartbeat), the listeners, or the controller path.
- **CC-9** — 4 of 6 `NotificationType`s plus their commands/factory methods are unproduced dead scaffolding (A3); `hiddenAt`/`needsEmailNotification`/`notifiedByEmailAt` dead (D1); `findById`/`markRead` uncalled (A2).
