package com.example.demo.getyourguide.internal.domain.product;

import com.example.demo.getyourguide.internal.domain.product.connection.RemoteConnectionState;
import com.example.demo.getyourguide.internal.domain.product.connection.RemoteOptionLink;
import java.util.UUID;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Map;
import java.util.Objects;

/**
 * Entity owned exclusively by GygProduct. One source configuration can expose multiple daily starts.
 * Draft and disabled options are editable; an enabled option is frozen until it is disabled again,
 * and an archived option never changes. The owner records every transition.
 */
public class GygOption {

    private UUID id;

    private SupplierProductId supplierProductId;

    private Translated<String> title;

    private Translated<String> description;

    private OptionState state;

    private long configurationRevision;

    private ExcursionMapping mapping;

    private OptionConfiguration configuration;

    private RemoteOptionLink remoteOption;

    private RemoteConnectionState remoteConnectionState;

    protected GygOption() {
    }
    /** Only the owning product constructs its draft children. */
    static GygOption draft(UUID id, ExcursionMapping mapping, Translated<String> title, Translated<String> description) {
        Objects.requireNonNull(mapping, "Source mapping is required");
        Objects.requireNonNull(mapping.excursionId(), "Source excursion is required");
        Objects.requireNonNull(mapping.attendance(), "Draft attendance is required");
        var option = new GygOption();
        option.id = Objects.requireNonNull(id);
        option.supplierProductId = new SupplierProductId("gyg-" + id);
        option.mapping = mapping;
        option.title = title == null ? new Translated<>(Map.of()) : title;
        option.description = description == null ? new Translated<>(Map.of()) : description;
        ProductContent.validateText(option.title, 300, "option title");
        ProductContent.validateText(option.description, 30000, "option description");
        option.state = OptionState.DRAFT;
        option.remoteConnectionState = RemoteConnectionState.UNLINKED;
        return option;
    }

    /** Called only by the owner. Editorial edits preserve supplier identity, mapping and configuration. */
    boolean editWording(Translated<String> title, Translated<String> description) {
        requireEditable();
        var checked = new ProductContent(title, description, java.util.List.of());
        if (Objects.equals(this.title, checked.title()) && Objects.equals(this.description, checked.description())) return false;
        this.title = checked.title();
        this.description = checked.description();
        return true;
    }

    /** Replaces only scheduling; option identity and all other configuration sections are retained. */
    boolean configureSchedule(com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy schedule) {
        if (!editable() || remoteOption != null || remoteConnectionState != RemoteConnectionState.UNLINKED)
            throw new IllegalStateException("Only unlinked draft or disabled options can have their schedule configured");
        Objects.requireNonNull(schedule, "Schedule policy is required");
        if (configuration != null && Objects.equals(configuration.schedule(), schedule)) return false;
        var c = configuration;
        configuration = c == null ? new OptionConfiguration(null, null, schedule, null, null, null, null, null)
                : new OptionConfiguration(c.attendance(), c.language(), schedule, c.ticketing(), c.pricing(), c.inventory(), c.sourceEligibility(), c.bookingTerms());
        configurationRevision++;
        return true;
    }

    /** Replaces only future pricing preparation, preserving the schedule and all other sections. */
    boolean configurePricing(com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy pricing) {
        if (!editable() || remoteOption != null || remoteConnectionState != RemoteConnectionState.UNLINKED)
            throw new IllegalStateException("Only unlinked draft or disabled options can have their prices configured");
        com.example.demo.getyourguide.internal.domain.product.pricing.PricingValidation.validate(pricing);
        if (configuration != null && Objects.equals(configuration.pricing(), pricing)) return false;
        var c = configuration;
        if (c != null && pricing instanceof com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy.Managed managed) {
            var categories = managed.prices().stream().map(com.example.demo.getyourguide.internal.domain.product.pricing.CategoryRetailPrice::category).collect(java.util.stream.Collectors.toSet());
            if (c.ticketing() instanceof com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy.Individual individual
                    && !categories.equals(individual.categories().stream().map(com.example.demo.getyourguide.internal.domain.product.ticketing.CategoryDefinition::category).collect(java.util.stream.Collectors.toSet())))
                throw new IllegalArgumentException("Managed prices must cover exactly the configured ticket categories");
            if (c.ticketing() instanceof com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy.Group
                    && !categories.equals(java.util.Set.of(com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory.GROUP)))
                throw new IllegalArgumentException("Group ticketing requires a complete GROUP price");
        }
        configuration = c == null ? new OptionConfiguration(null, null, null, null, pricing, null, null, null)
                : new OptionConfiguration(c.attendance(), c.language(), c.schedule(), c.ticketing(), pricing, c.inventory(), c.sourceEligibility(), c.bookingTerms());
        configurationRevision++;
        return true;
    }


    private void requireRulesEditable() {
        if(!editable() || remoteOption!=null || remoteConnectionState!=RemoteConnectionState.UNLINKED)
            throw new IllegalStateException("Only unlinked draft or disabled options can change operating rules");
    }
    /** Configuration and wording change only while sales are off: a draft or a disabled option. */
    private boolean editable() { return state == OptionState.DRAFT || state == OptionState.DISABLED; }
    private void requireEditable() {
        if (!editable()) throw new IllegalStateException("Only draft or disabled options can be edited");
    }

    /** Called only by the owner, which records the transition. */
    void enableSales() {
        if (state == OptionState.ENABLED) throw new IllegalStateException("Option sales are already enabled");
        if (state == OptionState.ARCHIVED) throw new IllegalStateException("Archived options cannot be enabled");
        state = OptionState.ENABLED;
    }
    void disableSales() {
        if (state == OptionState.DISABLED) throw new IllegalStateException("Option sales are already disabled");
        if (state == OptionState.ARCHIVED) throw new IllegalStateException("Archived options cannot change sales state");
        state = OptionState.DISABLED;
    }
    void archive() {
        if (state == OptionState.ARCHIVED) throw new IllegalStateException("Option is already archived");
        state = OptionState.ARCHIVED;
    }
    boolean configureAttendance(com.example.demo.getyourguide.internal.domain.product.attendance.Attendance value) {
        requireRulesEditable();Objects.requireNonNull(value);
        var draft=mapping.attendance();
        if(value instanceof com.example.demo.getyourguide.internal.domain.product.attendance.Attendance.MeetingPoint point) {
            if(draft.kind()!=DraftAttendance.Kind.MEETING_POINT || point.address()==null || point.address().isBlank() || point.address().length()>4000) throw new IllegalArgumentException("A valid source meeting point is required");
        } else if(value instanceof com.example.demo.getyourguide.internal.domain.product.attendance.Attendance.PickupZoneGroup group) {
            var expected=draft.kind()==DraftAttendance.Kind.PICKUP_GROUP ? draft.pickupGroup().areas().stream().map(a->new com.example.demo.getyourguide.internal.domain.product.attendance.Attendance.PickupArea(a.areaId(),a.transferRuleId())).toList()
                : draft.kind()==DraftAttendance.Kind.PICKUP ? java.util.List.of(new com.example.demo.getyourguide.internal.domain.product.attendance.Attendance.PickupArea(draft.areaId(),draft.transferRuleId())) : java.util.List.of();
            if(expected.isEmpty() || !new java.util.HashSet<>(expected).equals(new java.util.HashSet<>(group.areas())) || group.areas().size()!=expected.size()) throw new IllegalArgumentException("Attendance must retain the option's mapped pickup areas");
        }
        var c=configuration;if(c!=null && Objects.equals(c.attendance(),value))return false;
        configuration=c==null?new OptionConfiguration(value,null,null,null,null,null,null,null):new OptionConfiguration(value,c.language(),c.schedule(),c.ticketing(),c.pricing(),c.inventory(),c.sourceEligibility(),c.bookingTerms());configurationRevision++;return true;
    }
    boolean configureTicketing(com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy value) {
        requireRulesEditable();var c=configuration;OptionRulesValidation.ticketing(value,c==null?null:c.pricing());
        if(c!=null && Objects.equals(c.ticketing(),value))return false;
        configuration=c==null?new OptionConfiguration(null,null,null,value,null,null,null,null):new OptionConfiguration(c.attendance(),c.language(),c.schedule(),value,c.pricing(),c.inventory(),c.sourceEligibility(),c.bookingTerms());configurationRevision++;return true;
    }
    boolean configureBookingTerms(com.example.demo.getyourguide.internal.domain.shared.ChannelBookingTerms value) {
        requireRulesEditable();OptionRulesValidation.terms(value);var c=configuration;
        if(c!=null && Objects.equals(c.bookingTerms(),value))return false;
        configuration=c==null?new OptionConfiguration(null,null,null,null,null,null,null,value):new OptionConfiguration(c.attendance(),c.language(),c.schedule(),c.ticketing(),c.pricing(),c.inventory(),c.sourceEligibility(),value);configurationRevision++;return true;
    }

    /** Record a reference without asserting remote connectivity or changing supplier identity. */
    boolean recordRemoteOption(long remoteId, UUID actor, java.time.Instant now) {
        if (remoteId <= 0) throw new IllegalArgumentException("GetYourGuide option ID must be positive");
        if (state == OptionState.ARCHIVED) throw new IllegalStateException("Archived options cannot be linked");
        if (remoteOption != null) {
            if (remoteOption.optionId() == remoteId) return false;
            throw new IllegalStateException("An existing GetYourGuide option reference cannot be retargeted");
        }
        remoteOption = new RemoteOptionLink(remoteId, Objects.requireNonNull(now), Objects.requireNonNull(actor));
        return true;
    }

    /** Structural removal is limited to never-configured, unlinked drafts. */
    void requireUnusedDraft() {
        if (state != OptionState.DRAFT || configuration != null || configurationRevision != 0
                || remoteOption != null || remoteConnectionState != RemoteConnectionState.UNLINKED)
            throw new IllegalStateException("Only unlinked, unconfigured draft options can be removed or split");
    }

    boolean bindInventory(com.example.demo.getyourguide.internal.domain.inventory.InventoryBinding binding) {
        requireEditable();
        var c=configuration;
        if(c!=null && Objects.equals(c.inventory(),binding)) return false;
        if(c!=null && c.inventory()!=null) throw new IllegalStateException("An inventory binding cannot be retargeted");
        configuration=c==null ? new OptionConfiguration(null,null,null,null,null,binding,null,null)
            : new OptionConfiguration(c.attendance(),c.language(),c.schedule(),c.ticketing(),c.pricing(),binding,c.sourceEligibility(),c.bookingTerms());
        configurationRevision++; return true;
    }
    /** Detached persistence state; owned entities are included through their owner. */
    public State snapshot() {
        return new State(id, supplierProductId, title, description, state, configurationRevision, mapping, configuration, remoteOption, remoteConnectionState);
    }

    /** Reconstitutes stored state without running business transitions. */
    public static GygOption restore(State state) {
        GygOption aggregate = new GygOption();
        aggregate.id = state.id();
        aggregate.supplierProductId = state.supplierProductId();
        aggregate.title = state.title();
        aggregate.description = state.description();
        aggregate.state = state.state();
        aggregate.configurationRevision = state.configurationRevision();
        aggregate.mapping = state.mapping();
        aggregate.configuration = state.configuration();
        aggregate.remoteOption = state.remoteOption();
        aggregate.remoteConnectionState = state.remoteConnectionState();
        return aggregate;
    }

    /** Data required to reconstruct the complete owned entity; not a business creation command. */
    public record State(
            UUID id,
            SupplierProductId supplierProductId,
            Translated<String> title,
            Translated<String> description,
            OptionState state,
            long configurationRevision,
            ExcursionMapping mapping,
            OptionConfiguration configuration,
            RemoteOptionLink remoteOption,
            RemoteConnectionState remoteConnectionState) {
    }
}
