package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.excursion.content.ApproveExcursionLocalesUseCase;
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
import com.example.demo.language.Language;
import jakarta.validation.Valid;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for editing an excursion's editorial content ({@code /api/admin/excursions/{id}/content}; ROLE_ADMIN).
 * One PATCH endpoint per content field, each delegating to its own content-edit use case with a {@code null}
 * requester supplier (admins may edit any excursion). The title edit additionally lets the caller re-derive the
 * slug and returns the resulting slug; the rest return {@code 204 No Content}.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/content")
class ExcursionContentAdminController {

    private final EditExcursionTitleUseCase editTitle;
    private final EditExcursionShortDescriptionUseCase editShortDescription;
    private final EditExcursionLongDescriptionUseCase editLongDescription;
    private final EditExcursionMeetingPointUseCase editMeetingPoint;
    private final EditExcursionHighlightsUseCase editHighlights;
    private final EditExcursionItineraryUseCase editItinerary;
    private final ApproveExcursionLocalesUseCase approveLocales;

    ExcursionContentAdminController(
            EditExcursionTitleUseCase editTitle,
            EditExcursionShortDescriptionUseCase editShortDescription,
            EditExcursionLongDescriptionUseCase editLongDescription,
            EditExcursionMeetingPointUseCase editMeetingPoint,
            EditExcursionHighlightsUseCase editHighlights,
            EditExcursionItineraryUseCase editItinerary,
            ApproveExcursionLocalesUseCase approveLocales) {
        this.editTitle = editTitle;
        this.editShortDescription = editShortDescription;
        this.editLongDescription = editLongDescription;
        this.editMeetingPoint = editMeetingPoint;
        this.editHighlights = editHighlights;
        this.editItinerary = editItinerary;
        this.approveLocales = approveLocales;
    }

    @PatchMapping("/title")
    ResponseEntity<SlugResponse> title(@PathVariable UUID id, @Valid @RequestBody EditTitleRequest request) {
        return ResponseEntity.ok(new SlugResponse(ExcursionEdits.orThrow(editTitle.execute(
                new EditExcursionTitleUseCase.Command(id, null, request.title().value(), request.updateSlug())))));
    }

    @PatchMapping("/short-description")
    ResponseEntity<Void> shortDescription(@PathVariable UUID id, @Valid @RequestBody ShortDescriptionInput input) {
        return ExcursionEdits.noContent(editShortDescription.execute(
                new EditExcursionShortDescriptionUseCase.Command(id, null, input.value())));
    }

    @PatchMapping("/long-description")
    ResponseEntity<Void> longDescription(@PathVariable UUID id, @Valid @RequestBody LongDescriptionInput input) {
        return ExcursionEdits.noContent(editLongDescription.execute(
                new EditExcursionLongDescriptionUseCase.Command(id, null, input.value())));
    }

    @PatchMapping("/meeting-point")
    ResponseEntity<Void> meetingPoint(@PathVariable UUID id, @Valid @RequestBody MeetingPointInput input) {
        return ExcursionEdits.noContent(editMeetingPoint.execute(
                new EditExcursionMeetingPointUseCase.Command(id, null, input.description(), input.address())));
    }

    @PatchMapping("/highlights")
    ResponseEntity<Void> highlights(@PathVariable UUID id, @Valid @RequestBody HighlightsInput input) {
        return ExcursionEdits.noContent(editHighlights.execute(
                new EditExcursionHighlightsUseCase.Command(id, null, input.value())));
    }

    @PatchMapping("/itinerary")
    ResponseEntity<Void> itinerary(@PathVariable UUID id, @Valid @RequestBody ItineraryInput input) {
        return ExcursionEdits.noContent(editItinerary.execute(
                new EditExcursionItineraryUseCase.Command(id, null, input.value())));
    }

    /**
     * Replace the locales approved for search indexing (SEO batch 3 readiness flags; English implied). A locale
     * without a structurally complete translation → 422.
     */
    @PutMapping("/locale-approvals")
    ResponseEntity<Void> localeApprovals(@PathVariable UUID id, @Valid @RequestBody LocaleApprovalsInput input) {
        return ExcursionEdits.noContent(approveLocales.execute(
                new ApproveExcursionLocalesUseCase.Command(id, null, input.locales())));
    }

    /** The full replacement set of approved locales (enum names, e.g. {@code GERMAN}); never null. */
    record LocaleApprovalsInput(@jakarta.validation.constraints.NotNull Set<Language> locales) {
    }

    /** Success body of a title edit: the resulting (possibly re-derived) slug. */
    record SlugResponse(String slug) {
    }

}
