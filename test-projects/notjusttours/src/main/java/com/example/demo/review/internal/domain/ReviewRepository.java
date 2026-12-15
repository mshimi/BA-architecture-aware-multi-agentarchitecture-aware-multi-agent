package com.example.demo.review.internal.domain;

import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link Review} aggregate. Implemented by an adapter under
 * {@code internal/infrastructure} over Spring Data JPA.
 */
public interface ReviewRepository {

    Review save(Review review);

    Optional<Review> findById(UUID id);

    /** The idempotency lookup for the registration listener — one review per (booking, leg) subject. */
    Optional<Review> findByBookingReferenceAndLegIndex(String bookingReference, int legIndex);

    /** Sweep every admin-seeded review of one excursion. Returns how many went. */
    int deleteSeededForExcursion(UUID excursionId);

    /** Sweep every admin-seeded review, all services. Returns how many went. */
    int deleteAllSeeded();

    /** The distinct excursions currently carrying seeded reviews — who to tell after a wholesale sweep. */
    java.util.List<UUID> seededExcursionIds();
}