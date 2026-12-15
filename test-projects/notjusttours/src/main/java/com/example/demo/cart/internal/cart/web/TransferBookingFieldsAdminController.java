package com.example.demo.cart.internal.cart.web;

import com.example.demo.cart.internal.cart.application.TransferBookingFieldsConfigUseCase;
import com.example.demo.cart.internal.cart.domain.TransferBookingFieldsConfig;
import com.example.demo.cart.internal.external.ExcursionRefGateway;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for the global transfer booking-field set ({@code /api/admin/transfer-booking-fields}; ROLE_ADMIN). The
 * <em>general</em> fields collected on every transfer are reusable {@code excursionref} booking fields assigned here
 * (pick them from {@code /api/admin/booking-fields}); each assignment carries a transfer-wide {@code required} flag and
 * a display {@code sortOrder}. The scope is always per-booking (main traveller). The built-in per-leg airport/hotel
 * logistics fields are <strong>not</strong> configured here — they are generated automatically from each leg's place
 * type.
 *
 * <p>{@code GET} returns the current assignments with each field resolved for display (label / type); a since-deleted
 * field is still listed but marked {@code resolved = false}. {@code PUT} replaces the whole set.
 */
@RestController
@RequestMapping("/api/admin/transfer-booking-fields")
class TransferBookingFieldsAdminController {

    private final TransferBookingFieldsConfigUseCase configs;
    private final ExcursionRefGateway excursionRef;

    TransferBookingFieldsAdminController(TransferBookingFieldsConfigUseCase configs, ExcursionRefGateway excursionRef) {
        this.configs = configs;
        this.excursionRef = excursionRef;
    }

    /** The current global set, in display order, each assignment resolved against the reference field definition. */
    @GetMapping
    ConfigResponse get() {
        return toResponse(configs.active());
    }

    /** Replace the whole global set with {@code request.assignments()} (order + required as given). */
    @PutMapping
    ConfigResponse set(@Valid @RequestBody SetRequest request) {
        List<TransferBookingFieldsConfig.Assignment> assignments = request.assignments().stream()
                .map(a -> new TransferBookingFieldsConfig.Assignment(a.bookingFieldId(), a.required(),
                        a.sortOrder() == null ? 0 : a.sortOrder()))
                .toList();
        return toResponse(configs.replace(assignments));
    }

    private ConfigResponse toResponse(TransferBookingFieldsConfig config) {
        List<AssignmentResponse> assignments = config.assignments().stream()
                .sorted(Comparator.comparingInt(TransferBookingFieldsConfig.Assignment::sortOrder))
                .map(this::toAssignment)
                .toList();
        return new ConfigResponse(assignments);
    }

    private AssignmentResponse toAssignment(TransferBookingFieldsConfig.Assignment assignment) {
        Optional<ExcursionRefGateway.FieldDefInfo> def = excursionRef.bookingField(assignment.bookingFieldId());
        return new AssignmentResponse(
                assignment.bookingFieldId(),
                def.map(ExcursionRefGateway.FieldDefInfo::code).orElse(null),
                def.map(ExcursionRefGateway.FieldDefInfo::label).orElse(null),
                def.map(d -> d.type() == null ? null : d.type().name()).orElse(null),
                assignment.required(),
                assignment.sortOrder(),
                def.isPresent());
    }

    /** The current global set: the assigned fields in display order. */
    record ConfigResponse(List<AssignmentResponse> assignments) {
    }

    /** One assigned field resolved for the admin UI; {@code resolved = false} when the definition no longer exists. */
    record AssignmentResponse(UUID bookingFieldId, String code, Translated<String> label, String type,
            boolean required, int sortOrder, boolean resolved) {
    }

    /** Replace the whole set. Each entry references a reusable excursionref booking field by id. */
    record SetRequest(@NotNull @Valid List<AssignmentInput> assignments) {

        SetRequest {
            assignments = assignments == null ? List.of() : List.copyOf(assignments);
        }
    }

    /** One field to assign: its excursionref id, whether required on every transfer, and its display order. */
    record AssignmentInput(@NotNull UUID bookingFieldId, boolean required, Integer sortOrder) {
    }
}
