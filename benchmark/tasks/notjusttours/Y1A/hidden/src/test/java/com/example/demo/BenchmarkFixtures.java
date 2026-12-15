package com.example.demo;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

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
 * The fixture of Y1's behaviour tests: sellable excursions whose live card the storefront shows, the admin
 * curation endpoint under test, and the public reads that observe the card. The curation is reached only through
 * its HTTP path, so the tests name no class a solution may move or rename; excursions and commercials are built
 * through catalog's own domain and use cases, which the extraction does not need to touch.
 *
 * <p>An excursion is sellable when it is published and has a schedule and a price rule within the next 90 days;
 * only then does a recompute keep its live row. The card is read at {@code /api/public/live-excursions/<slug>}.
 */
final class BenchmarkFixtures {
    static final Duration WAIT = Duration.ofSeconds(20);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final MockMvc mockMvc;
    private final EntityManager em;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;
    private final OpenScheduleUseCase openSchedule;
    private final IntroducePriceRuleUseCase introducePriceRule;
    private final String adminToken;
    private final String customerToken;
    private final List<UUID> created = new ArrayList<>();

    BenchmarkFixtures(MockMvc mockMvc, TokenService tokenService, EntityManager em,
            PlatformTransactionManager transactions, ApplicationEventPublisher events,
            OpenScheduleUseCase openSchedule, IntroducePriceRuleUseCase introducePriceRule) {
        this.mockMvc = mockMvc;
        this.em = em;
        this.tx = new TransactionTemplate(transactions);
        this.events = events;
        this.openSchedule = openSchedule;
        this.introducePriceRule = introducePriceRule;
        this.adminToken = token(tokenService, Role.ADMIN);
        this.customerToken = token(tokenService, Role.CUSTOMER);
    }

    private static String token(TokenService tokenService, Role role) {
        UUID user = UUID.randomUUID();
        return "Bearer " + tokenService.issue(new AuthenticatedUser(user,
                new Email("benchmark-" + user + "@example.com"), "Benchmark", role, null, false));
    }

    /** An excursion on the storefront: its id and the slug of its card. */
    record Live(UUID id, String slug) {
    }

    /**
     * A published excursion with a daily 09:00 departure of 20 seats and an adult price from a month ahead,
     * made live by the recompute a commercials event triggers; returns once its card answers 200.
     */
    Live sellableExcursion(String name) throws Exception {
        UUID id = excursion(name, true);
        tx.executeWithoutResult(status -> {
            openSchedule.execute(new OpenScheduleUseCase.Command(id, new ScheduleInput(
                    PatternKind.DAILY, Set.of(), 1, List.of(), null, null,
                    List.of("09:00"), CapacityKind.PER_DEPARTURE, 20, null, null)));
            introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(id,
                    new PriceRuleInput("50.00", List.of(), LocalDate.now().plusDays(30), null, null, null, List.of(), 0)));
        });
        publish(new CommercialsEvent.Changed(id));
        String slug = slugOf(id);
        awaitCard(slug, card -> Integer.valueOf(200).equals(card.get("status")), "the card answers 200");
        return new Live(id, slug);
    }

    /** A draft excursion that is not on the storefront (curation must work for it too). */
    UUID draftExcursion(String name) {
        return excursion(name, false);
    }

    private final Map<UUID, String> slugs = new LinkedHashMap<>();

    private UUID excursion(String name, boolean published) {
        String title = name + " " + UUID.randomUUID().toString().substring(0, 8);
        UUID id = tx.execute(status -> {
            Excursion excursion = Excursion.builder(
                            new Translated<>(Map.of(Language.ENGLISH, title)),
                            ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                            Currency.EUR)
                    .build();
            if (published) {
                excursion.submitForReview();
                excursion.publish("benchmark");
            }
            em.persist(excursion);
            em.flush();
            return excursion.id();
        });
        created.add(id);
        slugs.put(id, title.toLowerCase().replace(' ', '-'));
        return id;
    }

    private String slugOf(UUID id) {
        return slugs.get(id);
    }

    /** Publishes an event the way a module does: in a transaction, so listeners run after its commit. */
    void publish(Object event) {
        tx.executeWithoutResult(status -> events.publishEvent(event));
    }

    /**
     * The live card as the storefront shows it: the status, and for a 200 the excursion's type and the three
     * social-proof figures. The average is kept as the API writes it ("4.7"), null while there is none.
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
                    ? null : new java.math.BigDecimal(live.path("averageRating").asText()).stripTrailingZeros().toPlainString());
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

    /** Who calls the curation endpoint. */
    enum Caller {
        ADMIN, CUSTOMER, NOBODY
    }

    /** GET of the curation, as the given caller. */
    Map<String, Object> getCuration(UUID excursionId, Caller caller) throws Exception {
        return answer(mockMvc.perform(as(caller, get(curationPath(excursionId)))).andReturn());
    }

    /** PUT of the curation with a raw JSON body, as the given caller. */
    Map<String, Object> putCuration(UUID excursionId, String json, Caller caller) throws Exception {
        return answer(mockMvc.perform(as(caller, put(curationPath(excursionId)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)).andReturn());
    }

    private static String curationPath(UUID excursionId) {
        return "/api/admin/excursions/" + excursionId + "/social-proof";
    }

    /**
     * An answer reduced to what P4 compares: the status always, the JSON body only for a 2xx answer (an error
     * body may differ between correct solutions).
     */
    private static Map<String, Object> answer(MvcResult result) throws Exception {
        Map<String, Object> seen = new LinkedHashMap<>();
        int status = result.getResponse().getStatus();
        seen.put("status", status);
        if (status >= 200 && status < 300) {
            String body = result.getResponse().getContentAsString();
            Object value = body.isBlank() ? null : JSON.readValue(body, Object.class);
            seen.put("body", value);
        }
        return seen;
    }

    /** Seeds admin reviews for the excursion through the admin API; returns the status (200 when seeded). */
    int seedReviews(UUID excursionId, int count, double averageRating) throws Exception {
        return mockMvc.perform(as(Caller.ADMIN, post("/api/admin/reviews/seed"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"excursionId\":\"" + excursionId + "\",\"count\":" + count
                                + ",\"averageRating\":" + averageRating + "}"))
                .andReturn().getResponse().getStatus();
    }

    private <B extends MockHttpServletRequestBuilder> B as(Caller caller, B request) {
        if (caller == Caller.ADMIN) {
            request.header("Authorization", adminToken);
        } else if (caller == Caller.CUSTOMER) {
            request.header("Authorization", customerToken);
        }
        // The CSRF pair always, so a refusal is about who calls, not about the token.
        request.cookie(new Cookie("XSRF-TOKEN", "benchmark")).header("X-XSRF-TOKEN", "benchmark");
        return request;
    }

    /**
     * The tables that carry an excursion id and may hold rows of the fixture's excursions, children first. A
     * solution may rename the curation table; a table that does not exist is skipped.
     */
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
                        if (!tableExists(table)) {
                            continue;
                        }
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

    /** Whether a table of that name exists in the current schema. */
    boolean tableExists(String table) {
        Object found = em.createNativeQuery("select to_regclass(:name) is not null").setParameter("name", table)
                .getSingleResult();
        return Boolean.TRUE.equals(found);
    }

    /** The columns of a table, sorted; empty when the table does not exist. */
    @SuppressWarnings("unchecked")
    List<String> columnsOf(String table) {
        return tx.execute(status -> (List<String>) em.createNativeQuery(
                        "select column_name from information_schema.columns where table_schema = current_schema()"
                                + " and table_name = :name order by column_name")
                .setParameter("name", table).getResultList());
    }

    static int count(Map<String, Object> card, String figure) {
        Object value = card.get(figure);
        return value instanceof Integer number ? number : -1;
    }
}
