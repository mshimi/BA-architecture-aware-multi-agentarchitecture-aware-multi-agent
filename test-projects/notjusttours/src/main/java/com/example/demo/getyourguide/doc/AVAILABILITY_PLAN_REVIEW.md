# Availability continuation — implementation review

Reviewed against `C:\Users\Mshim\.claude\plans\for-the-avalabality-we-merry-sunset.md` on 2026-09-14.
Backend and frontend work is on `feature/gyg-domain`. The original plan was read without modifying it.

## Package status

| Plan package | Result |
|---|---|
| 1. Enable, disable, archive | Reviewed the existing partial implementation and completed retry behavior, readiness integration, documentation and regression checks. Product/option transitions preserve bookings and child state. Enabled configuration is frozen; disabled drafts remain editable; archives remain immutable. |
| 2. Catalog CSRF exception | Implemented the narrow exception for explicit catalog server credentials. Cookie-only requests retain CSRF protection. Removed Spring Resource Server's implicit broader CSRF exception. |
| 3. Expire holds | Implemented all-environment expiry with independent transactions, pool-before-reservation locking, bounded pages and shared cron dispatch. Removed the private in-process scheduled worker. |
| 4. Range preparation | Added the admin endpoint and frontend range form, inclusive 120-day limit, per-date results, stable retry keys, run-local quote/profile caches and independent price validity. Unprepared categories have empty reference prices; unpriced availability rows are omitted. |
| 5. Availability push | Added V34, the inbox/desired/accepted ledger, application planner and sender, HTTP/recording sink implementations, retries, rate/slot limits, zero-vacancy closures and admin resync. Prior local notification evidence is migrated before retiring the old table. |
| 6. Live source seats | Added the catalog seat-facts contract, scoped service credential and GYG-owned HTTP mapping. Production uses live facts. Near/far polling preserves content revisions on freshness-only updates and fails closed on missing or unsupported facts. |
| 7. Price horizon | Added scheduled preparation for eligible shared resources, nearest dates first. Fresh dates consume no write budget; failures count toward the work limit. |
| 8. Deployment hygiene | Updated environment configuration, secret bindings, inbound credential isolation, rollout documentation and the full production-protocol integration test. Cloud and portal rollout remain pending. |

## Verification

Final verification on 2026-09-14: `mvn -q test` succeeded with 2,766 cases, zero failures/errors and one skipped (2,765 passed). Frontend type checking and GetYourGuide ESLint passed; Vitest passed all 23 tests across five files. Browser checks used the usual localhost:3000 app and local Docker database. Regression cases are consolidated into existing fixture/test classes where appropriate, rather than requiring every proposed test filename in the plan.

- Lifecycle/domain/repository/admin tests cover transitions, readiness, frozen configuration, optimistic concurrency, replay and snapshot compatibility.
- `GygProductionApiFlowTest` uses a disposable PostgreSQL database, real admin endpoints and the production Basic-auth surface: create/configure/enable → availability → reserve → book → cancel. It also checks registration and access protection for all five cron jobs.
- `AvailabilityPushFlowTest` and `HttpGygSupplierApiClientTest` cover sibling options, deduplication, vanished departures, price payloads, disabled sending, 429, invalid-product responses, transient failures and bounds. Private flow tests cover the recording sink.
- `ChannelSourceSecurityTest` and `LiveSourceSeatHttpTest` cover scoped credentials, cookie CSRF, HTTP source mapping, missing credentials, 404/500 responses and range validation.
- Source refresh/preparation tests cover freshness renewal, capacity changes, old observations, quote reuse, nearest-date ordering and bounded work.
- Browser on the usual localhost:3000 app: enabled configuration is locked; draft controls remain available; oversized ranges are blocked; two-day refresh submits and its results survive inventory reload. The test found and fixed the missing `type="submit"` on the range button.
- The local `/gygtest/1/suppliers/notjusttours/products` response contains saved options. Test credentials receive `AUTHORIZATION_FAILURE` on `/1/...`.

## Operational limits and next approval

Local outbound delivery stays disabled during testing. No production database, cloud secret, Scheduler job or GetYourGuide portal configuration was changed.

Follow [the rollout checklist](../../../../../../../../docs/deployment/GETYOURGUIDE_ROLLOUT.md) before deployment. It includes the legacy-table backup check, secret setup, paused Scheduler staging and portal certification. Cloud Scheduler cannot create a job with `state: PAUSED`; the checklist explains how to create with a safely future temporary schedule, pause it, and update its schedule while paused.

The reciprocal GYG-to-catalog commitment feed and event listener remain separate work. Until that feed exists, confirm an operational allocation before enabling production sales; a GYG cap alone cannot prevent concurrent overselling across channels. Private resource coordination remains Sandbox-only. The inbound `/notify` endpoint remains log-and-acknowledge, as requested.

See [Availability operations](AVAILABILITY_OPERATIONS.md) and [Sales lifecycle](SALES_LIFECYCLE.md) for the implemented admin workflow and configuration.
