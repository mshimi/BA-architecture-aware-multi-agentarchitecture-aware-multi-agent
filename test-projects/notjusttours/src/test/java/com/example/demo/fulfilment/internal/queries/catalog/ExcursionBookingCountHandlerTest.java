package com.example.demo.fulfilment.internal.queries.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.ExcursionBookingCountSource;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionRef;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fulfilment's {@link ExcursionBookingCountSource} answer: CONFIRMED, COMPLETED and NO_SHOW trips count
 * (bookings that stood — a no-show paid and did not come), CANCELLED and SUPERSEDED do not (the sale came
 * undone, or the replacement trip already counts), and other excursions' trips never leak in.
 */
@SpringBootTest
@Transactional
class ExcursionBookingCountHandlerTest {

    @Autowired
    ExcursionBookingCountSource source;

    @Autowired
    EntityManager em;

    private void trip(UUID excursionId, CustomerState.Status status) {
        em.persist(Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(excursionId, "some-cruise", UUID.randomUUID()))
                .customerState(CustomerState.of(status, Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .build());
    }

    @Test
    void countsTheBookingsThatStoodAndOnlyForTheAskedExcursion() {
        UUID mine = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        trip(mine, CustomerState.Status.CONFIRMED);
        trip(mine, CustomerState.Status.COMPLETED);
        trip(mine, CustomerState.Status.NO_SHOW);
        trip(mine, CustomerState.Status.CANCELLED);
        trip(mine, CustomerState.Status.SUPERSEDED);
        trip(other, CustomerState.Status.CONFIRMED);
        em.flush();

        assertThat(source.bookingCountFor(mine)).isEqualTo(3);
        assertThat(source.bookingCountFor(UUID.randomUUID())).isZero();
    }
}
