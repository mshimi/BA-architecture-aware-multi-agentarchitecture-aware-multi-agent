# Local sales lifecycle

Admin enables fully configured options first, then their product. Both must be enabled for production sales. Sandbox also permits drafts for testing. Enabling locally does not create a listing in the Supplier Portal.

`POST /api/admin/getyourguide/environments/{environment}/products/{productId}` with these suffixes:

| Action | Product suffix | Option suffix | Body |
|---|---|---|---|
| Enable | `/enable` | `/options/{optionId}/enable` | `expectedVersion` |
| Disable | `/disable` | `/options/{optionId}/disable` | `expectedVersion`, `reason` |
| Archive | `/archive` | `/options/{optionId}/archive` | `expectedVersion`, `reason` |

All require ADMIN, CSRF and `Idempotency-Key`. Reasons contain 1–500 characters. Repeating a command key returns its saved response; conflicting payloads or versions return 409.

Draft and disabled content can be edited. Enabled content is frozen until disabled. Archived content cannot be edited or enabled. Product/option transitions never cascade, cancel bookings, or release holds. Each transition records audit history and queues affected pools for availability delivery.

Readiness checks wording, attendance, schedule, prices, ticket categories and inventory. Private GROUP packages remain Sandbox-only. Shared production availability additionally requires fresh LIVE source seats; fake/stale/missing facts cannot sell.

Before a first production enable: catalog commitments reach GYG by polling. GYG commitments do not yet reach the storefront. Reserve an appropriate capped allotment for GYG; a reciprocal commitment feed is separate work.
