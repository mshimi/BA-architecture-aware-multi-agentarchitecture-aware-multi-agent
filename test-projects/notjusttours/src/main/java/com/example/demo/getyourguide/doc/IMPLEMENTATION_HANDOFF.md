# GetYourGuide implementation handoff

> Historical preparation/review baseline. See [implementation status](IMPLEMENTATION_STATUS.md) for code now delivered and [module rules](MODULE_RULES.md) for the latest owner decisions. Product and option text now uses the existing shared Translated object; the single-locale question is resolved.


Date: 2026-09-08. Planning only; this document adds no code or endpoint contract.

## First delivery to prepare

Start with local draft creation. The user chooses one of three workflows:

| Workflow | Admin input | Current contract |
|---|---|---|
| Empty draft | Own product content, which can be incomplete | CreateDraftProductUseCase exists as an interface |
| From one excursion | Source excursion, fields/media to copy, selected transfer combinations, own edits | CreateProductFromExcursionUseCase is proposed and missing |
| From several excursions | Shared product wording, explicitly selected excursion/attendance combinations | CreateProductFromExcursionsUseCase is proposed and missing |

The proposed POST product action dispatches by creation mode. Final DTOs still need design. Creation from sources must be one application command and transaction for the product and all requested draft options. The frontend must not approximate it with a create request followed by multiple independent add-option requests.

## Creation rules to preserve

- Copy choices are explicit. Unselected source content is not silently populated. The admin may choose all, some or none, then edit the selected values.
- Missing content is allowed in a draft; enabling sales validates required content and configuration.
- Copying editorial values is independent of commercial inheritance. Later source wording changes do not overwrite local product wording automatically.
- Each option references exactly one excursion and its selected attendance/transfer configuration. Do not generate every possible combination unless the admin selected it.
- Several starting times belong inside one option; they do not require duplicate options for morning and afternoon.
- Source identity and commercial facts are validated on the backend. Client selections are not authoritative prices or proof of source validity.
- Preserve both per-option pricing modes. The source-derived formula and Managed price validation require explicit contracts.
- Creating a local draft must not claim remote publication or reuse remote identifiers from a source.
- Duplicate-safe submission and concurrent edit behavior must be implemented deliberately. The existing shared claim mechanism is not already response replay.

## Decisions and contract work before the source-based handlers

| Gap | Work needed |
|---|---|
| Source gateway | Expose the authoritative content/attendance/commercial facts needed for these workflows through an approved module boundary. Current calendar access is insufficient for transfer details and complete pricing. |
| Content language | Catalog content is multilingual; current GYG ProductContent has scalar title/description fields. Decide the selected locale and fallback or evolve the channel model explicitly. |
| Media copying | Decide how selected existing media identifiers are referenced and validated. Copying metadata does not mean uploading another file or transferring deletion ownership. |
| Draft options | Model the selected source/attendance even before a complete OptionConfiguration exists; current AddDraftOption input alone does not express the full workflow. |
| Source freshness | Define how submission handles a source or transfer that changed after selection. Validate at command time and return actionable failures. |
| Idempotency and versions | Define command keys, result replay/conflicting payload behavior and optimistic concurrency responses. |
| Product reactions | Discuss child/source-change stories before implementing automatic parent or sibling effects. |
| Reads | Agree separately on GYG read contracts before building complete product list, detail and readiness flows. Existing catalog picker reads can be reused. |

The [endpoint plan](ADMIN_ACTION_ENDPOINTS_PLAN.md) is the detailed inventory of all actions and missing use cases. Inventory pools and ticket redemption are conditional/later work, not prerequisites to writing a draft.

## Suggested sequence

1. Settle the source boundary, copy/language/media contract and draft-option shape.
2. Refine the creation interfaces and define meaningful domain rules for draft creation.
3. Implement the creation handlers with repository transactions, authorization, idempotency and focused behavior tests.
4. Add the planned action adapters and their request/response/error mapping.
5. Build the frontend creation workflow with the existing admin shell and shared UI.
6. Design read contracts separately, then complete navigation to persisted products and the editing/readiness experience.

This sequence is a proposal. It does not broaden the current documentation-only request into implementation.
