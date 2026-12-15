# GetYourGuide — admin user stories

> Implementation update (2026-09-08): the three draft-creation workflows are delivered. See [current status](IMPLEMENTATION_STATUS.md). Other actions below remain planned. [Module rules](MODULE_RULES.md) supersede the old shared-only dependency restriction: GYG may consume other public module APIs; no business module may import GYG. Text uses the existing Translated object. Subsequent source-change reactions are deferred to event listeners.


Date: 2026-09-08  
Status: Proposed behavior for discussion; documentation only.  
Related plan: [Admin action endpoints](ADMIN_ACTION_ENDPOINTS_PLAN.md).

This document describes what an administrator wants to accomplish and the acceptance criteria for each
action. These are planned outcomes, not claims that the actions are implemented. The GYG use cases
currently exist as interfaces; implementation and the identified missing contracts remain future work.

The scope is admin actions. Read-only stories and endpoints are excluded. Detailed product stories about
how the aggregate reacts when one of its child options or a source excursion changes are the next step.
The criteria here describe the outcome of an admin action without specifying that full reaction model.

“Option” means a variation owned by the local GYG product, linked to one existing catalog excursion.
It does not mean a child passenger ticket. The local GYG product and the remote portal listing are
separate records.

## Working assumptions

- A product can start empty, from one excursion, or from several excursions. These are separate creation workflows.
- For one excursion, the admin selects which source content to copy; options represent selected excursion–transfer combinations.
- For several excursions, the administrator authors the shared product content and chooses the source/attendance combination for each option.
- Source excursion facts and commercial rules are maintained in catalog administration.
- Channel choices, local wording, remote links and local sales intent belong to the GYG module.
- Source-derived and Managed retail pricing remain selectable per option.
- Source-derived pricing is the proposed default, not a settled price formula.
- Dedicated channel inventory is still conditional; its stories are not approval of shared-stock behavior.
- Local enablement, remote activation and remote publication have different outcomes.
- A retry or a concurrent edit must not duplicate work or silently overwrite another administrator’s changes.

Acceptance criteria are written in the administrator’s language. Use-case names and current contract
status are collected in the traceability table at the end.

## Create and prepare the product

### ADMIN-01 — Create a draft product

**As an admin, I want to create a draft GetYourGuide product so that I can prepare an activity before offering it for sale.**

Acceptance criteria:

- I can start with an empty draft or provide initial product content.
- The new product contains no options and is not available for new bookings.
- The product belongs to the environment in which I created it; I cannot change that environment afterward.
- Retrying the same creation request does not create another product.
- Creating the local draft does not create or publish a listing in the GetYourGuide Supplier Portal.

### ADMIN-26 — Create a product from one excursion

**As an admin, I want to create a GYG product from one existing excursion, choose which source content to copy, and select its transfer arrangements so that I can reuse useful content while tailoring the channel product.**

Example:

- Source excursion: **Cairo Overday**.
- Local product: **Cairo Overday**, with only the source fields and media explicitly selected by the admin copied into the draft.
- Option: **Cairo Overday from Hurghada** = Cairo Overday excursion + Hurghada transfer arrangement.
- Option: **Cairo Overday from Safaga** = the same excursion + Safaga transfer arrangement.

Acceptance criteria:

- I choose one source excursion, then select which content fields to copy: title, description and applicable media.
- I can select specific media items rather than being required to copy the whole gallery.
- I can review and edit selected content before saving, or enter my own content instead.
- Fields I do not select are not copied. They remain empty unless I supply my own values; the system does not fill them from the source silently.
- I can copy all supported content, only some content, or no content while still creating the source-linked options.
- If I leave required selling content incomplete, I can save a draft, but it cannot be enabled until that content is completed.
- My copy selection affects channel content only. Source excursion references and inherited commercial rules are not optional content-copy fields.
- I explicitly select the supported transfer arrangements to include; the system does not create an option for every possible area automatically.
- Each selected variation becomes a draft option with its own identity, linked to that excursion and its selected attendance arrangement.
- Meeting-point attendance can be selected as another variation only when supported by the source.
- Each option can later expose multiple starting times; times are not multiplied into separate option identities.
- Source-derived prices use the excursion and that option’s selected transfer. I do not re-enter source NET prices or transfer costs.
- The product and all selected draft options are created together; an invalid source/variation produces no partially created product.
- Retrying the same creation request returns the original product and options instead of duplicating them.
- Copied product wording becomes local channel content. Later source-content edits do not silently overwrite my product wording.
- The result remains a local draft; pricing/category/inventory configuration and remote portal setup may still need completion.

### ADMIN-27 — Create a product from several excursions

**As an admin, I want to assemble one GYG product from several existing excursions so that customers can choose between related experiences within one activity.**

Example:

- Source excursion A: **Cairo — Pyramids and Grand Egyptian Museum**.
- Source excursion B: **Cairo — Pyramids and Egyptian Museum**.
- Local product: a shared title and description authored by the administrator.
- Selected options can include Grand Museum from Hurghada, Grand Museum from Safaga, and Egyptian Museum from Hurghada.

Acceptance criteria:

- I choose two or more source excursions that can be presented as related variations of the product.
- I define the shared product title, description and media selection. The system does not concatenate source content or silently treat one excursion as the product.
- I explicitly choose the excursion and supported attendance arrangement for each option.
- An option always has one source excursion and one selected attendance configuration; it does not combine several excursions into a package.
- The system does not create every possible excursion–transfer combination automatically.
- I can edit each option’s initial wording to make the museum, pickup or other selected variation clear.
- Each option resolves its own source rules and selected transfer, using its chosen channel pricing mode.
- The product and all selected draft options are created together, with duplicate-request protection.
- No source excursion is duplicated or edited by this action, and no remote GYG listing is created.

These creation workflows complement ADMIN-01 (empty draft). ADMIN-03 remains available for adding further
options to an existing product. The one-excursion workflow copies only selected content; the multi-excursion workflow
requires an intentionally authored shared product. Product-content copying is distinct from ongoing
inheritance of source commercial rules.

### ADMIN-02 — Edit product content

**As an admin, I want to edit a product’s title, description and selected media so that the product accurately describes the activity and its options.**

Acceptance criteria:

- I can save channel-specific content without modifying any source excursion.
- The product description can cover more than one excursion; it is not automatically replaced by one option’s description.
- I cannot make an enabled product’s required content incomplete without first disabling it.
- If another admin has changed the product since I started editing, my save reports a conflict rather than overwriting their changes.
- Saving local content does not claim that the remote GYG listing has been updated.

### ADMIN-03 — Add an excursion as an option

**As an admin, I want to add an existing catalog excursion as an option inside a GYG product so that I can sell an existing tour through this channel.**

Acceptance criteria:

- I choose an existing source excursion and give the option a title.
- The option starts as a draft inside the selected product.
- I can add several options based on the same excursion, for example different pickup areas.
- I can add options based on different excursions to the same product when they represent appropriate activity variations.
- Adding an option does not duplicate the source excursion or its commercial rules.
- Adding another starting time to this option does not require creating another option.

### ADMIN-04 — Edit option wording

**As an admin, I want to edit an option’s title and description so that customers can distinguish it from the other options.**

Acceptance criteria:

- I can clearly describe the selected variation, such as Hurghada pickup or Makadi pickup.
- My changes affect this option’s local wording without editing the source excursion or sibling options.
- Changing wording does not silently change the underlying excursion or pickup promise.
- I cannot edit an archived option through the ordinary content action.

## Configure the excursion’s channel options

### ADMIN-05 — Choose pickup or meeting-point attendance

**As an admin, I want to select how guests join an option so that the option offers the correct pickup or meeting-point arrangement.**

Acceptance criteria:

- I can select meeting-point attendance only when the source excursion supports it.
- I select pickup areas from the source excursion’s supported transfer configuration.
- In source-derived pricing mode, transfer costs come from the catalog; I do not re-enter them in the GYG option.
- I can group pickup areas only when the group supports one clear advertised service and selling-price promise.
- Hotel text supplied later by a traveler does not choose or change the priced pickup area.
- A material attendance change to a connected or already-used option requires a new option.

### ADMIN-06 — Choose the offered starting times

**As an admin, I want an option to inherit the excursion’s departures or offer selected departures so that I can control which times are sold on GYG.**

Acceptance criteria:

- I can inherit all applicable source departures or restrict them to selected start times and date windows.
- One option can offer multiple starts on the same day, such as 02:00 and 03:00.
- I cannot add a start that the source excursion does not operate.
- The source booking cutoff, booking horizon and stop-sales continue to apply.
- Changing the schedule selection does not create a new option identity or alter existing bookings.

### ADMIN-07 — Choose the option’s guide language

**As an admin, I want to inherit the source languages or select a supported guide language so that the option promises a language the excursion can provide.**

Acceptance criteria:

- I can keep the source-language behavior or choose a language supported by the excursion.
- I cannot save an unsupported language selection as a valid sellable configuration.
- Changing the language selection preserves my other channel settings.
- I can explicitly return the selection to inherited behavior.

### ADMIN-08 — Configure compatible ticket categories

**As an admin, I want to map the excursion’s participant rules to GYG ticket categories so that guests can book the appropriate tickets.**

Acceptance criteria:

- Source child policies, fare bands and tour type are reused rather than re-created in the GYG module.
- The selected categories must have a clear, supported source-price interpretation.
- Private-group options use compatible group sizes and pricing rules.
- I cannot configure a category whose price depends on unavailable information, such as an unspecified child age.
- Any channel restriction must remain compatible with the source excursion’s participant limits.

### ADMIN-09 — Use prices calculated from the excursion

**As an admin, I want an option’s selling prices to be calculated from the source excursion and its selected transfer so that I can maintain source prices in one place.**

Acceptance criteria:

- I explicitly select source-derived pricing for this option.
- I configure the channel currency, markup and rounding policy instead of re-entering the source NET rates.
- The resulting selling price includes the selected transfer according to the agreed pricing formula.
- The system does not apply channel markup again to an already marked-up storefront price.
- If the source cannot provide a valid price, the option does not silently switch to manually managed prices.
- Existing holds and bookings keep their accepted prices when source rates or channel pricing settings change.

### ADMIN-10 — Set complete GYG retail prices

**As an admin, I want to set complete selling prices for a particular option so that I can use a channel price that is managed separately from the source NET rates.**

Acceptance criteria:

- I explicitly select Managed pricing for that option.
- I enter complete category or group selling prices, including the chosen pickup arrangement.
- The system does not add another transfer charge or markup to those complete prices.
- Other options in the same product may continue using source-derived pricing.
- Source eligibility, supported departures and participant rules still apply.
- Switching pricing mode affects future reservations without repricing existing promises.

### ADMIN-11 — Change only the intended channel setting

**As an admin, I want to change one part of an option’s configuration or restore inheritance so that I do not accidentally replace its other settings.**

Acceptance criteria:

- A pricing-only edit preserves my pickup, schedule, language and other choices.
- An omitted setting stays unchanged.
- Returning an overridable setting to source inheritance is an explicit action.
- I can complete a draft in stages without inventing values for unfinished settings.
- An incomplete draft is not presented as ready for sale.

## Reuse existing catalog administration

### ADMIN-12 — Maintain source excursion rules in the catalog

**As an admin, I want to edit the excursion’s source rules in the existing catalog administration so that mapped GYG options reuse the same tour information and commercial behavior.**

Acceptance criteria:

- I use existing catalog actions for source NET price rules, schedules, transfer costs, stop-sales, child policies and source cancellation policies.
- I do not have to maintain another editable copy of those source rules inside each GYG option.
- GYG-specific choices, such as pickup selection and pricing mode, remain configured on the option.
- A source commercial edit does not rewrite the amounts or terms already promised in holds and bookings.
- Editing a source offer does not by itself mean that a GYG promotion has been created.

## Control local product and option sales

### ADMIN-13 — Enable a product for local sales

**As an admin, I want to enable a prepared product so that its eligible enabled options can accept new GYG reservations.**

Acceptance criteria:

- The product must contain at least one ready enabled option.
- Enabling the product does not enable every draft or disabled option inside it.
- Each reservation still depends on that departure’s eligibility, price, cutoff and available capacity.
- I cannot enable an archived product.
- The result clearly distinguishes local enablement from remote GYG publication or activation.

### ADMIN-14 — Pause all new sales for a product

**As an admin, I want to disable a product so that new reservations stop across its options while existing customer commitments remain protected.**

Acceptance criteria:

- New reservations are blocked through every option in the product.
- The individual enabled or disabled choice for each option is retained.
- Existing bookings are not cancelled and existing valid holds are not silently released.
- If the product is enabled again, each option’s own state and eligibility still apply.
- I provide a reason for the action.

### ADMIN-15 — Archive a product

**As an admin, I want to archive a product that I no longer intend to sell so that it leaves the ordinary sales workflow while its history remains available.**

Acceptance criteria:

- The archived product cannot accept new reservations.
- Ordinary editing and enablement are no longer allowed.
- Existing commitments and their references remain usable for their supported workflows.
- Archiving does not delete the source excursions or claim that the remote GYG listing was removed.
- I provide a reason; restoring an archive is outside the first version.

### ADMIN-16 — Enable one option

**As an admin, I want to enable a configured option so that it can be sold when its parent product and departure are eligible.**

Acceptance criteria:

- The option’s required configuration must be complete and compatible with the source.
- An enabled option cannot accept new reservations while its parent product is disabled.
- Other options keep their own enabled or disabled states.
- A sold-out departure does not by itself prevent the option from remaining enabled for other departures.
- An archived option cannot be enabled.

### ADMIN-17 — Pause one option

**As an admin, I want to disable a specific option so that I can stop new sales of that variation without disabling the other options.**

Acceptance criteria:

- New reservations for the selected option are blocked.
- Sibling options retain their existing local states and continue subject to normal parent/departure eligibility.
- Existing holds and bookings for the selected option remain protected.
- I provide a reason.
- The action does not change the source excursion’s publication or availability settings.

### ADMIN-18 — Archive one option

**As an admin, I want to archive an option I no longer sell so that I can retire the variation without removing its history.**

Acceptance criteria:

- The selected option leaves ordinary editing and new-sales workflows.
- Other options and the source excursion are not deleted or archived by this action.
- Existing booking and reservation references remain supported.
- Archiving does not silently remove the corresponding GYG portal option.
- I provide a reason; ordinary re-enablement is not an archive-restoration mechanism.

## Manage connections and refresh requests

### ADMIN-19 — Record the GYG portal links

**As an admin, I want to associate my local product and options with their GYG portal references so that each connected option is mapped correctly.**

Acceptance criteria:

- I can record the remote activity reference and the relevant remote option references.
- Each option link belongs to the selected local product and environment.
- A remote option cannot be linked to two local options in the same environment.
- References I leave out of an edit retain their existing values.
- The result distinguishes a verified link from an administrator-supplied reference.
- Recording links neither creates nor publishes a remote listing; clearing or remapping links needs a separate agreed workflow.

### ADMIN-20 — Request remote reactivation

**As an admin, I want to request reactivation of a GYG option after resolving a problem so that it can return to sale on GetYourGuide.**

Acceptance criteria:

- The system checks the local option’s readiness before sending the request.
- The request targets the selected connected option.
- The response states whether reactivation is confirmed, rejected, pending or uncertain.
- A timeout is not reported as successful activation.
- Retrying the same request must not produce conflicting duplicate operations.

### ADMIN-21 — Request an availability refresh

**As an admin, I want to request a refresh for selected options and dates so that recent source changes can be reflected in their channel availability.**

Acceptance criteria:

- I choose the affected options within one product and the date range.
- The refresh re-evaluates source eligibility and availability without overwriting my channel choices.
- A source-system failure is reported as a failure, not treated as a genuine sellout.
- The result distinguishes an accepted refresh request from completed remote notification.
- My identity and request are recorded so the action can be traced and retried safely.

## Conditional inventory stories

### ADMIN-22 — Create a named channel capacity pool

**As an admin, I want to create a named inventory pool for a real excursion resource so that options sharing that resource can draw from the same GYG capacity.**

Acceptance criteria:

- This story applies only if dedicated GYG allotments are retained.
- I give the pool a meaningful name and identify its resource and capacity unit.
- The system assigns the pool identity; I do not invent a pool identifier myself.
- The pool is created in the selected environment.
- Creating a pool does not copy or reserve storefront seats.

### ADMIN-23 — Assign an option to a capacity pool

**As an admin, I want to select the capacity pool used by an option so that options sharing the same resource do not each appear to have separate stock.**

Acceptance criteria:

- This story applies only to the agreed dedicated-pool model.
- I select an existing compatible pool in the option’s environment.
- The pool’s resource and capacity unit must match the option’s consumption.
- Two options assigned to the same pool share its allocation; assigning the pool does not duplicate capacity.
- A future binding change must preserve the original inventory commitments of existing holds and bookings.

### ADMIN-24 — Set dated channel allotments

**As an admin, I want to set or change a pool’s capacity for selected dates so that GYG can sell the allocation intended for those departures.**

Acceptance criteria:

- I can configure a shared daily allocation or separate allocations for underlying departures.
- I cannot enter negative quantities or reduce allocation below existing commitments.
- All options using that pool are governed by the same applicable allocation.
- A change for one day either succeeds completely or fails.
- For a batch of dates, I receive a separate success or failure result for each date.
- This changes dedicated channel allocation; it does not reserve storefront stock.

## Later booking-operations story

### ADMIN-25 — Record ticket redemption

**As an admin responsible for operations, I want to record that a guest’s ticket has been used so that the channel booking reflects attendance.**

Acceptance criteria:

- The ticket must belong to the selected booking in the current environment.
- The booking must be in a state that permits redemption.
- Recording the same redemption again does not redeem the ticket a second time.
- Where GYG notification is configured, retrying delivery preserves the original redemption.
- The result does not imply that a pending remote notification has already been delivered.

## Traceability to the endpoint plan and existing contracts

A05 is split into several user stories because selecting pickup, starting times and pricing are distinct
admin goals even though the endpoint plan groups them into one configuration action. ADMIN-12 reuses
existing catalog actions and does not add a GYG endpoint. ADMIN-26 and ADMIN-27 add two creation workflows under A01. Therefore 27 stories map to the 17 planned
GYG action routes (including the extended creation route) plus existing catalog administration.

“Existing interface” always refers to a contract, not an implemented GYG use case.

| Story | Planned action | Use case | Current status |
|---|---|---|---|
| ADMIN-01 | A01, EMPTY | UC-01 CreateDraftProductUseCase | Existing interface for empty drafts only |
| ADMIN-26 | A01, FROM_EXCURSION | Proposed CreateProductFromExcursionUseCase | Missing orchestration interface |
| ADMIN-27 | A01, FROM_EXCURSIONS | Proposed CreateProductFromExcursionsUseCase | Missing orchestration interface |
| ADMIN-02 | A02 | UC-02 EditProductContentUseCase | Existing interface |
| ADMIN-03 | A03 | UC-03 AddDraftOptionUseCase | Existing interface |
| ADMIN-04 | A04 | Proposed EditOptionContentUseCase | Missing interface |
| ADMIN-05 | A05 | UC-04 ConfigureOptionUseCase | Existing interface needs revision |
| ADMIN-06 | A05 | UC-04 ConfigureOptionUseCase | Existing interface needs revision |
| ADMIN-07 | A05 | UC-04 ConfigureOptionUseCase | Existing interface needs revision |
| ADMIN-08 | A05 | UC-04 ConfigureOptionUseCase | Existing interface needs revision |
| ADMIN-09 | A05 | UC-04 ConfigureOptionUseCase | Existing interface needs revision |
| ADMIN-10 | A05 | UC-04 ConfigureOptionUseCase | Existing interface needs revision |
| ADMIN-11 | A05 | UC-04 ConfigureOptionUseCase | Existing interface needs revision |
| ADMIN-12 | Existing catalog actions | Catalog price, schedule, transfer, stop-sale, child-policy and cancellation use cases | Existing catalog implementations; GYG source integration still needed |
| ADMIN-13 | A06 | UC-08 EnableLocalSalesUseCase | Existing interface |
| ADMIN-14 | A07 | UC-09 DisableOrArchiveSalesUseCase | Existing interface |
| ADMIN-15 | A08 | UC-09 DisableOrArchiveSalesUseCase | Existing interface |
| ADMIN-16 | A09 | UC-08 EnableLocalSalesUseCase | Existing interface |
| ADMIN-17 | A10 | UC-09 DisableOrArchiveSalesUseCase | Existing interface |
| ADMIN-18 | A11 | UC-09 DisableOrArchiveSalesUseCase | Existing interface |
| ADMIN-19 | A12 | UC-07 RecordRemoteLinksUseCase | Existing interface |
| ADMIN-20 | A13 | UC-20 RequestRemoteReactivationUseCase | Existing interface; durable operation handling needed |
| ADMIN-21 | A14 | Proposed RequestAdminAvailabilityRefreshUseCase coordinating UC-21.refresh | Missing admin interface; existing system interface |
| ADMIN-22 | A15 | Proposed CreateInventoryPoolUseCase | Conditional; missing interface and pool-definition model |
| ADMIN-23 | A05 | UC-04 ConfigureOptionUseCase | Conditional; existing interface needs revision and pool validation |
| ADMIN-24 | A16 | UC-05 ConfigureInventoryAllotmentUseCase | Conditional; existing interface, pool model/policy needed |
| ADMIN-25 | A17 | UC-22 RecordTicketRedemptionUseCase | Later operational phase; existing interface |

## Shared acceptance criteria

- Only an authorized administrator can execute these actions; the actor is determined from their sign-in.
- Every action is scoped to its selected environment and the selected product, option, pool or booking.
- A conflicting edit produces a clear failure rather than an unnoticed overwrite.
- A failed change leaves the relevant aggregate in its previous state.
- Sold promises remain protected: ordinary edits, disablement and archival do not silently reprice or cancel bookings.
- An accepted action reports its actual outcome, including incomplete draft settings and pending remote work.

## Questions for the next discussions

1. What exact formula turns source NET, transfer, offers, currency conversion and GYG markup into retail?
2. Which source child/group price structures can be represented by each advertised ticket category?
3. Will GYG use dedicated allotments or an authoritative shared-inventory service?
4. Beyond title, description and individually selected media, which other source content fields should be eligible for selective copying, and how should default option labels be generated?
5. How should the product react when a child option becomes invalid, is disabled, is archived or changes its source-derived facts?

Question 5 belongs to the requested product stories. This document does not decide automatic parent
disablement, sibling changes, aggregate events or propagation rules. Those should be discussed explicitly
rather than inferred from an admin story.
