# Availability operations

Updated 2026-09-14. Implements packages 2–7 of the availability continuation plan.

## Admin workflow

1. Configure the product and options, including selling prices and one shared pool per source excursion.
2. Choose the default allocation once. Date exceptions are optional.
3. Use **Refresh seats and selling prices for several days** (up to 120 dates). Each date reports an error or the number of prepared departures. Retrying retains completed work.
4. Enable options, then the product. Source freshness and actual remaining capacity still control bookability.
5. After portal mapping, `POST .../products/{productId}/availability/resync` queues all linked pools. It requires ADMIN, CSRF and an idempotency key.

Range endpoint: `POST /api/admin/getyourguide/environments/{environment}/inventory/{poolId}/refresh-range`, body `{ "from": "2026-10-01", "to": "2026-10-31" }`. Bounds are inclusive. Each source refresh is journaled with a date suffix. Network failures do not undo successful dates.

## Data ownership

The catalog serves version 1 seat facts at `GET /api/admin/catalog/channel-sources/{id}/seats?from=…&to=…`. These separate produced capacity from storefront holds/bookings. GYG consumes HTTP DTOs; neither module imports the other's Java types. GYG reservations, commitments, limits and prepared prices remain in GYG tables.

Production uses live facts. Sandbox/Certification use explicit fixtures; `GYG_LIVE_SEATS_IN_SANDBOX=true` can opt Sandbox into the live feed. Unsupported mixed/unequal pooled capacities close availability. Stop-sales close the affected starts. Freshness-only observations keep a stable content revision and do not enqueue duplicate pushes.

Background catalog reads send `X-Internal-Key`, configured through `INTERNAL_SERVICE_SECRET`. This grants SERVICE only on the catalog channel-source routes. Interactive preparation forwards the administrator JWT. Only explicit server credentials on these routes bypass CSRF; cookie requests and other admin routes remain protected.

Prepared selling prices remain valid for `app.getyourguide.prepare.valid-for=P7D`. Source seats have independent freshness: 30 minutes near-term, 12 hours farther out. A preparation run caches source profiles and repeated quotes, and skips unchanged option/configuration/source revisions while prices have more than 20 minutes left. Pricing-category discovery can return categories with no reference price; unpriced availability rows are skipped.

## Scheduled work

| Job | Cadence | Work |
|---|---|---|
| `gyg-expire-holds` | Every minute | All environments; at most 10 pages × 100 holds each |
| `gyg-push-availability` | Every minute | Coalesce up to 200 changes, plan and deliver differences |
| `gyg-refresh-seats` | Every 2 minutes | Near dates, approximately today through +14 |
| `gyg-refresh-seats-far` | Every 4 hours | Dates +15 through +365, HTTP batches ≤120 days |
| `gyg-prepare-horizon` | Every 10 minutes | Eligible shared pools, nearest dates first, bounded preparation |

Jobs run only through authenticated `/internal/cron/{name}` requests. There is no GYG `@Scheduled` worker. See the deployment checklist for creating Scheduler jobs.

Hold expiry locks the frozen pool before the reservation and updates reservation/claims atomically. Consumed holds keep their confirmed capacity. One failed hold does not undo other expirations.

## Outbound delivery

`gyg_inventory_changes` is the input inbox; `gyg_availability_pushes` stores desired and accepted state per environment, option and instant. Identical state is not resent. Vanished/disabled departures are sent with zero vacancies. HTTP 202 acknowledges; 429 stops the batch and defers; `INVALID_PRODUCT` waits for a new change/resync; other failures back off up to an hour. Requests have ≤500 starts and a durable rolling rate budget.

`GYG_PUSH_ENABLED=false` keeps work pending. Default `GYG_PUSH_SINK=http` calls the configured GYG URL in every environment. Use the GYG `/sandbox` outbound URL for portal testing. Local `recording` writes `gyg_sandbox_pushes` and refuses Production acknowledgements. V34 preserves earlier local notification evidence before retiring its old table.

The inbound `/notify` endpoint remains log-and-acknowledge only, as previously requested.

Protocol reference: [GetYourGuide outbound endpoints](https://integrator.getyourguide.com/documentation/gyg_endpoints).

## Remaining rollout work

Deploy only after reviewing the migration backup, secret binding and paused Scheduler setup in `docs/deployment/GETYOURGUIDE_ROLLOUT.md`. Private resource coordination, reciprocal GYG-to-storefront commitments, and the later event bridge are outside this plan. Local verification does not constitute GetYourGuide certification.
