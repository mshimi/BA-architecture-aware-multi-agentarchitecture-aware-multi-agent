package com.example.demo.catalog.internal.web.supplier;

import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetBookingFieldAmendmentUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetBookingFieldsUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetCategoriesUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetInfoItemsUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetReviewPointsUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetTagsUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.BookingFieldAmendmentRequest;
import com.example.demo.catalog.internal.web.inputs.BookingFieldsRequest;
import com.example.demo.catalog.internal.web.inputs.IdSetRequest;
import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Supplier API for editing the excursionref classification of the caller's own excursion
 * ({@code /api/supplier/excursions/{id}/classification}; ROLE_SUPPLIER). Scoped to {@link CurrentSupplier}: the
 * use case's ownership guard rejects a foreign excursion with {@code 404}.
 */
@RestController
@RequestMapping("/api/supplier/excursions/{id}/classification")
class ExcursionClassificationSupplierController {

    private final SetCategoriesUseCase setCategories;
    private final SetTagsUseCase setTags;
    private final SetInfoItemsUseCase setInfoItems;
    private final SetReviewPointsUseCase setReviewPoints;
    private final SetBookingFieldsUseCase setBookingFields;
    private final SetBookingFieldAmendmentUseCase setBookingFieldAmendment;

    ExcursionClassificationSupplierController(
            SetCategoriesUseCase setCategories, SetTagsUseCase setTags, SetInfoItemsUseCase setInfoItems,
            SetReviewPointsUseCase setReviewPoints, SetBookingFieldsUseCase setBookingFields,
            SetBookingFieldAmendmentUseCase setBookingFieldAmendment) {
        this.setCategories = setCategories;
        this.setTags = setTags;
        this.setInfoItems = setInfoItems;
        this.setReviewPoints = setReviewPoints;
        this.setBookingFields = setBookingFields;
        this.setBookingFieldAmendment = setBookingFieldAmendment;
    }

    @PatchMapping("/categories")
    ResponseEntity<Void> categories(
            @PathVariable UUID id, @Valid @RequestBody IdSetRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setCategories.execute(
                new SetCategoriesUseCase.Command(id, supplier.supplierId(), request.ids())));
    }

    @PatchMapping("/tags")
    ResponseEntity<Void> tags(
            @PathVariable UUID id, @Valid @RequestBody IdSetRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setTags.execute(
                new SetTagsUseCase.Command(id, supplier.supplierId(), request.ids())));
    }

    @PatchMapping("/info-items")
    ResponseEntity<Void> infoItems(
            @PathVariable UUID id, @Valid @RequestBody IdSetRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setInfoItems.execute(
                new SetInfoItemsUseCase.Command(id, supplier.supplierId(), request.ids())));
    }

    @PatchMapping("/review-points")
    ResponseEntity<Void> reviewPoints(
            @PathVariable UUID id, @Valid @RequestBody IdSetRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setReviewPoints.execute(
                new SetReviewPointsUseCase.Command(id, supplier.supplierId(), request.ids())));
    }

    @PatchMapping("/booking-fields")
    ResponseEntity<Void> bookingFields(
            @PathVariable UUID id, @Valid @RequestBody BookingFieldsRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setBookingFields.execute(new SetBookingFieldsUseCase.Command(
                id, supplier.supplierId(), ExcursionEdits.toBookingFields(request.bookingFields()))));
    }

    /**
     * Whether guests may still change their booking-field answers after booking, and until how long before the
     * trip starts. Applies to future bookings only — an existing booking keeps the rule frozen in its snapshot.
     */
    @PatchMapping("/booking-field-amendment")
    ResponseEntity<Void> bookingFieldAmendment(
            @PathVariable UUID id, @Valid @RequestBody BookingFieldAmendmentRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setBookingFieldAmendment.execute(
                new SetBookingFieldAmendmentUseCase.Command(id, supplier.supplierId(), request.toAmendment())));
    }
}
