# Moderate a review

_Stub — moderation is decided (see the [ReviewModule plan](../../../../../../../../../../docs/tasks/plans/ReviewModule.md)),
detailed design still to write._

**In one sentence:** The admin reviews submitted **free text** (comment / website comment — ratings alone
need no moderation), approves or rejects it, and toggles a **consented** review public or hidden — a
review whose customer did not consent can never be published.

Rules already fixed: text PENDING → APPROVED / REJECTED (rejected text is hidden, the ratings still count
into the stats) · publish toggle refused without customer consent · ratings-only reviews skip moderation
entirely. Still to detail here: the moderation inbox view · does the customer learn about a rejection ·
re-edit after rejection?