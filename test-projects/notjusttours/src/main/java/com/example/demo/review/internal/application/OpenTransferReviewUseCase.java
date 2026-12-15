package com.example.demo.review.internal.application;

import com.example.demo.review.ReviewException;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.review.internal.external.FulfilmentGateway;
import com.example.demo.review.internal.external.TransferRefGateway;
import com.example.demo.shared.annotations.UseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Get-or-open the reviews for one transfer booking — the lazy registration path, leg by leg. The same pull
 * shape as {@link OpenExcursionReviewUseCase}: the customer visiting their review page is the trigger,
 * fulfilment answers which legs ran, and each completed leg gets its own row — a round trip may run on two
 * suppliers in two vehicles, so each leg is rated on its own, against the review points scoped to ITS route
 * (direction-sensitive; a leg whose route was never captured gets the general points only).
 *
 * <p>Everything that can be wrong folds into {@link ReviewException.NothingToReview} — unknown reference,
 * someone else's booking, an excursion, no leg completed yet, a completed leg with no supplier to review.
 * One answer for all of them, so nothing leaks. Legs that are not (yet) reviewable are simply absent from
 * the result; when the return ride completes days later, the next visit opens its row beside the first.
 */
@UseCase
public class OpenTransferReviewUseCase {

    private final ReviewRepository reviews;
    private final RegisterReviewUseCase register;
    private final FulfilmentGateway fulfilment;
    private final TransferRefGateway transferRefs;

    OpenTransferReviewUseCase(ReviewRepository reviews, RegisterReviewUseCase register,
            FulfilmentGateway fulfilment, TransferRefGateway transferRefs) {
        this.reviews = reviews;
        this.register = register;
        this.fulfilment = fulfilment;
        this.transferRefs = transferRefs;
    }

    @Transactional
    public List<Review> execute(String bookingReference, UUID ownerId) {
        FulfilmentGateway.TransferSubject subject = fulfilment.transferSubject(bookingReference, ownerId)
                .orElseThrow(() -> new ReviewException.NothingToReview(bookingReference));

        List<Review> result = new ArrayList<>();
        for (FulfilmentGateway.TransferLeg leg : subject.legs()) {
            if (!leg.completed() || leg.supplierId() == null) {
                continue;
            }
            result.add(openOrLoad(bookingReference, ownerId, leg));
        }
        if (result.isEmpty()) {
            throw new ReviewException.NothingToReview(bookingReference);
        }
        return List.copyOf(result);
    }

    private Review openOrLoad(String bookingReference, UUID ownerId, FulfilmentGateway.TransferLeg leg) {
        Optional<Review> existing = reviews.findByBookingReferenceAndLegIndex(bookingReference, leg.legIndex());
        if (existing.isPresent()) {
            Review review = existing.get();
            // Facts were owner-scoped already; this guard is defence in depth, same as the excursion path.
            if (!review.ownerId().equals(ownerId)) {
                throw new ReviewException.NothingToReview(bookingReference);
            }
            return review;
        }
        register.execute(new RegisterReviewUseCase.OpenTransferLegReview(bookingReference, leg.legIndex(),
                ownerId, leg.tripId(), leg.supplierId(), leg.vehicleId(),
                transferRefs.snapshotsForRoute(leg.fromType(), leg.toType())));
        return reviews.findByBookingReferenceAndLegIndex(bookingReference, leg.legIndex()).orElseThrow();
    }
}
