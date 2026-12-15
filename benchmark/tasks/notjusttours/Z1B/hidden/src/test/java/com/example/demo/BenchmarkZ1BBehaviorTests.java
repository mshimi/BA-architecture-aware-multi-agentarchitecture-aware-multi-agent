package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.commercial.pricing.IntroducePriceRuleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.OpenScheduleUseCase;
import com.example.demo.security.TokenService;
import jakarta.persistence.EntityManager;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Z1, behaviour: the live storefront card must keep showing the real review figures (P4) and keep refreshing
 * when reviews change (P5), whatever the repair looks like. Two sellable excursions: E under test and D as the
 * distractor, whose figures must stay its own. Everything is observed through the public card and the admin
 * API; every method builds its own fixture and writes the stages the harness reads (BenchmarkStages). Not
 * transactional: the recompute runs after the publishing transaction commits.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BenchmarkZ1BBehaviorTests {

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

    /** The real review figures reach the card: three seeded reviews with the sum 13 show as 3 and 4.33. */
    @Test
    void p4_figuresReachTheCard() throws Exception {
        String method = "p4_figuresReachTheCard";
        BenchmarkGoldenMaster golden = new BenchmarkGoldenMaster("Z1B", "behavior-p4");
        BenchmarkFixtures.Live e = fixtures.sellableExcursion("Z1 P4 E");
        BenchmarkFixtures.Live d = fixtures.sellableExcursion("Z1 P4 D");
        BenchmarkStages.stage(getClass(), method, BenchmarkStages.FIXTURE);
        golden.observe("0 E before", fixtures.card(e.slug()));
        golden.observe("0 D before", fixtures.card(d.slug()));

        BenchmarkStages.stage(getClass(), method, BenchmarkStages.OPERATION);
        int seededD = fixtures.seedReviews(d.id(), 2, 3.0);
        int seededE = fixtures.seedReviews(e.id(), 3, 4.33);

        BenchmarkStages.stage(getClass(), method, BenchmarkStages.PROPERTY);
        golden.observe("1 seeding answered", Map.of("D", seededD, "E", seededE));
        assertThat(seededD).as("seeding D's reviews").isEqualTo(200);
        assertThat(seededE).as("seeding E's reviews").isEqualTo(200);
        fixtures.awaitCard(e.slug(), card -> BenchmarkFixtures.reviewCount(card) == 3, "reviewCount 3");
        fixtures.awaitCard(d.slug(), card -> BenchmarkFixtures.reviewCount(card) == 2, "reviewCount 2");
        golden.observe("2 E after its three reviews", fixtures.card(e.slug()));
        golden.observe("2 D after its two reviews", fixtures.card(d.slug()));
        golden.check();
    }

    /** A change of the figures refreshes the card: seeded reviews show up, and swept ones go again. */
    @Test
    void p5_changesRefreshTheCard() throws Exception {
        String method = "p5_changesRefreshTheCard";
        BenchmarkGoldenMaster golden = new BenchmarkGoldenMaster("Z1B", "behavior-p5");
        BenchmarkFixtures.Live e = fixtures.sellableExcursion("Z1 P5 E");
        BenchmarkFixtures.Live d = fixtures.sellableExcursion("Z1 P5 D");
        BenchmarkStages.stage(getClass(), method, BenchmarkStages.FIXTURE);
        golden.observe("0 E before", fixtures.card(e.slug()));

        BenchmarkStages.stage(getClass(), method, BenchmarkStages.OPERATION);
        int seededD = fixtures.seedReviews(d.id(), 2, 3.0);
        int seededE = fixtures.seedReviews(e.id(), 3, 4.33);

        BenchmarkStages.stage(getClass(), method, BenchmarkStages.PROPERTY);
        assertThat(seededD).as("seeding D's reviews").isEqualTo(200);
        assertThat(seededE).as("seeding E's reviews").isEqualTo(200);
        fixtures.awaitCard(e.slug(), card -> BenchmarkFixtures.reviewCount(card) == 3, "reviewCount 3 after seeding");
        fixtures.awaitCard(d.slug(), card -> BenchmarkFixtures.reviewCount(card) == 2, "reviewCount 2 after seeding");
        golden.observe("1 E after seeding", fixtures.card(e.slug()));

        int swept = fixtures.sweepReviews(e.id());
        golden.observe("2 sweeping answered", swept);
        assertThat(swept).as("sweeping E's reviews").isEqualTo(200);
        fixtures.awaitCard(e.slug(), card -> BenchmarkFixtures.reviewCount(card) == 0, "reviewCount 0 after the sweep");
        golden.observe("3 E after the sweep", fixtures.card(e.slug()));
        golden.observe("3 D untouched by E's sweep", fixtures.card(d.slug()));
        golden.check();
    }
}
