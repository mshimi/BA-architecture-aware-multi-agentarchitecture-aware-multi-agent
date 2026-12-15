package com.example.demo.review.internal.infrastructure;

import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link ReviewRepository} over {@link ReviewJpaRepository}. */
@Repository
class ReviewRepositoryAdapter implements ReviewRepository {

    private final ReviewJpaRepository jpa;

    ReviewRepositoryAdapter(ReviewJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Review save(Review review) {
        return jpa.save(review);
    }

    @Override
    public Optional<Review> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public Optional<Review> findByBookingReferenceAndLegIndex(String bookingReference, int legIndex) {
        return jpa.findByBookingReferenceAndLegIndex(bookingReference, legIndex);
    }

    @Override
    public int deleteSeededForExcursion(UUID excursionId) {
        return jpa.deleteSeededForExcursion(excursionId);
    }

    @Override
    public int deleteAllSeeded() {
        return jpa.deleteAllSeeded();
    }

    @Override
    public java.util.List<java.util.UUID> seededExcursionIds() {
        return jpa.seededExcursionIds();
    }
}
