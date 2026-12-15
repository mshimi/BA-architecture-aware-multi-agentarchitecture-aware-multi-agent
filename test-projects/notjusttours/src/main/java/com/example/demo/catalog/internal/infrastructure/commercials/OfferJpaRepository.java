package com.example.demo.catalog.internal.infrastructure.commercials;

import com.example.demo.catalog.internal.domain.commercials.offer.Offer;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data repository for {@link Offer}. Package-private — used only by the adapter. */
interface OfferJpaRepository extends JpaRepository<Offer, UUID> {

    List<Offer> findByExcursionIdOrderByCreatedAtDesc(UUID excursionId);

    /**
     * The excursion's offers usable for quoting as of {@code today}: active (not withdrawn) and whose departure
     * and booking windows have not already ended. Both offer windows are fully closed (ends always present), so a
     * spent offer is one whose {@code till} is in the past. Filtered in the query so withdrawn / expired offers
     * never leave the database. Newest first.
     */
    @Query("""
            select o from Offer o
            where o.excursionId = :excursionId
              and o.disabled = false
              and o.departureTill >= :today
              and o.bookingTill >= :today
            order by o.createdAt desc
            """)
    List<Offer> findActiveCurrentByExcursion(@Param("excursionId") UUID excursionId,
            @Param("today") LocalDate today);
}
