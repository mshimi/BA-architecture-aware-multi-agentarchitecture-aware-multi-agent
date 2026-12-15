# GYG inbound request history

The GYG module owns capture, delivery and the `gyg_request_audit` PostgreSQL table (V48).
The admin module does not subscribe to these events or own their persistence.
The `/admin/audit/gyg` UI reads a GYG-owned query endpoint.

## Reading the history

`GET /api/admin/audit/gyg` returns paged metadata without loading event JSON. Filters are
`environment`, `outcome` (`SUCCESS` or `FAILURE`), exact `endpoint`, exact `productId`, and
`reference` (exact supplier booking, GYG booking, or reservation reference). `from` and `till`
are inclusive UTC calendar dates. Pages are zero-based, default size 25, maximum size 100;
results sort by occurrence descending, then UUID descending for ties. A read-only repeatable-read
transaction keeps the page and count consistent while the consumer adds records.

`GET /api/admin/audit/gyg/{id}` loads one sanitized event with its stored metadata. Both routes
require the existing `VIEW_AUDIT_LOG` permission and return `Cache-Control: no-store`. Reads stay
available while capture is disabled. There are no cross-module queries. Manual cleanup is documented below.

Failure means an HTTP status of 400 or above, a GYG error code (including HTTP 200 errors), or an
unhandled application failure. The UI exposes these separately alongside body capture states,
redaction counts, and observed byte counts. Duration measures request handling/capture up to
event preparation, excluding queue publication. Records appear only after the consumer commits;
an empty list is not proof that no request arrived or that capture is configured correctly.

## Delivery and performance

The filter is installed only in GYG security chains, ahead of authentication and credential
cooldowns, and only when audit is enabled. It includes rejected credentials, validation failures,
the `/gygtest` and `/gyg-sandbox` surfaces, and the main configured surface. Main environment uses
the same `app.getyourguide.availability.environment` setting as the inbound availability handler.

Each synchronous HTTP exchange creates a version-1 event with its own UUID. Request bodies are
captured as consumed, capped at 16 KiB; rejected/unread bodies are marked NOT_READ rather than
read eagerly. Responses are streamed through a bounded 64 KiB tee. Oversized, non-JSON and invalid
JSON bodies retain metadata/state only. The allowlist removes free text, traveler information,
credentials and redeemable tickets. No headers or raw query string are stored.

The request performs **no audit database writes** and does not use Spring Modulith's database
event publication registry. It publishes a sanitized event to Google Pub/Sub and waits for the
publish acknowledgement. This is a network operation, not zero-cost logging. The HTTP publish
timeout defaults to one second, with no request-path retry loop and at most 16 concurrent
publishes. OAuth credentials use ADC; initial acquisition happens at startup and later token
refresh can add overhead beyond the HTTP request timeout. Publish duration and failures are
metered. Measure p95/p99 latency on the deployed service before enabling production traffic.

Before Boot signals readiness, an `ApplicationRunner` uses the same client and credentials to call
Pub/Sub `testIamPermissions` for `pubsub.topics.publish`. This warms DNS/TLS/HTTP transport and checks
the permission response without publishing synthetic audit records. It is a preflight only; real
publishes still enforce IAM. Startup requests allow ten seconds, with at most three attempts for
transport/timeouts, HTTP 429 or 5xx. Other failures stop startup immediately. Failure prevents the
new revision becoming ready; Cloud Run's configured readiness startup probe keeps traffic on the
previous revision. Ordinary event publication retains its one-second timeout and never retries on
the GYG request thread. Warmup does not guarantee against later reconnects or service outages.

`POST /internal/getyourguide/audit-push` receives wrapped Pub/Sub messages automatically; no scheduler
or polling job exists. Its dedicated security chain verifies Google's RS256 signature, issuer,
expiry, configured audience, verified email and exact push service-account identity. Browser
cookies and the application's admin tokens cannot authenticate on this route. The controller
also checks the configured subscription and bounded envelope/event sizes.

Each accepted event is saved in an independent GYG database transaction. The endpoint returns
204 only after commit; database failures return 503, leaving Pub/Sub to retry. A lost HTTP
acknowledgement is safe because the event UUID deduplicates redelivery. Invalid/unsupported
messages receive a non-success response and remain subject to the subscription's retry and
dead-letter policy. Configure and monitor that policy before enabling capture.

## Failure limits

Durability starts when Pub/Sub accepts the message. A process crash before acceptance, publisher
saturation, credentials failure or a queue outage can leave a gap. A timeout is ambiguous: a
message may have been accepted even though the acknowledgement was not received. Audit failures
never change the booking response or force a client to retry a successful booking. Failures emit
an event-ID error log and `gyg.audit.publish{outcome=failed}`. Publisher diagnostics also include only
fixed failure categories, startup/publish phase, numeric HTTP status and elapsed milliseconds;
they never include exception text/causes, credentials or message bodies. The counter
`gyg.audit.publisher.failure{phase,reason}` distinguishes credential, connect/request timeout,
transport, HTTP rejection, malformed acknowledgement and capacity failures. Do not describe this as an
absolute guarantee to record every request during infrastructure failure.

The consumer exports `gyg.audit.persisted` (successful deliveries, including duplicates and
previously deleted IDs), `gyg.audit.delivery.failed`, and `gyg.audit.rejected`. Inspect Pub/Sub
backlog/oldest-unacked age and dead-letter messages as well as these application metrics.

## Manual date-range cleanup

No automatic deletion or retention schedule exists. Both cleanup endpoints require `ROLE_ADMIN`
and the new `DELETE_GYG_AUDIT` permission, plus the normal admin API CSRF protection. Existing
read access (`VIEW_AUDIT_LOG`) does not grant deletion. Grant the cleanup permission explicitly
through admin management; it is not automatically granted to existing administrators.

1. `POST /api/admin/audit/gyg/cleanup/preview` with JSON:
   `{"environment":"PRODUCTION","from":"2026-08-01","till":"2026-08-31"}`.
   Returns the matching `count`. Both dates are inclusive UTC calendar days and environment is required.
2. `DELETE /api/admin/audit/gyg/cleanup` with the same range plus `expectedCount` from the preview
   and `confirm:true`. Returns `operationId`, `range`, and `deletedCount`.
   If the count changed, the whole action is rejected with 409 `AUDIT_RANGE_CHANGED`; preview again.

Cleanup deletes request/response data only from the GYG audit table. A small GYG-owned receipt
records the administrator, date range, count and operation time; UUID-only deletion receipts
prevent a retried queue event from restoring an already-cleared body. No raw body or customer
information is retained in those receipts. Newly arriving distinct events can still appear in
the selected dates; the endpoint clears currently stored records, not future deliveries.
A transaction-scoped shared/exclusive lock coordinates push saves with manual cleanup so a
concurrent retry cannot race the deletion receipts. Normal push saves can run concurrently.

## Activation checklist

1. Apply V48 (audit table) and V49 (manual cleanup receipts).
2. Create a dedicated Pub/Sub topic and authenticated **push** subscription pointing at the
   backend HTTPS `/internal/getyourguide/audit-push` endpoint. Configure message retention,
   retry backoff and a dead-letter topic/subscription with the required Pub/Sub service-agent
   permissions. Monitor dead letters rather than silently discarding them.
3. Grant the existing runtime service account publisher access on this topic. Configure a
   dedicated push service account and grant the Pub/Sub service agent token-creation permission
   on that account. Grant Cloud Run invoker access if required by the service's ingress/auth setup.
   Use the exact audience validated by the application. No scheduler or subscriber/pull permission
   is required by the backend runtime.
4. Set `GYG_AUDIT_TOPIC`, `GYG_AUDIT_SUBSCRIPTION` to full resource names;
   set `GYG_AUDIT_PUSH_AUDIENCE` to the configured HTTPS audience and
   `GYG_AUDIT_PUSH_SERVICE_ACCOUNT` to the dedicated service-account email.
   Set `GYG_AUDIT_ENABLED=true` only when delivery is configured. Default remains false.
5. Verify authenticated and rejected GYG requests appear in `/admin/audit/gyg`, failed pushes
   retry safely, duplicate deliveries persist once, and a deleted event cannot be restored by
   redelivery. Measure request-path publish latency before considering capture live.

Production queue resources and scoped IAM were provisioned on 2026-09-21; deployment and
live-delivery verification remain pending. Exact resources and rollout status are recorded in
`docs/deployment/GYG_AUDIT_PUSH_ROLLOUT.md` at the backend repository root.
References: [Pub/Sub push delivery](https://cloud.google.com/pubsub/docs/push),
[authenticated push](https://cloud.google.com/pubsub/docs/authenticate-push-subscriptions),
[publish](https://cloud.google.com/pubsub/docs/reference/rest/v1/projects.topics/publish).
Readiness references: [Pub/Sub permission preflight](https://docs.cloud.google.com/pubsub/docs/reference/rest/v1/projects.topics/testIamPermissions),
[Boot application readiness and runners](https://docs.spring.io/spring-boot/reference/features/spring-application.html).
