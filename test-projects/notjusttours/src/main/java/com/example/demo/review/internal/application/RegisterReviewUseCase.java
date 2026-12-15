package com.example.demo.review.internal.application;

import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.review.internal.domain.TransferReview;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opens the review waiting for the customer, one row per subject (the excursion booking as a whole, or each
 * transfer leg). Called by {@link OpenExcursionReviewUseCase} — lazily, on the customer's first visit to
 * their review page; there is no completion event to listen for. <strong>Idempotent:</strong> the call can
 * arrive more than once; an existing row for the {@code (bookingReference, legIndex)} pair is a no-op.
 *
 * <p>The lookup is the fast path; the unique constraint {@code uq_reviews_booking_leg} is what actually
 * holds. A concurrent duplicate delivery's loser gets a {@code DataIntegrityViolationException} at flush,
 * deliberately not caught here — Postgres has aborted the transaction by then, and the listener's retry
 * then lands on the no-op path (the winner's row is the correct end state).
 */
@UseCase
public class RegisterReviewUseCase {

    private final ReviewRepository reviews;

    RegisterReviewUseCase(ReviewRepository reviews) {
        this.reviews = reviews;
    }

    /** What to open — one variant per review subtype, each carrying its frozen subject and points. */
    public sealed interface Command permits OpenExcursionReview, OpenTransferLegReview {
        String bookingReference();

        int legIndex();
    }

    /** The excursion booking as a whole — always {@link Review#EXCURSION_LEG leg 0}. */
    public record OpenExcursionReview(String bookingReference, UUID ownerId, UUID excursionId,
            String excursionSlug, UUID liveExcursionId, UUID supplierId, List<ReviewPointSnapshot> points)
            implements Command {

        @Override
        public int legIndex() {
            return Review.EXCURSION_LEG;
        }
    }

    /** One journey leg of a transfer booking — its own supplier/vehicle, its own review. */
    public record OpenTransferLegReview(String bookingReference, int legIndex, UUID ownerId, UUID tripId,
            UUID supplierId, UUID vehicleId, List<ReviewPointSnapshot> points) implements Command {
    }

    @Transactional
    public void execute(Command command) {
        if (reviews.findByBookingReferenceAndLegIndex(command.bookingReference(), command.legIndex()).isPresent()) {
            return; // already opened — a duplicate Completed delivery is a no-op
        }
        Review review = switch (command) {
            case OpenExcursionReview c -> ExcursionReview.open(c.bookingReference(), c.ownerId(),
                    c.excursionId(), c.excursionSlug(), c.liveExcursionId(), c.supplierId(), c.points());
            case OpenTransferLegReview c -> TransferReview.open(c.bookingReference(), c.legIndex(),
                    c.ownerId(), c.tripId(), c.supplierId(), c.vehicleId(), c.points());
        };
        reviews.save(review);
    }
}