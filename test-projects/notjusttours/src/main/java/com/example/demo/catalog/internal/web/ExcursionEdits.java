package com.example.demo.catalog.internal.web;

import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.Duration;
import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder.AreaTransferInput;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationTier;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.web.inputs.BookingFieldInput;
import com.example.demo.catalog.internal.web.inputs.ChildAdmissionInput;
import com.example.demo.catalog.internal.web.inputs.DurationInput;
import com.example.demo.catalog.internal.web.inputs.PaxRangeInput;
import com.example.demo.catalog.internal.web.inputs.TransferAreaInput;
import com.example.demo.shared.domain.Result;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.ResponseEntity;

/**
 * Shared helpers for the excursion edit controllers: a {@code Result → 204/throw} mapper, and the web-input →
 * domain-VO conversions (the same shapes {@code RegisterExcursionRequest} builds — {@code sortOrder} is left 0
 * for the domain to derive, except booking fields which use the list index).
 */
public final class ExcursionEdits {

    private ExcursionEdits() {
    }

    /** 204 on success; on failure re-throw the domain exception for {@link ExcursionExceptionAdvice} to map. */
    public static ResponseEntity<Void> noContent(Result<Void, ExcursionException> result) {
        return switch (result) {
            case Result.Success<Void, ExcursionException> ignored -> ResponseEntity.noContent().build();
            case Result.Failure<Void, ExcursionException> failure -> throw failure.error();
        };
    }

    /** The success value, or re-throw the domain exception for {@link ExcursionExceptionAdvice} to map. */
    public static <T> T orThrow(Result<T, ExcursionException> result) {
        return switch (result) {
            case Result.Success<T, ExcursionException> success -> success.value();
            case Result.Failure<T, ExcursionException> failure -> throw failure.error();
        };
    }

    public static PickupTimeWindow pickupWindow(TransferAreaInput area) {
        return PickupTimeWindow.of(area.earliestMinutes, area.latestMinutes);
    }

    public static List<AreaTransferInput> toAreaTransfers(List<TransferAreaInput> areas) {
        return areas == null ? List.of()
                : areas.stream().map(a -> new AreaTransferInput(a.areaId, a.amount, pickupWindow(a))).toList();
    }

    public static CancellationPolicy toCancellationPolicy(com.example.demo.catalog.internal.web.inputs.CancellationPolicy input) {
        List<CancellationTier> tiers = input.tiers == null ? List.of()
                : input.tiers.stream()
                        .map(t -> new CancellationTier(t.hoursBeforeDeparture, t.refundPercent, 0))
                        .toList();
        return CancellationPolicy.create(input.name, input.notes, tiers);
    }

    public static ChildrenPolicy toChildrenPolicy(com.example.demo.catalog.internal.web.inputs.ChildrenPolicy input) {
        List<ChildAgeBand> bands = input.bands == null ? List.of()
                : input.bands.stream()
                        .map(b -> new ChildAgeBand(b.label, b.ageFrom, b.ageTo, b.percentage, 0))
                        .toList();
        return ChildrenPolicy.create(input.name, input.usage, bands);
    }

    public static List<ChildrenPolicy> toChildrenPolicies(List<com.example.demo.catalog.internal.web.inputs.ChildrenPolicy> inputs) {
        return inputs == null ? List.of() : inputs.stream().map(ExcursionEdits::toChildrenPolicy).toList();
    }

    public static List<BookingFieldAssignment> toBookingFields(List<BookingFieldInput> fields) {
        if (fields == null) {
            return List.of();
        }
        List<BookingFieldAssignment> assignments = new ArrayList<>(fields.size());
        for (int i = 0; i < fields.size(); i++) {
            BookingFieldInput field = fields.get(i);
            assignments.add(new BookingFieldAssignment(field.bookingFieldId, field.required, field.scope, i));
        }
        return assignments;
    }

    public static PaxRange toPaxRange(PaxRangeInput input) {
        return new PaxRange(input.minPax == null ? 1 : input.minPax, input.maxPax);
    }

    public static Duration toDuration(DurationInput input) {
        return new Duration(input.minutes);
    }

    public static ChildAdmission toChildAdmission(ChildAdmissionInput input) {
        return new ChildAdmission(input.childrenAllowed, input.minAge);
    }
}
