package com.example.demo.catalog.internal.application;

import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder.AreaTransferInput;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.catalog.internal.external.GeographyGateway;
import com.example.demo.catalog.internal.external.SupplierGateway;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Validates that the external entities an excursion references — its owning supplier, its city, its transfer
 * areas and its {@code excursionref} classification (categories / tags / info-items / review-points / booking
 * fields) — each <em>exist</em> and are <em>active</em>, reading the owning modules through the catalog's
 * anti-corruption gateways ({@link SupplierGateway}, {@link GeographyGateway}, {@link ExcursionRefGateway}). A
 * missing or inactive reference fails with an {@link ExcursionException} ({@code InvalidSupplier} for the supplier,
 * {@code InvalidReference} for the rest), which the calling use case surfaces as a {@code Result.failure}.
 *
 * <p>Application-layer collaborator: the gateways confine the foreign read ports, so no infrastructure adapter
 * is needed. The methods are granular and reusable — register validates everything; a later edit use case
 * validates only the slice it touches (e.g. {@link #validateAreaTransfers} or {@link #validateClassification}).
 * A {@code null} collection or id is skipped (nothing to check); the supplier is always required.
 */
@Component
public class ExcursionReferenceValidator {

    private final SupplierGateway suppliers;
    private final GeographyGateway geography;
    private final ExcursionRefGateway excursionRefs;

    ExcursionReferenceValidator(SupplierGateway suppliers, GeographyGateway geography, ExcursionRefGateway excursionRefs) {
        this.suppliers = suppliers;
        this.geography = geography;
        this.excursionRefs = excursionRefs;
    }

    /** The supplier must exist, be active and offer excursions; else {@link ExcursionException.InvalidSupplier}. */
    public void validateSupplier(UUID supplierId) {
        if (supplierId == null) {
            throw new ExcursionException.InvalidSupplier("supplierId is required");
        }
        if (!suppliers.isActiveExcursionSupplier(supplierId)) {
            throw new ExcursionException.InvalidSupplier(
                    "supplier " + supplierId + " is not an active provider of excursions");
        }
    }

    /** The city (when set) must exist and be active. */
    public void validateCity(UUID cityId) {
        if (cityId != null) {
            requireActive("city", cityId, geography.cityActive(cityId));
        }
    }

    /** Every area id must exist and be active — the core check reused by register and transfer edits. */
    public void validateAreas(Collection<UUID> areaIds) {
        if (areaIds != null) {
            areaIds.forEach(areaId -> requireActive("transfer area", areaId, geography.areaActive(areaId)));
        }
    }

    /** Convenience over {@link #validateAreas} for register's transfer inputs. */
    public void validateAreaTransfers(List<AreaTransferInput> transferAreas) {
        if (transferAreas != null) {
            validateAreas(transferAreas.stream().map(AreaTransferInput::areaId).toList());
        }
    }

    /** Every category id must exist and be active. */
    public void validateCategories(Set<UUID> categoryIds) {
        if (categoryIds != null) {
            categoryIds.forEach(id -> requireActive("category", id, excursionRefs.categoryActive(id)));
        }
    }

    /** Every tag id must exist and be active. */
    public void validateTags(Set<UUID> tagIds) {
        if (tagIds != null) {
            tagIds.forEach(id -> requireActive("tag", id, excursionRefs.tagActive(id)));
        }
    }

    /** Every info-item id must exist and be active. */
    public void validateInfoItems(Set<UUID> infoItemIds) {
        if (infoItemIds != null) {
            infoItemIds.forEach(id -> requireActive("info item", id, excursionRefs.infoItemActive(id)));
        }
    }

    /** Every review-point id must exist and be active. */
    public void validateReviewPoints(Set<UUID> reviewPointIds) {
        if (reviewPointIds != null) {
            reviewPointIds.forEach(id -> requireActive("review point", id, excursionRefs.reviewPointActive(id)));
        }
    }

    /** Every referenced booking-field must exist and be active. */
    public void validateBookingFields(List<BookingFieldAssignment> bookingFields) {
        if (bookingFields != null) {
            bookingFields.forEach(assignment -> requireActive("booking field", assignment.bookingFieldId(),
                    excursionRefs.bookingFieldActive(assignment.bookingFieldId())));
        }
    }

    /** Every referenced {@code excursionref} id (across all kinds) must exist and be active. */
    public void validateClassification(
            Set<UUID> categoryIds,
            Set<UUID> tagIds,
            Set<UUID> infoItemIds,
            Set<UUID> reviewPointIds,
            List<BookingFieldAssignment> bookingFields) {
        validateCategories(categoryIds);
        validateTags(tagIds);
        validateInfoItems(infoItemIds);
        validateReviewPoints(reviewPointIds);
        validateBookingFields(bookingFields);
    }

    /** {@code active} is empty when the entity is unknown, present-but-false when it exists yet is inactive. */
    private static void requireActive(String kind, UUID id, Optional<Boolean> active) {
        activeIssue(kind, id, active).ifPresent(message -> {
            throw new ExcursionException.InvalidReference(message);
        });
    }

    // ── Non-throwing collection (for the publish-readiness report) ───────────────────────────────────

    /**
     * Gather — <em>without</em> throwing — every reference on an excursion (as read into {@code row}) that no
     * longer exists or is not active: the owning supplier, its city, its transfer areas and its whole
     * {@code excursionref} classification. Returns one human-readable message per bad reference (empty ⇒ all
     * references are valid). The publish-readiness use cases use this to list issues alongside the structural
     * checklist; the throwing {@code validate…} methods above remain the gate for register / edit.
     */
    public List<String> findInactiveReferences(ExcursionRow row) {
        List<String> issues = new ArrayList<>();
        if (row.supplierId() == null) {
            issues.add("supplierId is required");
        } else if (!suppliers.isActiveExcursionSupplier(row.supplierId())) {
            issues.add("supplier " + row.supplierId() + " is not an active provider of excursions");
        }
        if (row.cityId() != null) {
            addIssue(issues, "city", row.cityId(), geography.cityActive(row.cityId()));
        }
        row.areaTransfers().forEach(t -> addIssue(issues, "transfer area", t.areaId(), geography.areaActive(t.areaId())));
        row.categoryIds().forEach(id -> addIssue(issues, "category", id, excursionRefs.categoryActive(id)));
        row.tagIds().forEach(id -> addIssue(issues, "tag", id, excursionRefs.tagActive(id)));
        row.infoItemIds().forEach(id -> addIssue(issues, "info item", id, excursionRefs.infoItemActive(id)));
        row.reviewPointIds().forEach(id -> addIssue(issues, "review point", id, excursionRefs.reviewPointActive(id)));
        row.bookingFields().forEach(bf ->
                addIssue(issues, "booking field", bf.bookingFieldId(), excursionRefs.bookingFieldActive(bf.bookingFieldId())));
        return issues;
    }

    private static void addIssue(List<String> issues, String kind, UUID id, Optional<Boolean> active) {
        activeIssue(kind, id, active).ifPresent(issues::add);
    }

    /** The "does not exist" / "is not active" message for a reference, or empty when it is present and active. */
    private static Optional<String> activeIssue(String kind, UUID id, Optional<Boolean> active) {
        if (active.isEmpty()) {
            return Optional.of(kind + " " + id + " does not exist");
        }
        if (!active.get()) {
            return Optional.of(kind + " " + id + " is not active");
        }
        return Optional.empty();
    }
}
