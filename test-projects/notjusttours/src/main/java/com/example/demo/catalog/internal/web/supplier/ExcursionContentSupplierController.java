package com.example.demo.catalog.internal.web.supplier;

import com.example.demo.catalog.internal.application.usecases.excursion.content.EditExcursionHighlightsUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.content.EditExcursionItineraryUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.content.EditExcursionLongDescriptionUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.content.EditExcursionMeetingPointUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.content.EditExcursionShortDescriptionUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.content.EditExcursionTitleUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.EditTitleRequest;
import com.example.demo.catalog.internal.web.inputs.HighlightsInput;
import com.example.demo.catalog.internal.web.inputs.ItineraryInput;
import com.example.demo.catalog.internal.web.inputs.LongDescriptionInput;
import com.example.demo.catalog.internal.web.inputs.MeetingPointInput;
import com.example.demo.catalog.internal.web.inputs.ShortDescriptionInput;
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
 * Supplier API for editing an excursion's editorial content ({@code /api/supplier/excursions/{id}/content};
 * ROLE_SUPPLIER). Same per-field PATCH endpoints as the admin controller, but each passes the authenticated
 * {@link CurrentSupplier}'s id as the use case's requester supplier — so the use case's ownership guard rejects
 * a foreign excursion with {@code 404} (its existence is not disclosed). Registration/reads live in the sibling
 * supplier controllers under the same base path.
 */
@RestController
@RequestMapping("/api/supplier/excursions/{id}/content")
class ExcursionContentSupplierController {

    private final EditExcursionTitleUseCase editTitle;
    private final EditExcursionShortDescriptionUseCase editShortDescription;
    private final EditExcursionLongDescriptionUseCase editLongDescription;
    private final EditExcursionMeetingPointUseCase editMeetingPoint;
    private final EditExcursionHighlightsUseCase editHighlights;
    private final EditExcursionItineraryUseCase editItinerary;

    ExcursionContentSupplierController(
            EditExcursionTitleUseCase editTitle,
            EditExcursionShortDescriptionUseCase editShortDescription,
            EditExcursionLongDescriptionUseCase editLongDescription,
            EditExcursionMeetingPointUseCase editMeetingPoint,
            EditExcursionHighlightsUseCase editHighlights,
            EditExcursionItineraryUseCase editItinerary) {
        this.editTitle = editTitle;
        this.editShortDescription = editShortDescription;
        this.editLongDescription = editLongDescription;
        this.editMeetingPoint = editMeetingPoint;
        this.editHighlights = editHighlights;
        this.editItinerary = editItinerary;
    }

    @PatchMapping("/title")
    ResponseEntity<SlugResponse> title(
            @PathVariable UUID id, @Valid @RequestBody EditTitleRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ResponseEntity.ok(new SlugResponse(ExcursionEdits.orThrow(editTitle.execute(
                new EditExcursionTitleUseCase.Command(
                        id, supplier.supplierId(), request.title().value(), request.updateSlug())))));
    }

    @PatchMapping("/short-description")
    ResponseEntity<Void> shortDescription(
            @PathVariable UUID id, @Valid @RequestBody ShortDescriptionInput input,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(editShortDescription.execute(new EditExcursionShortDescriptionUseCase.Command(
                id, supplier.supplierId(), input.value())));
    }

    @PatchMapping("/long-description")
    ResponseEntity<Void> longDescription(
            @PathVariable UUID id, @Valid @RequestBody LongDescriptionInput input,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(editLongDescription.execute(new EditExcursionLongDescriptionUseCase.Command(
                id, supplier.supplierId(), input.value())));
    }

    @PatchMapping("/meeting-point")
    ResponseEntity<Void> meetingPoint(
            @PathVariable UUID id, @Valid @RequestBody MeetingPointInput input,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(editMeetingPoint.execute(new EditExcursionMeetingPointUseCase.Command(
                id, supplier.supplierId(), input.description(), input.address())));
    }

    @PatchMapping("/highlights")
    ResponseEntity<Void> highlights(
            @PathVariable UUID id, @Valid @RequestBody HighlightsInput input,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(editHighlights.execute(new EditExcursionHighlightsUseCase.Command(
                id, supplier.supplierId(), input.value())));
    }

    @PatchMapping("/itinerary")
    ResponseEntity<Void> itinerary(
            @PathVariable UUID id, @Valid @RequestBody ItineraryInput input,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(editItinerary.execute(new EditExcursionItineraryUseCase.Command(
                id, supplier.supplierId(), input.value())));
    }



    /** Success body of a title edit: the resulting (possibly re-derived) slug. */
    record SlugResponse(String slug) {
    }

}
