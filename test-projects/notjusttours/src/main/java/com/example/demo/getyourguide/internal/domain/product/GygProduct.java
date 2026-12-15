package com.example.demo.getyourguide.internal.domain.product;

import com.example.demo.getyourguide.internal.domain.product.connection.RemoteActivityLink;
import com.example.demo.getyourguide.internal.domain.shared.AuditTrail;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.time.Instant;
import java.util.Objects;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * Aggregate root for a local channel activity listing. Owns its option entities.
 * Local sales intent lives here: draft and disabled products are editable, an enabled product is frozen
 * until disabled, an archived product never changes. Enabling asserts nothing about remote publication.
 */
public class GygProduct {

    private UUID id;

    private long version = -1;

    private ChannelEnvironment environment;

    private ProductContent content;

    private ProductState state;

    private RemoteActivityLink remoteActivity;

    private List<GygOption> options = new ArrayList<>();

    private AuditTrail audit;

    private List<SalesTransition> transitions = new ArrayList<>();

    protected GygProduct() {
    }
    /** Creates an incomplete local draft atomically with its explicitly selected child options. */
    public static GygProduct createDraft(UUID id, ChannelEnvironment environment, ProductContent content,
            List<DraftOption> selectedOptions, UUID actor, Instant now) {
        Objects.requireNonNull(actor, "Administrator is required");
        Objects.requireNonNull(now, "Creation time is required");
        var selected = List.copyOf(selectedOptions);
        validateOptions(selected);
        var product = new GygProduct();
        product.id = Objects.requireNonNull(id);
        product.environment = Objects.requireNonNull(environment);
        product.content = content == null ? ProductContent.empty() : content;
        product.state = ProductState.DRAFT;
        product.audit = new AuditTrail(actor, now, actor, now);
        product.options = new ArrayList<>(selected.stream().map(selection ->
                GygOption.draft(UUID.randomUUID(), selection.mapping(), selection.title(), selection.description())).toList());
        return product;
    }

    /** Explicitly convert an unlinked draft to a private package, or add another package with the same attendance.
     * The application checks inventory history under its resource lock before allowing conversion. */
    public void configurePrivatePackage(UUID optionId, PrivatePackage pack, boolean copy,
            Translated<String> title, UUID poolId, UUID actor, Instant now) {
        requireEditable();
        var original=option(optionId).snapshot();
        if(original.remoteOption()!=null || original.state()!=OptionState.DRAFT)
            throw new IllegalStateException("Only unlinked private drafts can be configured");
        var mapping=new ExcursionMapping(original.mapping().excursionId(),original.mapping().attendance(),pack);
        var c=original.configuration();
        var config=new OptionConfiguration(c==null?null:c.attendance(),c==null?null:c.language(),c==null?null:c.schedule(),
            new com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy.Group(
                new com.example.demo.getyourguide.internal.domain.shared.QuantityRange(1,pack.maximumParticipants()),
                new com.example.demo.getyourguide.internal.domain.shared.QuantityRange(1,1),false),
            c==null?null:c.pricing(),new com.example.demo.getyourguide.internal.domain.inventory.InventoryBinding(poolId,
                com.example.demo.getyourguide.internal.domain.inventory.CapacityUnit.GROUP,
                com.example.demo.getyourguide.internal.domain.inventory.CapacityConsumption.PER_TICKET),
            c==null?null:c.sourceEligibility(),c==null?null:c.bookingTerms());
        if(config.pricing()!=null) OptionRulesValidation.ticketing(config.ticketing(),config.pricing());
        UUID id=copy?UUID.randomUUID():original.id();
        var replacement=GygOption.restore(new GygOption.State(id,copy?new SupplierProductId("gyg-"+id):original.supplierProductId(),
            title==null?original.title():title,original.description(),OptionState.DRAFT,original.configurationRevision()+1,
            mapping,config,null,com.example.demo.getyourguide.internal.domain.product.connection.RemoteConnectionState.UNLINKED));
        var proposed=new ArrayList<>(options);
        if(!copy) proposed.removeIf(o->o.snapshot().id().equals(optionId));
        proposed.add(replacement);
        validateOptions(proposed.stream().map(o->new DraftOption(o.snapshot().mapping(),o.snapshot().title(),o.snapshot().description())).toList());
        options=proposed;touch(actor,now);
    }

    private static void validateOptions(List<DraftOption> selected) {
        if (selected.size() > 100) throw new IllegalArgumentException("At most 100 options may be created at once");
        if (selected.stream().map(DraftOption::mapping).distinct().count() != selected.size())
            throw new IllegalArgumentException("An excursion/attendance combination may only be selected once");
        // Attendance membership is the identity here; changing price policy must not duplicate an area.
        var attendanceKeys = new java.util.HashSet<String>();
        for (var selection : selected) {
            var mapping = Objects.requireNonNull(selection.mapping());
            var attendance = Objects.requireNonNull(mapping.attendance());
            var areas = attendance.pickupGroup() != null
                    ? attendance.pickupGroup().areas().stream().map(PickupGroup.Area::areaId).toList()
                    : attendance.areaId() != null ? List.of(attendance.areaId()) : List.<UUID>of();
            var keys = areas.isEmpty() ? List.of(mapping.excursionId() + ":meeting:" + mapping.privatePackage())
                    : areas.stream().map(area -> mapping.excursionId() + ":" + area + ":" + mapping.privatePackage()).toList();
            for (var key : keys) if (!attendanceKeys.add(key))
                throw new IllegalArgumentException("An excursion pickup area or meeting point may only be selected once");
        }
    }

    /** Replaces only the channel's editorial snapshot. An identical edit is a no-op. */
    public boolean editContent(ProductContent replacement, UUID actor, Instant now) {
        requireEditable();
        Objects.requireNonNull(replacement);
        if (Objects.equals(content, replacement)) return false;
        touch(actor, now);
        content = replacement;
        return true;
    }

    /** Adds one validated source selection without changing existing child identities. */
    public void addDraftOption(DraftOption selection, UUID actor, Instant now) {
        requireEditable();
        var selections = selections();
        selections.add(Objects.requireNonNull(selection));
        validateOptions(selections);
        var option = GygOption.draft(UUID.randomUUID(), selection.mapping(), selection.title(), selection.description());
        touch(actor, now);
        options.add(option);
    }

    /** Changes a child's wording through its owner; other children and source facts remain intact. */
    public boolean editOptionWording(UUID optionId, Translated<String> title, Translated<String> description, UUID actor, Instant now) {
        requireNotArchived();
        Objects.requireNonNull(actor); Objects.requireNonNull(now);
        if (!option(optionId).editWording(title, description)) return false;
        touch(actor, now);
        return true;
    }

    /** A schedule change is owned and audited by the product; several starts keep one option identity. */
    public boolean configureOptionSchedule(UUID optionId,
            com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy schedule, UUID actor, Instant now) {
        requireNotArchived();
        Objects.requireNonNull(actor); Objects.requireNonNull(now);
        if (!option(optionId).configureSchedule(schedule)) return false;
        touch(actor, now);
        return true;
    }

    /** Pricing revisions stay within the owning draft and retain option identity. */
    public boolean configureOptionPricing(UUID optionId,
            com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy pricing, UUID actor, Instant now) {
        requireNotArchived();
        Objects.requireNonNull(actor); Objects.requireNonNull(now);
        if (!option(optionId).configurePricing(pricing)) return false;
        touch(actor, now);
        return true;
    }

    /** Shared inventory is referenced, never copied into an option or parent product. */
    public boolean bindOptionInventory(UUID optionId, com.example.demo.getyourguide.internal.domain.inventory.InventoryBinding binding,
                                       UUID actor, Instant now) {
        requireNotArchived();
        if(!option(optionId).bindInventory(binding)) return false;
        touch(actor,now); return true;
    }

    public boolean configureOptionAttendance(UUID optionId,com.example.demo.getyourguide.internal.domain.product.attendance.Attendance value,UUID actor,Instant now) {
        requireNotArchived();Objects.requireNonNull(actor);Objects.requireNonNull(now);
        if(!option(optionId).configureAttendance(value))return false;touch(actor,now);return true;
    }

    public boolean configureOptionTicketing(UUID optionId,com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy value,UUID actor,Instant now) {
        requireNotArchived();Objects.requireNonNull(actor);Objects.requireNonNull(now);
        if(!option(optionId).configureTicketing(value))return false;touch(actor,now);return true;
    }

    public boolean configureOptionBookingTerms(UUID optionId,com.example.demo.getyourguide.internal.domain.shared.ChannelBookingTerms value,UUID actor,Instant now) {
        requireNotArchived();Objects.requireNonNull(actor);Objects.requireNonNull(now);
        if(!option(optionId).configureBookingTerms(value))return false;touch(actor,now);return true;
    }

    public void removeDraftOption(UUID optionId, UUID actor, Instant now) {
        requireEditable();
        var option = option(optionId);
        option.requireUnusedDraft();
        touch(actor, now);
        options.remove(option);
    }

    /** Atomically replaces a draft group with one fresh option per original area, preserving its descriptions. */
    public void splitDraftOption(UUID optionId, List<DraftOption> replacements, UUID actor, Instant now) {
        requireEditable();
        var original = option(optionId);
        original.requireUnusedDraft();
        var saved = original.snapshot();
        var attendance = saved.mapping() == null ? null : saved.mapping().attendance();
        if (attendance == null || attendance.pickupGroup() == null)
            throw new IllegalArgumentException("Select a grouped pickup option to split");
        var expectedAreas = attendance.pickupGroup().areas().stream().map(PickupGroup.Area::areaId).collect(java.util.stream.Collectors.toSet());
        if (replacements.size() != expectedAreas.size() || replacements.stream().anyMatch(replacement ->
                !Objects.equals(replacement.mapping().excursionId(), saved.mapping().excursionId())
                || replacement.mapping().attendance().kind() != DraftAttendance.Kind.PICKUP)
                || !replacements.stream().map(replacement -> replacement.mapping().attendance().areaId())
                    .collect(java.util.stream.Collectors.toSet()).equals(expectedAreas))
            throw new IllegalArgumentException("Split options must cover exactly the original pickup areas");
        var kept = selections();
        kept.remove(options.indexOf(original));
        kept.addAll(replacements);
        validateOptions(kept);
        var children = replacements.stream().map(replacement -> GygOption.draft(UUID.randomUUID(), replacement.mapping(),
                replacement.title(), saved.description())).toList();
        int position = options.indexOf(original);
        touch(actor, now);
        options.remove(position);
        options.addAll(position, children);
    }

    private List<DraftOption> selections() {
        return new ArrayList<>(options.stream().map(GygOption::snapshot)
                .map(option -> new DraftOption(option.mapping(), option.title(), option.description())).toList());
    }

    private GygOption option(UUID optionId) {
        return options.stream().filter(option -> option.snapshot().id().equals(optionId)).findFirst()
                .orElseThrow(() -> new java.util.NoSuchElementException("Option not found in this product"));
    }

    /** Product structure and content change only while sales are off: a draft or a disabled product. */
    private void requireEditable() {
        if (state != ProductState.DRAFT && state != ProductState.DISABLED)
            throw new IllegalStateException("Only draft or disabled products can be edited");
    }

    /** Option sections follow the option's own state, as long as the owner is not archived. */
    private void requireNotArchived() {
        if (state == ProductState.ARCHIVED) throw new IllegalStateException("Archived products cannot be changed");
    }

    /** Local intent only. Requires at least one enabled option; readiness of that option is the application's check. */
    public void enableSales(UUID actor, Instant now) {
        if (state == ProductState.ENABLED) throw new IllegalStateException("Product sales are already enabled");
        if (state == ProductState.ARCHIVED) throw new IllegalStateException("Archived products cannot be enabled");
        if (options.stream().noneMatch(option -> option.snapshot().state() == OptionState.ENABLED))
            throw new IllegalStateException("Enable at least one option before enabling the product");
        touch(actor, now);
        state = ProductState.ENABLED;
        transitions.add(new SalesTransition(null, SalesTransition.Operation.ENABLE, null, actor, now));
    }

    /** Gates new sales of every option without touching their own intent, holds or bookings. */
    public void disableSales(String reason, UUID actor, Instant now) {
        var why = reason(reason);
        if (state == ProductState.DISABLED) throw new IllegalStateException("Product sales are already disabled");
        if (state == ProductState.ARCHIVED) throw new IllegalStateException("Archived products cannot change sales state");
        touch(actor, now);
        state = ProductState.DISABLED;
        transitions.add(new SalesTransition(null, SalesTransition.Operation.DISABLE, why, actor, now));
    }

    /** Terminal: history and bookings stay, nothing can be edited or enabled again. */
    public void archive(String reason, UUID actor, Instant now) {
        var why = reason(reason);
        if (state == ProductState.ARCHIVED) throw new IllegalStateException("Product is already archived");
        touch(actor, now);
        state = ProductState.ARCHIVED;
        transitions.add(new SalesTransition(null, SalesTransition.Operation.ARCHIVE, why, actor, now));
    }

    /** An option may be enabled while the product is still a draft; effective sales need both enabled. */
    public void enableOptionSales(UUID optionId, UUID actor, Instant now) {
        requireNotArchived();
        var option = option(optionId);
        Objects.requireNonNull(actor, "Administrator is required");
        Objects.requireNonNull(now, "Transition time is required");
        option.enableSales();
        touch(actor, now);
        transitions.add(new SalesTransition(option.snapshot().id(), SalesTransition.Operation.ENABLE, null, actor, now));
    }

    public void disableOptionSales(UUID optionId, String reason, UUID actor, Instant now) {
        requireNotArchived();
        var why = reason(reason);
        var option = option(optionId);
        Objects.requireNonNull(actor, "Administrator is required");
        Objects.requireNonNull(now, "Transition time is required");
        option.disableSales();
        touch(actor, now);
        transitions.add(new SalesTransition(option.snapshot().id(), SalesTransition.Operation.DISABLE, why, actor, now));
    }

    public void archiveOption(UUID optionId, String reason, UUID actor, Instant now) {
        requireNotArchived();
        var why = reason(reason);
        var option = option(optionId);
        Objects.requireNonNull(actor, "Administrator is required");
        Objects.requireNonNull(now, "Transition time is required");
        option.archive();
        touch(actor, now);
        transitions.add(new SalesTransition(option.snapshot().id(), SalesTransition.Operation.ARCHIVE, why, actor, now));
    }

    private static String reason(String value) {
        var trimmed = value == null ? "" : value.strip();
        if (trimmed.isEmpty() || trimmed.length() > 500) throw new IllegalArgumentException("A reason of 1–500 characters is required");
        return trimmed;
    }

    /** Append-only local lifecycle history, newest last. */
    public List<SalesTransition> transitions() {
        return List.copyOf(transitions);
    }

    /** Administrative references do not publish, enable or verify a remote connection. */
    public boolean recordRemoteActivity(long remoteId, UUID actor, Instant now) {
        requireNotArchived();
        if (remoteId <= 0) throw new IllegalArgumentException("GetYourGuide activity ID must be positive");
        if (remoteActivity != null) {
            if (remoteActivity.activityId() == remoteId) return false;
            throw new IllegalStateException("An existing GetYourGuide activity reference cannot be retargeted");
        }
        touch(actor, now);
        remoteActivity = new RemoteActivityLink(remoteId, now, actor);
        return true;
    }

    public boolean recordRemoteOption(UUID optionId, long remoteId, UUID actor, Instant now) {
        requireNotArchived();
        Objects.requireNonNull(actor, "Administrator is required");
        Objects.requireNonNull(now, "Edit time is required");
        if (options.stream().map(GygOption::snapshot).anyMatch(o -> !o.id().equals(optionId)
                && o.remoteOption() != null && o.remoteOption().optionId() == remoteId))
            throw new IllegalArgumentException("GetYourGuide option ID already belongs to another local option");
        boolean changed = option(optionId).recordRemoteOption(remoteId, actor, now);
        if (changed) touch(actor, now);
        return changed;
    }

    private void touch(UUID actor, Instant now) {
        Objects.requireNonNull(actor, "Administrator is required");
        Objects.requireNonNull(now, "Edit time is required");
        audit = new AuditTrail(audit == null ? actor : audit.createdBy(), audit == null ? now : audit.createdAt(), actor, now);
    }

    /** Source facts must already have been checked by the application through its source port. */
    public record DraftOption(ExcursionMapping mapping, Translated<String> title, Translated<String> description) {}

    /** Detached persistence state; owned entities are included through their owner. */
    public State snapshot() {
        return new State(id, environment, content, state, remoteActivity, options.stream().map(GygOption::snapshot).toList(), audit, transitions);
    }

    /** Reconstitutes stored state without running business transitions. Version -1 denotes an unsaved aggregate. */
    public static GygProduct restore(State state, long version) {
        if (version < -1) throw new IllegalArgumentException("Version must be -1 or nonnegative");
        GygProduct aggregate = new GygProduct();
        aggregate.id = state.id();
        aggregate.environment = state.environment();
        aggregate.content = state.content();
        aggregate.state = state.state();
        aggregate.remoteActivity = state.remoteActivity();
        aggregate.options = new ArrayList<>(state.options().stream().map(GygOption::restore).toList());
        aggregate.audit = state.audit();
        aggregate.transitions = new ArrayList<>(state.transitions());
        aggregate.version = version;
        return aggregate;
    }

    /** Persistence version; use the instance returned by repository.save for subsequent writes. */
    public long version() {
        return version;
    }

    /** Data required to reconstruct the complete aggregate; not a business creation command. */
    public record State(
            UUID id,
            ChannelEnvironment environment,
            ProductContent content,
            ProductState state,
            RemoteActivityLink remoteActivity,
            List<GygOption.State> options,
            AuditTrail audit,
            List<SalesTransition> transitions) {
        public State {
            options = List.copyOf(options);
            transitions = transitions == null ? List.of() : List.copyOf(transitions); // snapshots before the lifecycle carry none
        }
    }
}
