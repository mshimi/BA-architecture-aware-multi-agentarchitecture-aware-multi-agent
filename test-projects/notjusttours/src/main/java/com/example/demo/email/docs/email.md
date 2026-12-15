# notification/email — Sub-module Review

> **State has moved since this review (2026-08-03).** The `booking` module was deleted; its events are
> now `fulfilment.FulfilmentEvent` (per-service variants, which DO carry `ownerId`), and the email
> listeners are no longer stubs — `EmailVerificationListener`, `PasswordListener`, `SupportListener` and
> `FulfilmentListener` send through `SmtpEmailSender`/`LoggingEmailSender`. `BookingListener` no longer
> exists. Findings below that hinge on "TODO stub" or "`BookingEvent` carries no owner" are historical.

_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 4 files reviewed · docs-only review, no code changed_
_Scope: `notification/email/**`_

**Layout note (adapting the layer template to reality):** this sub-module consists of a single `listeners/` package — four `@ApplicationModuleListener` classes. There is no `application/`, `domain/`, `infrastructure/` or `web/` layer, no mail-gateway port, no adapter, and `pom.xml` contains **no mail dependency at all** (no `spring-boot-starter-mail`, no provider SDK). All findings below therefore use the `A#` prefix (listeners are application-layer stereotypes) under a single **Listeners** section.

## Listeners

### What's already good

- Every listener is correctly shaped for its job: `@ApplicationModuleListener` (async, own transaction, after the producer's commit), package-private class, constructor-free/constructor injection, consuming only the producing module's **root-API** event records (`IamEvent`, `SupportEvent`, `BookingEvent`) — no reach into foreign internals.
- The notify *policy* that does exist is right and documented: `SupportListener.java:23` skips a reply with no known customer address; `SupportListener.java:32` raises no staff alert for an admin-opened ticket; the Javadoc on each class states exactly which event triggers what.
- Listener Javadoc honestly declares the stub state ("The actual send is stubbed until a mail gateway is wired") rather than pretending delivery works.

### Findings

#### Logic & correctness

#### A1 [HIGH] Verification email is never sent — email-registered users are permanently locked out ✅ Fixed 2026-07-26
- **Where:** `notification/email/listeners/EmailVerificationListener.java:19-22` (empty TODO body)
- **Problem:** Registration puts an email account into `PENDING_VERIFICATION`, and sign-in is rejected until the emailed link is clicked (`iam/internal/application/AuthenticateUserHandler.java:128-129` returns `AccountInactive`). The link can only arrive via this listener, which does nothing — not even a log line. `AuthController` promises the whole flow (`security/internal/web/AuthController.java:135-151`: `/verify`, `/resend-verification` — "Re-send the verification link"), and `iam` dutifully publishes `IamEvent.UserAccountVerificationRequested` with the raw token (`iam/internal/application/VerifyEmailHandler.java:84`), but the token dies here. Every email-registered user is a dead end; `/resend-verification` returns 204 and also sends nothing. (CC-9)
- **Fix:** Introduce a mail-gateway SPI (see A5), then implement: build the verification URL from `event.rawToken()` + a configured frontend base URL, render the message, send to `event.email()`. Until a gateway exists, at minimum log at WARN so operators can see the drop.
- **Effort:** L (needs the gateway, config, templates)

#### A2 [HIGH] Password-reset email is never sent — forgotten password silently locks the account ✅ Fixed 2026-07-26
- **Where:** `notification/email/listeners/PasswordListener.java:17-21` (empty TODO body)
- **Problem:** `POST /api/auth/forgot-password` documents "emails a reset link" and deliberately returns 204 even for unknown accounts (`security/internal/web/AuthController.java:153-160`), so the user sees success. `iam` publishes `IamEvent.UserPasswordResetRequested` with the raw token (`iam/internal/application/PasswordManagerHandler.java:73`), and this listener discards it silently. Any email-account user who forgets their password can never recover — and the anti-enumeration 204 actively hides that from them. (CC-9)
- **Fix:** Same as A1: gateway + reset-link mail from `event.rawToken()`/`event.expiresAt()`. WARN log meanwhile.
- **Effort:** L

#### A3 [MED] Pickup confirmation is only logged — and there is no in-app fallback either ✅ Fixed 2026-07-26
- **Where:** `notification/email/listeners/BookingListener.java:20-27`
- **Problem:** `BookingEvent.PickupInfoAdded` (which carries everything needed: `ownerId`, `bookingReference`, `pickupAt`, `pickupPoint`) reaches only this stub, which logs at INFO. No email goes out, and — unlike the support flow — `pushnotification` has **no** booking listener, so no `PICKUP_INFO` in-app notification is created either (see `pushnotification.md` A3). A customer not watching their SSE stream at the right moment simply never learns their confirmed pickup time. (CC-9)
- **Fix:** Wire the mail send here once the gateway exists; independently (and cheaper), add the in-app `PICKUP_INFO` notification in `pushnotification` so at least the notification centre shows it.
- **Effort:** M (email part depends on A5)

#### A4 [MED] Support reply email and staff alert are logged, not delivered ✅ Fixed 2026-07-26
- **Where:** `notification/email/listeners/SupportListener.java:26-27` (reply to customer), `:35-36` (staff alert)
- **Problem:** Both sends are INFO logs. The customer does get an in-app/SSE notification (`pushnotification/listeners/SupportNotificationListener`), so this is degradation rather than a dead end — but a customer who closed the tab never hears the reply, and the "alert the support inbox / on-call staff" path has no delivery at all beyond the admin feed. (CC-9)
- **Fix:** Implement via the gateway; the skip-policy already coded here (blank address, admin-opened ticket) can stay exactly as is.
- **Effort:** M (depends on A5)

#### Organization

#### A5 [MED] No mail-gateway port or infrastructure exists anywhere in the codebase ✅ Fixed 2026-07-26
- **Where:** `notification/email/listeners/` (whole package); `pom.xml` (no mail dependency, verified)
- **Problem:** The four stubs all say "via the mail gateway", but no such port, adapter, configuration or dependency exists. There is nothing to wire the TODOs to, so each stub is blocked on unstated groundwork. The sub-module also deviates from the house layout even more than its siblings — no layers at all.
- **Fix:** Create `notification/internal/email/` with an `EmailSender` (or `MailGateway`) port in `application`, an SMTP/provider adapter in `infrastructure` (add `spring-boot-starter-mail` or a provider SDK), and keep the listeners as the only entry points. Design the send to be **idempotent per event** (an `@ApplicationModuleListener` redelivery after an incomplete publication must not email twice — e.g. record sent event ids, or make the gateway dedupe on a message key).
- **Effort:** L

#### Readability

#### A6 [LOW] The two account-critical stubs are completely silent ✅ Fixed 2026-07-26
- **Where:** `notification/email/listeners/EmailVerificationListener.java:19-22`, `notification/email/listeners/PasswordListener.java:17-21`
- **Problem:** `BookingListener` and `SupportListener` at least log the event they swallow; the two listeners guarding account access log nothing — the events vanish with zero operational trace, which makes A1/A2 invisible in production logs.
- **Fix:** Add a `LoggerFactory` logger and a WARN ("verification email NOT sent — mail gateway not wired") until implemented.
- **Effort:** S

#### Security

#### A7 [MED] Raw verification/reset tokens are persisted (indefinitely) in `event_publication`
- **Where:** `notification/email/listeners/EmailVerificationListener.java:18`, `notification/email/listeners/PasswordListener.java:17` (the `@ApplicationModuleListener` choice is what persists the event)
- **Problem:** Because these are Modulith listeners, every `UserAccountVerificationRequested` / `UserPasswordResetRequested` publication — carrying the **raw** token that iam itself only stores hashed (`iam/IamEvent.java:67, 88`) — is serialized into the `event_publication` table, where completed publications are retained by default. A DB read (backup leak, misconfigured access) yields valid, clickable reset links until each token's `expiresAt`. The token TTL bounds the damage but the at-rest copy defeats iam's hash-only design.
- **Fix:** Configure completed-publication clean-up (Modulith completion mode/purge job) or switch these two listeners to `@TransactionalEventListener(AFTER_COMMIT)` (losing redelivery, which is currently unused anyway) so the raw token never lands in the table. Coordinate with iam before changing event shape.
- **Effort:** M

#### A8 [LOW] Customer PII logged at INFO
- **Where:** `notification/email/listeners/SupportListener.java:27` (customer email address), `:36` and `notification/email/listeners/BookingListener.java:25-26` (user id, pickup point)
- **Problem:** The stubs log customer email addresses and user ids at INFO on every event — PII in routine logs, and it will linger after the TODOs are implemented unless removed deliberately.
- **Fix:** Drop to DEBUG and/or log ids only (ticket id, booking reference), not addresses.
- **Effort:** S

## Cross-cutting items affecting this sub-module

- **CC-9** — all five listener methods are TODO stubs: `EmailVerificationListener.java:19`, `PasswordListener.java:18`, `BookingListener.java:21`, `SupportListener.java:22` and `:31`. Findings A1–A4 above are the per-flow consequences.
- **CC-4** — `event_publication.serialized_event` is `varchar(255)` under ddl-auto; `UserAccountVerificationRequested`/`UserPasswordResetRequested` (uuid + email + ~40-char raw token + two instants as JSON) sit near that limit — a long email address can make the publish INSERT fail and roll back the registration/reset request that raised it. Owned by iam/schema, but it detonates on this sub-module's listeners.
- **CC-7** — zero tests for this sub-module (nothing to test yet; when A1/A2 are implemented they need coverage of link construction and the skip policies).

## Notes for the root summary

- iam publishes raw secrets in module events (`IamEvent.java:67, 88`); combined with Modulith event persistence this puts live tokens at rest (A7) — worth a global decision on completed-publication retention.
- `BookingEvent.Confirmed`/`Cancelled` carry no `ownerId`/customer contact (`booking/BookingEvent.java:35, 52`), so neither email nor in-app booking-update notifications can be wired to them without extending the events (booking module change).
