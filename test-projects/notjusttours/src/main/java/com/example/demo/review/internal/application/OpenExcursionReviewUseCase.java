package com.example.demo.review.internal.application;

import com.example.demo.review.ReviewException;
import com.example.demo.review.ReviewedService;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.review.internal.external.CatalogGateway;
import com.example.demo.review.internal.external.ExcursionRefGateway;
import com.example.demo.review.internal.external.FulfilmentGateway;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Get-or-open the review for one excursion booking — the lazy registration path. The customer visiting
 * their review page is the trigger; there is no completion event to listen for, and none is needed: whether
 * the trip ran is a fact fulfilment already holds, so this use case PULLS it, opens the row on first visit,
 * and hands back the same row ever after.
 *
 * <p>Everything that can be wrong folds into {@link ReviewException.NothingToReview} — unknown reference,
 * someone else's booking, a transfer, a trip still ahead, a completed trip with no supplier to review
 * (rare, but {@code Review.supplierId} is mandatory). One answer for all of them, so nothing leaks.
 *
 * <p>Opening registers {@code ReviewEvent.Opened} (published on save). Under lazy registration that fires
 * while the customer is already looking at the form — harmless today (no consumer), but a future "please
 * review your trip" email listener must not treat it as an invitation trigger.
 */
@UseCase
public class OpenExcursionReviewUseCase {

    private final ReviewRepository reviews;
    private final RegisterReviewUseCase register;
    private final FulfilmentGateway fulfilment;
    private final CatalogGateway catalog;
    private final ExcursionRefGateway excursionRefs;

    OpenExcursionReviewUseCase(ReviewRepository reviews, RegisterReviewUseCase register,
            FulfilmentGateway fulfilment, CatalogGateway catalog, ExcursionRefGateway excursionRefs) {
        this.reviews = reviews;
        this.register = register;
        this.fulfilment = fulfilment;
        this.catalog = catalog;
        this.excursionRefs = excursionRefs;
    }

    @Transactional
    public Review execute(String bookingReference, UUID ownerId) {
        var existing = reviews.findByBookingReferenceAndLegIndex(bookingReference, Review.EXCURSION_LEG);
        if (existing.isPresent()) {
            Review review = existing.get();
            // A transfer's leg 0 sits at the same index — it is NOT this use case's row to hand back.
            if (!review.ownerId().equals(ownerId) || review.serviceKind() != ReviewedService.EXCURSION) {
                throw new ReviewException.NothingToReview(bookingReference);
            }
            return review;
        }

        FulfilmentGateway.ExcursionSubject subject = fulfilment.excursionSubject(bookingReference, ownerId)
                .filter(FulfilmentGateway.ExcursionSubject::completed)
                .filter(s -> s.supplierId() != null)
                .orElseThrow(() -> new ReviewException.NothingToReview(bookingReference));

        CatalogGateway.ExcursionFacts facts = catalog.forExcursion(subject.excursionId()).orElse(null);
        List<ReviewPointSnapshot> points = facts == null ? List.of() : excursionRefs.snapshots(facts.reviewPointIds());

        register.execute(new RegisterReviewUseCase.OpenExcursionReview(bookingReference, ownerId,
                subject.excursionId(), subject.excursionSlug(),
                facts == null ? null : facts.liveExcursionId(), subject.supplierId(), points));
        return reviews.findByBookingReferenceAndLegIndex(bookingReference, Review.EXCURSION_LEG).orElseThrow();
    }
}
