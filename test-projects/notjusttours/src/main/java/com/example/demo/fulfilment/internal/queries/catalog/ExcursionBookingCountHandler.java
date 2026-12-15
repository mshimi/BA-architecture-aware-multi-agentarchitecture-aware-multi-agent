package com.example.demo.fulfilment.internal.queries.catalog;

import com.example.demo.catalog.ExcursionBookingCountSource;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.shared.annotations.Queries;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fulfilment's answer to catalog's {@link ExcursionBookingCountSource} SPI — how many trips of the
 * excursion a customer holds, got, or missed. CONFIRMED, COMPLETED and NO_SHOW count: all three are
 * bookings that stood — a no-show paid and simply did not come. CANCELLED does not (the sale came
 * undone) and neither does SUPERSEDED (the replacement trip in the same booking counts instead — both
 * would be double-counting one purchase).
 */
@Queries("fulfilmentExcursionBookingCountSource")
class ExcursionBookingCountHandler implements ExcursionBookingCountSource {

    private final EntityManager entityManager;

    ExcursionBookingCountHandler(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    @Transactional(readOnly = true)
    public int bookingCountFor(UUID excursionId) {
        Long count = entityManager.createQuery("""
                        select count(t) from FulfilmentTrip t
                         where t.excursionRef.excursionId = :excursionId
                           and t.customerState.status in :statuses
                        """, Long.class)
                .setParameter("excursionId", excursionId)
                .setParameter("statuses", List.of(CustomerState.Status.CONFIRMED,
                        CustomerState.Status.COMPLETED, CustomerState.Status.NO_SHOW))
                .getSingleResult();
        return count.intValue();
    }
}
