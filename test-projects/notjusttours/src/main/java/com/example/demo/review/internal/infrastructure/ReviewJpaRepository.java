package com.example.demo.review.internal.infrastructure;

import com.example.demo.review.internal.domain.Review;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link Review}. Package-private — reached only through
 * {@link ReviewRepositoryAdapter}.
 */
interface ReviewJpaRepository extends JpaRepository<Review, UUID> {

    Optional<Review> findByBookingReferenceAndLegIndex(String bookingReference, int legIndex);

    /** Bulk sweep — the seeded rows are disposable, no aggregate lifecycle to respect. */
    @Modifying
    @Query("delete from ExcursionReview r where r.adminSeeded = true and r.excursionId = :excursionId")
    int deleteSeededForExcursion(@Param("excursionId") UUID excursionId);

    @Modifying
    @Query("delete from Review r where r.adminSeeded = true")
    int deleteAllSeeded();

    @Query("select distinct r.excursionId from ExcursionReview r where r.adminSeeded = true")
    java.util.List<UUID> seededExcursionIds();
}
