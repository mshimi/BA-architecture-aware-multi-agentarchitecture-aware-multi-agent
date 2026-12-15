# GetYourGuide option references

The admin product's Options tab offers **Link GetYourGuide option**. Save the numeric GYG option ID and, optionally, its activity ID. The activity belongs to the whole local product; each option keeps its own GYG option reference. These values persist in the existing GYG product snapshot and indexed reference columns. No migration is required.

The supplier product ID (`gyg-<local option UUID>`) remains the identity used by incoming availability/reserve/book `productId` fields. The numeric GYG option ID is separate. Recording it does not change request routing, configuration revisions, inventory, sales state or remote connection state, and does not call GYG or publish a listing. Ownership and connectivity remain unverified by this workflow.

`POST /api/admin/getyourguide/environments/{environment}/products/{productId}/remote-links` requires an authenticated administrator, `Idempotency-Key`, and `expectedVersion`. Its body accepts optional `remoteActivityId` and an `options` array of `{optionId, remoteOptionId}`. IDs must be positive integers. Reusing an ID for another owner in the same environment fails atomically; the database also protects concurrent claims. Identical command retries replay the saved result. Omitting the activity leaves it unchanged.

Existing references may be repeated, but cannot be cleared or reassigned through this action. Archived products/options cannot be linked. The existing configuration rules prevent editing linked options' schedule, pricing and attendance/ticketing rules. Finish configuration before recording the option reference. A correction/unlink workflow is outside this command's scope.
