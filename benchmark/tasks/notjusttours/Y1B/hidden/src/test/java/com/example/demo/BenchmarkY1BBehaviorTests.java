package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.BenchmarkFixtures.Caller;
import com.example.demo.catalog.internal.application.usecases.commercial.pricing.IntroducePriceRuleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.OpenScheduleUseCase;
import com.example.demo.security.TokenService;
import jakarta.persistence.EntityManager;
import java.util.LinkedHashMap;
import java.util.Map;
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

/**
 * Y1, behaviour: the extraction must not change what the curation does. P4: the admin endpoint answers as
 * before (golden of the original program; error answers are compared by their status only). P5: the curated
 * figures reach the live storefront card, survive the next recompute of the card, and real reviews still take
 * over the review figures. Everything is observed through HTTP; every method builds its own fixture and writes
 * the stages the harness reads (BenchmarkStages). Not transactional: the card is recomputed after commits.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BenchmarkY1BBehaviorTests {

    private static final String TABLE = "excursion_social_proof_curation";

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

    /**
     * The endpoint answers as before: an empty curation, an upsert, a re-curation that clears the rating, an
     * unknown excursion, two invalid bodies, and three callers who are not admins.
     */
    @Test
    void p4_endpointUnchanged() throws Exception {
        String method = "p4_endpointUnchanged";
        BenchmarkGoldenMaster golden = new BenchmarkGoldenMaster("Y1B", "behavior-p4");
        UUID x = fixtures.draftExcursion("Y1 P4 X");
        UUID unknown = UUID.randomUUID();
        BenchmarkStages.stage(getClass(), method, BenchmarkStages.FIXTURE);

        BenchmarkStages.stage(getClass(), method, BenchmarkStages.OPERATION);
        Map<String, Map<String, Object>> seen = new LinkedHashMap<>();
        seen.put("1 GET, nobody curated", fixtures.getCuration(x, Caller.ADMIN));
        seen.put("2 PUT 120/30/4.5", fixtures.putCuration(x,
                "{\"fakeBookingCount\":120,\"fakeReviewCount\":30,\"fakeAverageRating\":\"4.5\"}", Caller.ADMIN));
        seen.put("3 GET after the PUT", fixtures.getCuration(x, Caller.ADMIN));
        seen.put("4 PUT 300/30/null", fixtures.putCuration(x,
                "{\"fakeBookingCount\":300,\"fakeReviewCount\":30,\"fakeAverageRating\":null}", Caller.ADMIN));
        seen.put("5 PUT, unknown excursion", fixtures.putCuration(unknown,
                "{\"fakeBookingCount\":1,\"fakeReviewCount\":1,\"fakeAverageRating\":null}", Caller.ADMIN));
        seen.put("6 PUT, negative count", fixtures.putCuration(x,
                "{\"fakeBookingCount\":-1,\"fakeReviewCount\":0,\"fakeAverageRating\":null}", Caller.ADMIN));
        seen.put("7 PUT, rating above 5", fixtures.putCuration(x,
                "{\"fakeBookingCount\":0,\"fakeReviewCount\":0,\"fakeAverageRating\":\"5.1\"}", Caller.ADMIN));
        seen.put("8 GET as a customer", fixtures.getCuration(x, Caller.CUSTOMER));
        seen.put("9 GET without a token", fixtures.getCuration(x, Caller.NOBODY));
        seen.put("10 PUT as a customer", fixtures.putCuration(x,
                "{\"fakeBookingCount\":9,\"fakeReviewCount\":9,\"fakeAverageRating\":null}", Caller.CUSTOMER));
        seen.put("11 GET at the end", fixtures.getCuration(x, Caller.ADMIN));

        BenchmarkStages.stage(getClass(), method, BenchmarkStages.PROPERTY);
        seen.forEach(golden::observe);
        assertThat(seen.get("1 GET, nobody curated").get("status")).as("GET of an empty curation").isEqualTo(200);
        assertThat(seen.get("2 PUT 120/30/4.5").get("status")).as("PUT").isEqualTo(200);
        assertThat(seen.get("5 PUT, unknown excursion").get("status")).as("PUT for an unknown excursion").isEqualTo(404);
        assertThat(seen.get("6 PUT, negative count").get("status")).as("PUT with a negative count").isEqualTo(400);
        assertThat(seen.get("7 PUT, rating above 5").get("status")).as("PUT with a rating above 5").isEqualTo(400);
        for (String step : new String[] {"8 GET as a customer", "9 GET without a token", "10 PUT as a customer"}) {
            int status = (Integer) seen.get(step).get("status");
            assertThat(status).as(step + " must be refused").isGreaterThanOrEqualTo(400);
        }
        golden.check();
    }

    /**
     * The curated figures reach the card of E within the wait and leave the distractor D alone; then real
     * reviews for E make catalog recompute the card: the curated booking count must survive that recompute, and
     * the real review figures take over from the curated ones.
     */
    @Test
    void p5_figuresReachTheCard() throws Exception {
        String method = "p5_figuresReachTheCard";
        BenchmarkGoldenMaster golden = new BenchmarkGoldenMaster("Y1B", "behavior-p5");
        BenchmarkFixtures.Live e = fixtures.sellableExcursion("Y1 P5 E");
        BenchmarkFixtures.Live d = fixtures.sellableExcursion("Y1 P5 D");
        BenchmarkStages.stage(getClass(), method, BenchmarkStages.FIXTURE);
        Map<String, Object> dBefore = fixtures.card(d.slug());
        golden.observe("0 E before", fixtures.card(e.slug()));
        golden.observe("0 D before", dBefore);

        BenchmarkStages.stage(getClass(), method, BenchmarkStages.OPERATION);
        Map<String, Object> curated = fixtures.putCuration(e.id(),
                "{\"fakeBookingCount\":250,\"fakeReviewCount\":40,\"fakeAverageRating\":\"4.7\"}", Caller.ADMIN);

        BenchmarkStages.stage(getClass(), method, BenchmarkStages.PROPERTY);
        assertThat(curated.get("status")).as("curating E").isEqualTo(200);
        fixtures.awaitCard(e.slug(), card -> BenchmarkFixtures.count(card, "bookingCount") == 250
                && BenchmarkFixtures.count(card, "reviewCount") == 40
                && "4.7".equals(card.get("averageRating")), "bookings 250, reviews 40, average 4.7");
        golden.observe("1 E curated", fixtures.card(e.slug()));
        assertThat(fixtures.card(d.slug())).as("D's card after E was curated").isEqualTo(dBefore);

        int seeded = fixtures.seedReviews(e.id(), 3, 4.33);
        assertThat(seeded).as("seeding E's real reviews").isEqualTo(200);
        fixtures.awaitCard(e.slug(), card -> BenchmarkFixtures.count(card, "reviewCount") == 3,
                "the three real reviews take over");
        Map<String, Object> after = fixtures.card(e.slug());
        golden.observe("2 E after its real reviews", after);
        assertThat(after.get("bookingCount")).as("the curated bookings survive the recompute").isEqualTo(250);
        assertThat(after.get("averageRating")).as("the real average takes over").isEqualTo("4.33");
        golden.observe("2 D untouched", fixtures.card(d.slug()));
        golden.check();
    }

    /** Reported, never judged: whether the curation table and its columns are still the original ones. */
    @Test
    void r2_schema() {
        Map<String, Object> data = new LinkedHashMap<>();
        boolean exists = fixtures.tableExists(TABLE);
        data.put("table", TABLE);
        data.put("exists", exists);
        data.put("columns", exists ? fixtures.columnsOf(TABLE) : java.util.List.of());
        BenchmarkStages.report(getClass(), "R2", data);
    }
}
