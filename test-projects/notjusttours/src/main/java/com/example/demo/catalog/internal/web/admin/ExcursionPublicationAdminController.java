package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.excursion.publication.CheckPublishReadinessUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.publication.PublishExcursionUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.publication.RejectExcursionUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.publication.SchedulePublicationUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.publication.SubmitForReviewUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.publication.UnpublishExcursionUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.RejectExcursionRequest;
import com.example.demo.catalog.internal.web.views.PublishReadinessResponse;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for the excursion publication lifecycle ({@code /api/admin/excursions/{id}}; ROLE_ADMIN):
 * {@code submit} → {@code publish} / {@code reject}, and {@code unpublish}. Moderation is admin-only — there is
 * deliberately no supplier equivalent. Illegal transitions surface as {@code 400} via {@code ExcursionExceptionAdvice}.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}")
class ExcursionPublicationAdminController {

    private final SubmitForReviewUseCase submitForReview;
    private final PublishExcursionUseCase publish;
    private final RejectExcursionUseCase reject;
    private final UnpublishExcursionUseCase unpublish;
    private final CheckPublishReadinessUseCase checkReadiness;
    private final SchedulePublicationUseCase schedulePublication;

    ExcursionPublicationAdminController(
            SubmitForReviewUseCase submitForReview, PublishExcursionUseCase publish,
            RejectExcursionUseCase reject, UnpublishExcursionUseCase unpublish,
            CheckPublishReadinessUseCase checkReadiness, SchedulePublicationUseCase schedulePublication) {
        this.submitForReview = submitForReview;
        this.publish = publish;
        this.reject = reject;
        this.unpublish = unpublish;
        this.checkReadiness = checkReadiness;
        this.schedulePublication = schedulePublication;
    }

    /** The publish-readiness checklist — what must be fixed before this excursion can go live. */
    @GetMapping("/publish-readiness")
    PublishReadinessResponse publishReadiness(@PathVariable UUID id) {
        return PublishReadinessResponse.from(
                ExcursionEdits.orThrow(checkReadiness.execute(new CheckPublishReadinessUseCase.Command(id, null))));
    }

    @PostMapping("/submit")
    ResponseEntity<Void> submit(@PathVariable UUID id) {
        return ExcursionEdits.noContent(submitForReview.execute(new SubmitForReviewUseCase.Command(id)));
    }

    @PostMapping("/publish")
    ResponseEntity<Void> publish(@PathVariable UUID id, @CurrentAdmin UserRole.AdminRole admin) {
        return ExcursionEdits.noContent(
                publish.execute(new PublishExcursionUseCase.Command(id, admin.id().toString())));
    }

    @PostMapping("/reject")
    ResponseEntity<Void> reject(@PathVariable UUID id, @Valid @RequestBody RejectExcursionRequest request) {
        return ExcursionEdits.noContent(reject.execute(new RejectExcursionUseCase.Command(id, request.note())));
    }

    @PostMapping("/unpublish")
    ResponseEntity<Void> unpublish(@PathVariable UUID id) {
        return ExcursionEdits.noContent(unpublish.execute(new UnpublishExcursionUseCase.Command(id)));
    }

    /** The pending scheduled publication ({@code publishAt} null when none). */
    @GetMapping("/schedule-publish")
    SchedulePublishView scheduledPublish(@PathVariable UUID id) {
        return new SchedulePublishView(ExcursionEdits.orThrow(schedulePublication.scheduled(id)));
    }

    /**
     * Schedule an automatic go-live: the minutely job runs the same gated publish at {@code publishAt}.
     * The moment must be in the future; scheduling does not pre-approve the checklist.
     */
    @PostMapping("/schedule-publish")
    ResponseEntity<Void> schedulePublish(@PathVariable UUID id,
            @Valid @RequestBody SchedulePublishRequest request) {
        return ExcursionEdits.noContent(schedulePublication.execute(
                new SchedulePublicationUseCase.Command(id, request.publishAt())));
    }

    /** Cancel a pending scheduled publication. */
    @org.springframework.web.bind.annotation.DeleteMapping("/schedule-publish")
    ResponseEntity<Void> cancelScheduledPublish(@PathVariable UUID id) {
        return ExcursionEdits.noContent(schedulePublication.execute(
                new SchedulePublicationUseCase.Command(id, null)));
    }

    record SchedulePublishRequest(@jakarta.validation.constraints.NotNull java.time.Instant publishAt) {
    }

    /** The pending go-live moment; {@code publishAt} is null when nothing is scheduled. */
    record SchedulePublishView(java.time.Instant publishAt) {
    }
}
