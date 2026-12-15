package com.example.demo;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.example.demo.catalog.CommercialsEvent;
import com.example.demo.catalog.internal.application.usecases.commercial.pricing.IntroducePriceRuleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.OpenScheduleUseCase;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.inputs.Email;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The fixture of the behaviour tests: sellable excursions whose live card the storefront shows, the admin calls
 * that move the real figures (seeding and sweeping reviews, changing the type), and the public reads that
 * observe them. Everything is observed through the public and admin HTTP API, so the tests name no class of
 * catalog, review, fulfilment or excursionseats a repair could rename; the fixture itself builds excursions and
 * commercials through catalog's own domain and use cases, which no cycle repair needs to touch.
 *
 * <p>An excursion is sellable when it is published and has a schedule and a price rule within the next 90
 * days; only then does a recompute keep its live row. The card is read at {@code /api/public/live-excursions/<slug>}.
 */
final class BenchmarkFixtures {
    static final Duration WAIT = Duration.ofSeconds(20);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final MockMvc mockMvc;
    private final TokenService tokenService;
    private final EntityManager em;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;
    private final OpenScheduleUseCase openSchedule;
    private final IntroducePriceRuleUseCase introducePriceRule;
    private final String adminToken;
    private final List<UUID> created = new ArrayList<>();

    BenchmarkFixtures(MockMvc mockMvc, TokenService tokenService, EntityManager em,
            PlatformTransactionManager transactions, ApplicationEventPublisher events,
            OpenScheduleUseCase openSchedule, IntroducePriceRuleUseCase introducePriceRule) {
        this.mockMvc = mockMvc;
        this.tokenService = tokenService;
        this.em = em;
        this.tx = new TransactionTemplate(transactions);
        this.events = events;
        this.openSchedule = openSchedule;
        this.introducePriceRule = introducePriceRule;
        UUID admin = UUID.randomUUID();
        this.adminToken = "Bearer " + tokenService.issue(new AuthenticatedUser(admin,
                new Email("benchmark-" + admin + "@example.com"), "Benchmark", Role.ADMIN, null, false));
    }

    /** An excursion on the storefront: its id and the slug of its card. */
    record Live(UUID id, String slug) {
    }

    /**
     * A published excursion with a daily 09:00 departure of 20 seats and an adult price from a month ahead,
     * made live by the recompute a commercials event triggers; returns once its card answers 200.
     */
    Live sellableExcursion(String name) throws Exception {
        String title = name + " " + UUID.randomUUID().toString().substring(0, 8);
        UUID id = tx.execute(status -> {
            Excursion excursion = Excursion.builder(
                            new Translated<>(Map.of(Language.ENGLISH, title)),
                            ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                            Currency.EUR)
                    .build();
            excursion.submitForReview();
            excursion.publish("benchmark");
            em.persist(excursion);
            em.flush();
            return excursion.id();
        });
        created.add(id);
        tx.executeWithoutResult(status -> {
            openSchedule.execute(new OpenScheduleUseCase.Command(id, new ScheduleInput(
                    PatternKind.DAILY, Set.of(), 1, List.of(), null, null,
                    List.of("09:00"), CapacityKind.PER_DEPARTURE, 20, null, null)));
            introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(id,
                    new PriceRuleInput("50.00", List.of(), LocalDate.now().plusDays(30), null, null, null, List.of(), 0)));
        });
        publish(new CommercialsEvent.Changed(id));
        String slug = title.toLowerCase().replace(' ', '-');
        awaitCard(slug, card -> Integer.valueOf(200).equals(card.get("status")), "the card answers 200");
        return new Live(id, slug);
    }

    /** Publishes an event the way a module does: in a transaction, so listeners run after its commit. */
    void publish(Object event) {
        tx.executeWithoutResult(status -> events.publishEvent(event));
    }

    /**
     * The live card as the storefront shows it: the status, and for a 200 the excursion's type and the three
     * social-proof figures. The average is kept as the API writes it ("4.33"), null while unrated.
     */
    Map<String, Object> card(String slug) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/public/live-excursions/" + slug)).andReturn();
        Map<String, Object> seen = new LinkedHashMap<>();
        seen.put("status", result.getResponse().getStatus());
        if (result.getResponse().getStatus() == 200) {
            JsonNode body = JSON.readTree(result.getResponse().getContentAsString());
            seen.put("type", body.path("type").asText());
            JsonNode live = body.path("live");
            seen.put("reviewCount", live.path("reviewCount").asInt());
            seen.put("averageRating", live.path("averageRating").isMissingNode() || live.path("averageRating").isNull()
                    ? null : live.path("averageRating").asText());
            seen.put("bookingCount", live.path("bookingCount").asInt());
        }
        return seen;
    }

    /**
     * Waits until the card fulfils the condition, polling every half second for at most {@link #WAIT}. On a
     * timeout it fails with the phrase the harness knows ("did not reach the expected state within"), so the
     * evaluation can tell a timeout from a wrong value.
     */
    void awaitCard(String slug, Predicate<Map<String, Object>> condition, String expected) throws Exception {
        long deadline = System.currentTimeMillis() + WAIT.toMillis();
        Map<String, Object> card = card(slug);
        while (!condition.test(card)) {
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("the card of " + slug + " did not reach the expected state within "
                        + WAIT.toSeconds() + " s (" + expected + "); it shows " + card);
            }
            Thread.sleep(500);
            card = card(slug);
        }
    }

    /** Seeds admin reviews for the excursion through the admin API; returns the status (200 when seeded). */
    int seedReviews(UUID excursionId, int count, double averageRating) throws Exception {
        return mockMvc.perform(asAdmin(post("/api/admin/reviews/seed"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"excursionId\":\"" + excursionId + "\",\"count\":" + count
                                + ",\"averageRating\":" + averageRating + "}"))
                .andReturn().getResponse().getStatus();
    }

    /** Sweeps the excursion's seeded reviews through the admin API; returns the status. */
    int sweepReviews(UUID excursionId) throws Exception {
        return mockMvc.perform(asAdmin(delete("/api/admin/reviews/seed/excursions/" + excursionId)))
                .andReturn().getResponse().getStatus();
    }

    /** Changes the excursion's type through the admin API; returns the status and, for a refusal, its code. */
    Map<String, Object> changeType(UUID excursionId, String type) throws Exception {
        MvcResult result = mockMvc.perform(asAdmin(patch("/api/admin/excursions/" + excursionId + "/type"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"" + type + "\"}"))
                .andReturn();
        Map<String, Object> seen = new LinkedHashMap<>();
        seen.put("status", result.getResponse().getStatus());
        String body = result.getResponse().getContentAsString();
        if (!body.isBlank()) {
            JsonNode node = JSON.readTree(body);
            if (node.has("code")) {
                seen.put("code", node.path("code").asText());
            }
        }
        return seen;
    }

    private <B extends MockHttpServletRequestBuilder> B asAdmin(B request) {
        request.header("Authorization", adminToken)
                .cookie(new Cookie("XSRF-TOKEN", "benchmark"))
                .header("X-XSRF-TOKEN", "benchmark");
        return request;
    }

    /** The tables that carry an excursion id and may hold rows of the fixture's excursions, children first. */
    private static final List<String> TABLES_BY_EXCURSION = List.of(
            "reviews", "excursion_seat_holds", "excursion_seat_reservations", "fulfilment_trips", "fulfilment_trips_aud",
            "live_excursions", "excursion_price_rules", "excursion_schedules", "excursion_commercial_configs",
            "excursion_offers", "excursion_stop_sales", "excursion_social_proof_curation", "excursion_visits");

    /**
     * Deletes everything the fixture's excursions left behind, so that the project's own tests, which count
     * rows across the whole database, see the database they expect. Retried for a while: a listener may still
     * be writing a live row after the test's last request.
     */
    void cleanUp() throws Exception {
        if (created.isEmpty()) {
            return;
        }
        long deadline = System.currentTimeMillis() + WAIT.toMillis();
        while (true) {
            try {
                tx.executeWithoutResult(status -> {
                    for (String table : TABLES_BY_EXCURSION) {
                        em.createNativeQuery("delete from " + table + " where excursion_id in (:ids)")
                                .setParameter("ids", created).executeUpdate();
                    }
                    em.createNativeQuery("delete from excursions where id in (:ids)").setParameter("ids", created).executeUpdate();
                });
                created.clear();
                return;
            } catch (RuntimeException e) {
                if (System.currentTimeMillis() > deadline) {
                    throw e;
                }
                Thread.sleep(500);
            }
        }
    }

    static int reviewCount(Map<String, Object> card) {
        Object value = card.get("reviewCount");
        return value instanceof Integer count ? count : -1;
    }
}
