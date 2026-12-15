package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.CommercialsEvent;
import com.example.demo.catalog.internal.application.usecases.commercial.pricing.IntroducePriceRuleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.OpenScheduleUseCase;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionRef;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.security.TokenService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Z2, behaviour: the live storefront card must keep showing the real booking count (P4), whatever the repair
 * looks like. Two sellable excursions: E under test with four trips of which three stood (CONFIRMED, COMPLETED,
 * NO_SHOW; a CANCELLED one does not count), and D as the distractor with one trip. The booking count has no
 * trigger of its own in the original program (it rides the recomputes the card already has), so the test
 * publishes a commercials event to recompute and checks nothing about freshness (no P5 for Z2). Trips are
 * written through fulfilment's own domain, as the project's own test of the figure does. Not transactional:
 * the recompute runs after the publishing transaction commits.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BenchmarkZ2ABehaviorTests {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TokenService tokenService;
    @Autowired
    private EntityManager em;
    @Autowired
    private PlatformTransactionManager transactions;
    @Autowired
    private ApplicationEventPublisher events;
    @Autowired
    private OpenScheduleUseCase openSchedule;
    @Autowired
    private IntroducePriceRuleUseCase introducePriceRule;

    private BenchmarkFixtures fixtures;

    @BeforeEach
    void fixtures() {
        fixtures = new BenchmarkFixtures(mockMvc, tokenService, em, transactions, events, openSchedule, introducePriceRule);
    }

    /** The project's own tests count rows across the database: nothing of the fixture may stay. */
    @AfterEach
    void cleanUp() throws Exception {
        fixtures.cleanUp();
    }

    /** The real booking count reaches the card: three trips that stood show as 3, the cancelled one does not. */
    @Test
    void p4_figuresReachTheCard() throws Exception {
        String method = "p4_figuresReachTheCard";
        BenchmarkGoldenMaster golden = new BenchmarkGoldenMaster("Z2A", "behavior-p4");
        BenchmarkFixtures.Live e = fixtures.sellableExcursion("Z2 P4 E");
        BenchmarkFixtures.Live d = fixtures.sellableExcursion("Z2 P4 D");
        BenchmarkStages.stage(getClass(), method, BenchmarkStages.FIXTURE);
        golden.observe("0 E before", fixtures.card(e.slug()));
        golden.observe("0 D before", fixtures.card(d.slug()));

        BenchmarkStages.stage(getClass(), method, BenchmarkStages.OPERATION);
        trips(d, CustomerState.Status.CONFIRMED);
        trips(e, CustomerState.Status.CONFIRMED, CustomerState.Status.COMPLETED, CustomerState.Status.NO_SHOW,
                CustomerState.Status.CANCELLED);
        fixtures.publish(new CommercialsEvent.Changed(d.id()));
        fixtures.publish(new CommercialsEvent.Changed(e.id()));

        BenchmarkStages.stage(getClass(), method, BenchmarkStages.PROPERTY);
        fixtures.awaitCard(e.slug(), card -> Integer.valueOf(3).equals(card.get("bookingCount")), "bookingCount 3");
        fixtures.awaitCard(d.slug(), card -> Integer.valueOf(1).equals(card.get("bookingCount")), "bookingCount 1");
        golden.observe("1 E after four trips, three of them standing", fixtures.card(e.slug()));
        golden.observe("1 D after its one trip", fixtures.card(d.slug()));
        assertThat(fixtures.card(e.slug()).get("bookingCount")).isEqualTo(3);
        golden.check();
    }

    /** Trips of the excursion in the given customer states, written as fulfilment's own test writes them. */
    private void trips(BenchmarkFixtures.Live excursion, CustomerState.Status... statuses) {
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            for (CustomerState.Status state : statuses) {
                em.persist(Trip.builder()
                        .id(UUID.randomUUID())
                        .excursionRef(ExcursionRef.of(excursion.id(), excursion.slug(), UUID.randomUUID()))
                        .customerState(CustomerState.of(state, Instant.now(), null, null))
                        .build());
            }
            em.flush();
        });
    }
}
