package com.example.demo.review.internal.web.admin;

import com.example.demo.review.ReviewException;
import com.example.demo.review.ReviewQueries;
import com.example.demo.review.internal.application.ModerateReviewTextUseCase;
import com.example.demo.review.internal.application.RemoveSeededReviewsUseCase;
import com.example.demo.review.internal.application.SeedExcursionReviewsUseCase;
import com.example.demo.review.internal.application.SetReviewPublicationUseCase;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.Page;
import com.example.demo.shared.web.ApiProblem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The admin review surface ({@code /api/admin/reviews}, ROLE_ADMIN via the global admin rule): the full
 * ledger, the text-moderation queue and its verdicts, the publication toggle (consent-guarded in the
 * domain — a non-consented review 409s on publish), the supplier/vehicle stats, and the seeding tools —
 * batch-making admin reviews for an excursion and sweeping them back out. Error mapping is
 * controller-local (no module advice): not-found → 404, domain guards → 409, seeding refusals → 422.
 */
@RestController
@RequestMapping("/api/admin/reviews")
class AdminReviewController {

    private final ReviewQueries queries;
    private final ModerateReviewTextUseCase moderateText;
    private final SetReviewPublicationUseCase publication;
    private final SeedExcursionReviewsUseCase seedReviews;
    private final RemoveSeededReviewsUseCase removeSeeded;

    AdminReviewController(ReviewQueries queries, ModerateReviewTextUseCase moderateText,
            SetReviewPublicationUseCase publication, SeedExcursionReviewsUseCase seedReviews,
            RemoveSeededReviewsUseCase removeSeeded) {
        this.queries = queries;
        this.moderateText = moderateText;
        this.publication = publication;
        this.seedReviews = seedReviews;
        this.removeSeeded = removeSeeded;
    }

    /**
     * One page of the ledger, newest first, seeded rows flagged. Every filter optional: {@code seeded}
     * true = only the admin's own batches, false = only what customers wrote; {@code pendingText} true =
     * only texts awaiting a verdict; {@code excursionId} narrows to one excursion; {@code from}/{@code to}
     * are inclusive calendar days over the review's creation.
     */
    @GetMapping
    Page<AdminReviewView> ledger(
            @RequestParam(required = false) Boolean seeded,
            @RequestParam(required = false) Boolean pendingText,
            @RequestParam(required = false) UUID excursionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        Page<ReviewQueries.AdminReviewItem> found = queries.adminLedger(
                new ReviewQueries.AdminLedgerFilter(seeded, pendingText, excursionId, from, to), page, size);
        return new Page<>(found.items().stream().map(AdminReviewView::from).toList(),
                found.page(), found.size(), found.total());
    }

    /** How many rows each lens holds in the same subject window — the ledger's chips. */
    @GetMapping("/counts")
    ReviewQueries.AdminLedgerCounts counts(
            @RequestParam(required = false) UUID excursionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return queries.adminLedgerCounts(
                new ReviewQueries.AdminLedgerFilter(null, null, excursionId, from, to));
    }

    /** The moderation queue — submitted reviews whose text waits for a verdict, oldest first. */
    @GetMapping("/moderation")
    List<AdminModerationView> moderationInbox(@RequestParam(defaultValue = "50") int limit) {
        return queries.moderationInbox(limit).stream().map(AdminModerationView::from).toList();
    }

    /**
     * Seed a batch of admin reviews for one excursion — born submitted and published, batch mean equal to
     * {@code averageRating}, every row marked {@code adminSeeded}. 422 when the excursion is unknown or has
     * no supplier.
     */
    @PostMapping("/seed")
    SeededView seed(@CurrentAdmin UserRole.AdminRole admin, @Valid @RequestBody SeedRequest request) {
        return new SeededView(seedReviews.execute(new SeedExcursionReviewsUseCase.Command(
                request.excursionId(), request.count(), request.averageRating(), admin.id())));
    }

    /** Sweep every seeded review of one excursion. Answers how many went. */
    @DeleteMapping("/seed/excursions/{excursionId}")
    RemovedView removeSeededForExcursion(@CurrentAdmin UserRole.AdminRole admin,
            @PathVariable UUID excursionId) {
        return new RemovedView(removeSeeded.removeForExcursion(excursionId));
    }

    /** Sweep every seeded review, all excursions. Answers how many went. */
    @DeleteMapping("/seed")
    RemovedView removeAllSeeded(@CurrentAdmin UserRole.AdminRole admin) {
        return new RemovedView(removeSeeded.removeAll());
    }

    /**
     * Clear the review's text for display, naming the language it is written in — required, judged by the
     * admin who just read it; the storefront's language preference stands on it.
     * 404 unknown · 409 nothing to moderate · 400 unknown language code.
     */
    @PostMapping("/{id}/text/approve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approveText(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID id,
            @Valid @RequestBody ApproveTextRequest request) {
        moderateText.execute(new ModerateReviewTextUseCase.Approve(id, admin.id(),
                com.example.demo.language.Language.fromCode(request.language())));
    }

    /** Refuse the review's text — it stays hidden; the ratings keep counting. */
    @PostMapping("/{id}/text/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rejectText(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID id) {
        moderateText.execute(new ModerateReviewTextUseCase.Reject(id, admin.id()));
    }

    /** Show the review publicly. 409 when the customer did not consent — the domain refuses. */
    @PostMapping("/{id}/publish")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void publish(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID id) {
        publication.execute(new SetReviewPublicationUseCase.Publish(id, admin.id()));
    }

    /** Take the review off the public surface. */
    @PostMapping("/{id}/hide")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void hide(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID id) {
        publication.execute(new SetReviewPublicationUseCase.Hide(id, admin.id()));
    }

    /** Rating aggregate for one supplier — every submitted review they fulfilled, both service kinds. */
    @GetMapping("/stats/suppliers/{supplierId}")
    ReviewQueries.ReviewStats supplierStats(@PathVariable UUID supplierId) {
        return queries.statsForSupplier(supplierId);
    }

    /** Rating aggregate for one vehicle (transfer legs). */
    @GetMapping("/stats/vehicles/{vehicleId}")
    ReviewQueries.ReviewStats vehicleStats(@PathVariable UUID vehicleId) {
        return queries.statsForVehicle(vehicleId);
    }

    @ExceptionHandler(ReviewException.ReviewNotFound.class)
    ResponseEntity<ProblemDetail> notFound(ReviewException.ReviewNotFound ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
    }

    /** A domain guard refused (no text to moderate, publish without consent) → the state conflicts. */
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ProblemDetail> conflict(IllegalStateException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "CONFLICT", ex.getMessage());
    }

    /** Seeding refused — unknown excursion, or one without a supplier. The request was well-formed. */
    @ExceptionHandler(ReviewException.SeedingRefused.class)
    ResponseEntity<ProblemDetail> seedingRefused(ReviewException.SeedingRefused ex) {
        return ApiProblem.response(HttpStatus.UNPROCESSABLE_ENTITY, "REFUSED", ex.getMessage());
    }

    /** The approval's one fact: the ISO code of the language the text is written in. */
    record ApproveTextRequest(@NotNull String language) {
    }

    /** What to seed. Bounds mirrored in the use case — the annotations just answer earlier. */
    record SeedRequest(@NotNull UUID excursionId,
            @Min(1) @Max(1000) int count,
            @DecimalMin("1.0") @DecimalMax("5.0") double averageRating) {
    }

    record SeededView(int created) {
    }

    record RemovedView(int removed) {
    }
}
