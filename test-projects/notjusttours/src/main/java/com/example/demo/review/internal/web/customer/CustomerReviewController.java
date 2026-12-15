package com.example.demo.review.internal.web.customer;

import com.example.demo.review.ReviewException;
import com.example.demo.review.ReviewQueries;
import com.example.demo.review.internal.application.OpenExcursionReviewUseCase;
import com.example.demo.review.internal.application.OpenTransferReviewUseCase;
import com.example.demo.review.internal.application.SubmitReviewUseCase;
import com.example.demo.security.CurrentCustomer;
import com.example.demo.security.UserRole;
import com.example.demo.shared.web.ApiProblem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The customer's own reviews ({@code /api/customer/reviews}, ROLE_CUSTOMER via the global customer rule).
 * Lists open reviews to fill and sent ones, and takes the one action a customer has: submitting — once.
 * Ownership is enforced inside the use case; a foreign review 404s like an unknown one. Error mapping is
 * controller-local (no module advice): not-found → 404, domain guards → 409; everything else is the
 * app-wide {@code shared/web} advice's.
 */
@RestController
@RequestMapping("/api/customer/reviews")
class CustomerReviewController {

    private final ReviewQueries queries;
    private final SubmitReviewUseCase submitReview;
    private final OpenExcursionReviewUseCase openReview;
    private final OpenTransferReviewUseCase openTransferReview;

    CustomerReviewController(ReviewQueries queries, SubmitReviewUseCase submitReview,
            OpenExcursionReviewUseCase openReview, OpenTransferReviewUseCase openTransferReview) {
        this.queries = queries;
        this.submitReview = submitReview;
        this.openReview = openReview;
        this.openTransferReview = openTransferReview;
    }

    /** All of the customer's reviews, newest first — open ones carry the points to rate. */
    @GetMapping
    List<CustomerReviewView> myReviews(@CurrentCustomer UserRole.CustomerRole customer) {
        return queries.myReviews(customer.id()).stream().map(CustomerReviewView::from).toList();
    }

    /**
     * The review for one excursion booking — opened lazily on the first visit, the same row ever after,
     * read-only once submitted. A GET that may write, on purpose: opening is idempotent and owner-scoped,
     * so a repeat (or a prefetch) lands on the row the first call minted. 404 when there is nothing to
     * review — unknown, foreign, not an excursion, or its trip not completed, indistinguishable by design.
     */
    @GetMapping("/booking/{reference}")
    CustomerReviewView forBooking(@CurrentCustomer UserRole.CustomerRole customer, @PathVariable String reference) {
        return CustomerReviewView.from(openReview.execute(reference, customer.id()));
    }

    /**
     * Every review the booking holds, both kinds through one door: an excursion booking answers with a
     * one-entry list, a transfer with one entry per completed leg — a round trip may run on two suppliers,
     * so each leg is its own row, and a return that completes days later joins the list on the next visit.
     * Lazy and idempotent like the sibling above; 404 when nothing is reviewable (yet), same fold.
     */
    @GetMapping("/booking/{reference}/legs")
    List<CustomerReviewView> forBookingLegs(@CurrentCustomer UserRole.CustomerRole customer,
            @PathVariable String reference) {
        try {
            return List.of(CustomerReviewView.from(openReview.execute(reference, customer.id())));
        } catch (ReviewException.NothingToReview notAnExcursion) {
            return openTransferReview.execute(reference, customer.id()).stream()
                    .map(CustomerReviewView::from)
                    .toList();
        }
    }

    /** Send the review — once. 404 unknown/foreign id · 409 already submitted · 400 invalid ratings. */
    @PostMapping("/{id}/submit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void submit(@CurrentCustomer UserRole.CustomerRole customer, @PathVariable UUID id,
            @Valid @RequestBody SubmitRequest request) {
        submitReview.execute(new SubmitReviewUseCase.Command(id, customer.id(), request.pointRatings(),
                request.overallRating(), request.comment(), request.platformRating(), request.websiteComment(),
                request.consentToPublish(), Boolean.TRUE.equals(request.showName())));
    }

    @ExceptionHandler(ReviewException.ReviewNotFound.class)
    ResponseEntity<ProblemDetail> notFound(ReviewException.ReviewNotFound ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(ReviewException.NothingToReview.class)
    ResponseEntity<ProblemDetail> nothingToReview(ReviewException.NothingToReview ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
    }

    /** A domain guard refused (already submitted) — the state conflicts, the request was well-formed. */
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ProblemDetail> conflict(IllegalStateException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "CONFLICT", ex.getMessage());
    }

    /**
     * The customer's answers. {@code pointRatings} may skip frozen points, never invent them. An absent
     * {@code consentToPublish} is {@code false} — publicity is opt-in, exactly the decided default — and
     * {@code showName} follows the same rule: showing the customer's name beside the quote is a second,
     * narrower opt-in. A wrapper, not a primitive: Jackson 3 refuses an absent primitive record component
     * outright, and a client predating the field must keep submitting (absent = no).
     */
    record SubmitRequest(Map<UUID, Integer> pointRatings,
            @Min(1) @Max(5) int overallRating,
            String comment,
            @Min(1) @Max(5) int platformRating,
            String websiteComment,
            boolean consentToPublish,
            Boolean showName) {
    }
}
