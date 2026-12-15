package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.excursion.classification.AddCustomInfoItemUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.OrderableRef;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.RemoveCustomInfoItemUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.ReorderExcursionRefsUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.ResetExcursionRefOrderUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetBookingFieldAmendmentUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetBookingFieldsUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetCategoriesUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetInfoItemsUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetReviewPointsUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetTagsUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.UpdateCustomInfoItemUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.BookingFieldAmendmentRequest;
import com.example.demo.catalog.internal.web.inputs.BookingFieldsRequest;
import com.example.demo.catalog.internal.web.inputs.CustomInfoItemRequest;
import com.example.demo.catalog.internal.web.inputs.IdListRequest;
import com.example.demo.catalog.internal.web.inputs.IdSetRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for editing an excursion's excursionref classification ({@code /api/admin/excursions/{id}/classification};
 * ROLE_ADMIN). Each PATCH replaces one collection; ids are validated to exist and be active by the use cases.
 * Domain failures are mapped by {@code ExcursionExceptionAdvice}.
 *
 * <p>The info block has two halves with two APIs, kept apart on purpose: {@code PATCH /info-items} <em>assigns</em>
 * shared, admin-curated {@code excursionref} items by id (wholesale replace, as for every reference set), while
 * {@code /custom-info-items} <em>authors</em> lines that belong to this excursion alone — created, re-authored and
 * removed one at a time by their own id, and visible nowhere else. Admin-only: a supplier can assign from the
 * curated list but not write free text onto a listing.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/classification")
class ExcursionClassificationAdminController {

    private final SetCategoriesUseCase setCategories;
    private final SetTagsUseCase setTags;
    private final SetInfoItemsUseCase setInfoItems;
    private final SetReviewPointsUseCase setReviewPoints;
    private final SetBookingFieldsUseCase setBookingFields;
    private final SetBookingFieldAmendmentUseCase setBookingFieldAmendment;
    private final AddCustomInfoItemUseCase addCustomInfoItem;
    private final UpdateCustomInfoItemUseCase updateCustomInfoItem;
    private final RemoveCustomInfoItemUseCase removeCustomInfoItem;
    private final ReorderExcursionRefsUseCase reorderRefs;
    private final ResetExcursionRefOrderUseCase resetRefOrder;

    ExcursionClassificationAdminController(
            SetCategoriesUseCase setCategories, SetTagsUseCase setTags, SetInfoItemsUseCase setInfoItems,
            SetReviewPointsUseCase setReviewPoints, SetBookingFieldsUseCase setBookingFields,
            SetBookingFieldAmendmentUseCase setBookingFieldAmendment,
            AddCustomInfoItemUseCase addCustomInfoItem, UpdateCustomInfoItemUseCase updateCustomInfoItem,
            RemoveCustomInfoItemUseCase removeCustomInfoItem,
            ReorderExcursionRefsUseCase reorderRefs, ResetExcursionRefOrderUseCase resetRefOrder) {
        this.setCategories = setCategories;
        this.setTags = setTags;
        this.setInfoItems = setInfoItems;
        this.setReviewPoints = setReviewPoints;
        this.setBookingFields = setBookingFields;
        this.setBookingFieldAmendment = setBookingFieldAmendment;
        this.addCustomInfoItem = addCustomInfoItem;
        this.updateCustomInfoItem = updateCustomInfoItem;
        this.removeCustomInfoItem = removeCustomInfoItem;
        this.reorderRefs = reorderRefs;
        this.resetRefOrder = resetRefOrder;
    }

    // ── Per-excursion display order ────────────────────────────────────────────────────────────────
    // PUT …/{collection}/order = the assigned ids in the order to print them (a permutation of the assigned set,
    // 422 InvalidReorder otherwise); DELETE …/{collection}/order = back to the reference lists' global order.
    // The id-set PATCHes above carry no order (they are sets); this is where the order lives.

    @PutMapping("/categories/order")
    ResponseEntity<Void> categoriesOrder(@PathVariable UUID id, @Valid @RequestBody IdListRequest request) {
        return ExcursionEdits.noContent(reorderRefs.execute(
                new ReorderExcursionRefsUseCase.Command(id, null, OrderableRef.CATEGORY, request.ids())));
    }

    @DeleteMapping("/categories/order")
    ResponseEntity<Void> resetCategoriesOrder(@PathVariable UUID id) {
        return ExcursionEdits.noContent(resetRefOrder.execute(
                new ResetExcursionRefOrderUseCase.Command(id, null, OrderableRef.CATEGORY)));
    }

    /** The whole info block in display order — shared info-item ids AND custom line ids, all kinds, one flat list. */
    @PutMapping("/info-items/order")
    ResponseEntity<Void> infoItemsOrder(@PathVariable UUID id, @Valid @RequestBody IdListRequest request) {
        return ExcursionEdits.noContent(reorderRefs.execute(
                new ReorderExcursionRefsUseCase.Command(id, null, OrderableRef.INFO_ITEM, request.ids())));
    }

    @DeleteMapping("/info-items/order")
    ResponseEntity<Void> resetInfoItemsOrder(@PathVariable UUID id) {
        return ExcursionEdits.noContent(resetRefOrder.execute(
                new ResetExcursionRefOrderUseCase.Command(id, null, OrderableRef.INFO_ITEM)));
    }

    @PutMapping("/review-points/order")
    ResponseEntity<Void> reviewPointsOrder(@PathVariable UUID id, @Valid @RequestBody IdListRequest request) {
        return ExcursionEdits.noContent(reorderRefs.execute(
                new ReorderExcursionRefsUseCase.Command(id, null, OrderableRef.REVIEW_POINT, request.ids())));
    }

    @DeleteMapping("/review-points/order")
    ResponseEntity<Void> resetReviewPointsOrder(@PathVariable UUID id) {
        return ExcursionEdits.noContent(resetRefOrder.execute(
                new ResetExcursionRefOrderUseCase.Command(id, null, OrderableRef.REVIEW_POINT)));
    }

    @PatchMapping("/categories")
    ResponseEntity<Void> categories(@PathVariable UUID id, @Valid @RequestBody IdSetRequest request) {
        return ExcursionEdits.noContent(setCategories.execute(new SetCategoriesUseCase.Command(id, null, request.ids())));
    }

    @PatchMapping("/tags")
    ResponseEntity<Void> tags(@PathVariable UUID id, @Valid @RequestBody IdSetRequest request) {
        return ExcursionEdits.noContent(setTags.execute(new SetTagsUseCase.Command(id, null, request.ids())));
    }

    /** Assign shared {@code excursionref} info items by id (wholesale replace of the shared half of the info block). */
    @PatchMapping("/info-items")
    ResponseEntity<Void> infoItems(@PathVariable UUID id, @Valid @RequestBody IdSetRequest request) {
        return ExcursionEdits.noContent(setInfoItems.execute(new SetInfoItemsUseCase.Command(id, null, request.ids())));
    }

    // ── Custom info items — this excursion's own inclusions / exclusions / what-to-bring ────────────

    /** Author a custom line; {@code 201} with the minted id the editor addresses it by from then on. */
    @PostMapping("/custom-info-items")
    ResponseEntity<CustomInfoItemCreatedResponse> addCustomInfoItem(
            @PathVariable UUID id, @Valid @RequestBody CustomInfoItemRequest request) {
        UUID itemId = ExcursionEdits.orThrow(addCustomInfoItem.execute(
                new AddCustomInfoItemUseCase.Command(id, null, request.kind(), request.text())));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CustomInfoItemCreatedResponse(itemId));
    }

    /** Re-author a custom line (kind + text, whole line); an unknown {@code itemId} is {@code 404}. */
    @PatchMapping("/custom-info-items/{itemId}")
    ResponseEntity<Void> updateCustomInfoItem(
            @PathVariable UUID id, @PathVariable UUID itemId, @Valid @RequestBody CustomInfoItemRequest request) {
        return ExcursionEdits.noContent(updateCustomInfoItem.execute(
                new UpdateCustomInfoItemUseCase.Command(id, null, itemId, request.kind(), request.text())));
    }

    /** Remove a custom line; an unknown {@code itemId} is {@code 404}. */
    @DeleteMapping("/custom-info-items/{itemId}")
    ResponseEntity<Void> removeCustomInfoItem(@PathVariable UUID id, @PathVariable UUID itemId) {
        return ExcursionEdits.noContent(removeCustomInfoItem.execute(
                new RemoveCustomInfoItemUseCase.Command(id, null, itemId)));
    }

    /** The id of a freshly authored custom info line. */
    record CustomInfoItemCreatedResponse(UUID id) {
    }

    @PatchMapping("/review-points")
    ResponseEntity<Void> reviewPoints(@PathVariable UUID id, @Valid @RequestBody IdSetRequest request) {
        return ExcursionEdits.noContent(setReviewPoints.execute(new SetReviewPointsUseCase.Command(id, null, request.ids())));
    }

    @PatchMapping("/booking-fields")
    ResponseEntity<Void> bookingFields(@PathVariable UUID id, @Valid @RequestBody BookingFieldsRequest request) {
        return ExcursionEdits.noContent(setBookingFields.execute(new SetBookingFieldsUseCase.Command(
                id, null, ExcursionEdits.toBookingFields(request.bookingFields()))));
    }

    /**
     * Whether guests may still change their booking-field answers after booking, and until how long before the
     * trip starts. Applies to future bookings only — an existing booking keeps the rule frozen in its snapshot.
     */
    @PatchMapping("/booking-field-amendment")
    ResponseEntity<Void> bookingFieldAmendment(
            @PathVariable UUID id, @Valid @RequestBody BookingFieldAmendmentRequest request) {
        return ExcursionEdits.noContent(setBookingFieldAmendment.execute(
                new SetBookingFieldAmendmentUseCase.Command(id, null, request.toAmendment())));
    }
}
