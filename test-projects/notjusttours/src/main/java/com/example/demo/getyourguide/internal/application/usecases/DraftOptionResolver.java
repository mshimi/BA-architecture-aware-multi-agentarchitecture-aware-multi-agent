package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.ProductSourceGateway;
import com.example.demo.getyourguide.internal.application.usecases.ProductCreation.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import java.util.*;

/** Shared authoritative attendance resolution for creation and later draft additions/splits. */
final class DraftOptionResolver {
    private final ProductSourceGateway sources;
    DraftOptionResolver(ProductSourceGateway sources) { this.sources = sources; }
    List<GygProduct.DraftOption> resolve(List<OptionInput> inputs) {
        if (inputs == null || inputs.isEmpty() || inputs.size() > 100)
            throw new IllegalArgumentException("Select 1–100 options");
        var loaded = new HashMap<UUID, ProductSourceGateway.Source>();
        var options = new ArrayList<GygProduct.DraftOption>();
        for (int i = 0; i < inputs.size(); i++) {
            var input = inputs.get(i);
            var source = source(input.excursionId(), loaded);
            DraftAttendance attendance;
            if (input.pickupGroup() != null) {
                String field = "options[" + i + "].pickupGroup";
                require(input.areaId() == null, field, "Choose either single-area pickup or a pickup group");
                require(source.pickupAvailable(), field, "This excursion does not offer pickup");
                var selection = input.pickupGroup();
                require(selection.areaIds().size() >= 2 && selection.areaIds().size() <= 100,
                        field, "Select 2–100 pickup areas");
                require(selection.areaIds().stream().distinct().count() == selection.areaIds().size(),
                        field, "Select each pickup area only once");
                try {
                    var members = selection.areaIds().stream().map(areaId -> {
                        var transfer = source.transfers().stream().filter(t -> areaId.equals(t.areaId())).findFirst()
                                .orElseThrow(() -> new ProductCreationRejected(FailureKind.INVALID_INPUT, field,
                                        "Selected pickup area no longer belongs to the source excursion"));
                        return new PickupGroup.Area(transfer.areaId(), transfer.ruleId(), transfer.cityId(),
                                transfer.currency(), transfer.amount(), transfer.earliestMinutes(), transfer.latestMinutes());
                    }).toList();
                    attendance = new DraftAttendance(DraftAttendance.Kind.PICKUP_GROUP, null, null,
                            PickupGroup.from(selection.pricingPolicy(), members));
                } catch (IllegalArgumentException invalid) {
                    throw new ProductCreationRejected(FailureKind.INVALID_INPUT, field, invalid.getMessage());
                }
            } else if (input.areaId() == null) {
                require(!source.pickupRequired(), "options[" + i + "].areaId", "This excursion requires pickup");
                require(source.meetingPointAddress() != null && !source.meetingPointAddress().isBlank(),
                        "options[" + i + "].areaId", "The source has no meeting point address");
                attendance = new DraftAttendance(DraftAttendance.Kind.MEETING_POINT, null, null);
            } else {
                require(source.pickupAvailable(), "options[" + i + "].areaId", "This excursion does not offer pickup");
                var transfer = source.transfers().stream().filter(t -> input.areaId().equals(t.areaId())).findFirst()
                        .orElseThrow(() -> new ProductCreationRejected(FailureKind.INVALID_INPUT, "options.areaId",
                                "Selected pickup area no longer belongs to the source excursion"));
                attendance = new DraftAttendance(DraftAttendance.Kind.PICKUP, transfer.areaId(), transfer.ruleId());
            }
            options.add(new GygProduct.DraftOption(new ExcursionMapping(source.id(), attendance).withDestination(destination(source)), input.title(), input.description()));
        }
        return options;
    }
    /** A source without a resolvable city leaves the destination empty; the supplier adapter has a configured fallback. */
    private static Destination destination(ProductSourceGateway.Source source) {
        if (source.destinationCity() == null || source.destinationCity().isBlank() || source.destinationCountry() == null
                || !source.destinationCountry().matches("[A-Za-z]{3}")) return null;
        return new Destination(source.destinationCity(), source.destinationCountry());
    }
    private ProductSourceGateway.Source source(UUID id, Map<UUID, ProductSourceGateway.Source> loaded) {
        require(id != null, "excursionId", "A source excursion is required");
        return loaded.computeIfAbsent(id, key -> sources.find(key).orElseThrow(() ->
                new ProductCreationRejected(FailureKind.NOT_FOUND, "excursionId", "The source excursion no longer exists")));
    }

    private static void require(boolean condition, String field, String message) {
        if (!condition) throw new ProductCreationRejected(FailureKind.INVALID_INPUT, field, message);
    }

}
