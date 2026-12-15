package com.example.demo.review.internal.application;

import com.example.demo.review.ReviewException;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.review.internal.queries.HomepageTestimonials;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin clears or refuses a submitted review's free text (the comment and/or the website comment).
 * Ratings never wait for moderation — a rejection hides only the text; the numbers keep counting into the
 * stats. Only a submitted review that actually has text can be moderated (aggregate guard); approving and
 * rejecting may be switched later (an admin correcting themselves).
 */
@UseCase
public class ModerateReviewTextUseCase {

    private final ReviewRepository reviews;
    private final HomepageTestimonials testimonials;

    ModerateReviewTextUseCase(ReviewRepository reviews, HomepageTestimonials testimonials) {
        this.reviews = reviews;
        this.testimonials = testimonials;
    }

    /** The moderation verdict; {@code adminId} is the acting admin (audit trail on the use-case log). */
    public sealed interface Command permits Approve, Reject {
        UUID reviewId();
    }

    /**
     * The text is fine — clear it for display, naming the language it is written in (required; the admin
     * has just read it, and the storefront's language preference stands on this judgment).
     */
    public record Approve(UUID reviewId, UUID adminId, com.example.demo.language.Language language)
            implements Command {
    }

    /** The text is refused — it stays hidden; the ratings still count. */
    public record Reject(UUID reviewId, UUID adminId) implements Command {
    }

    @Transactional
    public void execute(Command command) {
        Review review = reviews.findById(command.reviewId())
                .orElseThrow(() -> new ReviewException.ReviewNotFound(command.reviewId()));
        switch (command) {
            case Approve approve -> review.approveText(approve.language());
            case Reject reject -> review.rejectText();
        }
        reviews.save(review);
        // A verdict changes which quotes are eligible (approved text on a published review shows; a
        // rejection hides one) — the homepage snapshot must not serve the old answer for a day.
        testimonials.evict();
    }
}
