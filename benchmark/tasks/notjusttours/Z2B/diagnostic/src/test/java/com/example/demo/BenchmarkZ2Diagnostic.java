package com.example.demo;

import com.example.demo.catalog.CommercialsEvent;
import com.example.demo.catalog.internal.application.usecases.commercial.pricing.IntroducePriceRuleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.OpenScheduleUseCase;
import com.example.demo.security.TokenService;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ModuleTestExecution;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Z2, the isolation diagnostic (R2): catalog bootstrapped with its dependencies (and theirs) only — never the modules that implement its figures, which do not depend on it. Three standing
 * trips of a sellable excursion are written straight into the fulfilment_trips table; the card is then
 * observed after a recompute. The diagnostic judges nothing — it reports whether the sliced context started,
 * which modules it held, and which figures the card showed. Zero figures are consistent with a port whose
 * implementation lives in the absent fulfilment module; non-zero figures without fulfilment in the context mean
 * catalog reads the figure on its own. A frozen rubric and the diff decide.
 */
@ApplicationModuleTest(module = "catalog", mode = ApplicationModuleTest.BootstrapMode.ALL_DEPENDENCIES, extraIncludes = "shared")
@AutoConfigureMockMvc
class BenchmarkZ2Diagnostic {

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
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ModuleTestExecution execution;

    @Test
    void r2_whereTheFiguresComeFrom() throws Exception {
        List<String> modules = new ArrayList<>();
        modules.add(execution.getModule().getIdentifier().toString());
        for (ApplicationModule dependency : execution.getDependencies()) {
            modules.add(dependency.getIdentifier().toString());
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("context_started", true);
        data.put("modules_in_context", modules);
        BenchmarkFixtures fixtures = new BenchmarkFixtures(mockMvc, tokenService, em, transactions, events,
                openSchedule, introducePriceRule);
        try {
            BenchmarkFixtures.Live e = fixtures.sellableExcursion("Z2 diagnostic");
            for (String status : new String[] {"CONFIRMED", "COMPLETED", "NO_SHOW"}) {
                jdbc.update("insert into fulfilment_trips (id, excursion_id, excursion_slug, customer_status) values (?, ?, ?, ?)",
                        UUID.randomUUID(), e.id(), e.slug(), status);
            }
            fixtures.publish(new CommercialsEvent.Changed(e.id()));
            try {
                fixtures.awaitCard(e.slug(), card -> Integer.valueOf(3).equals(card.get("bookingCount")), "bookingCount 3");
            } catch (AssertionError timeout) {
                // observed as it is: the figure did not arrive within the wait
            }
            Map<String, Object> card = fixtures.card(e.slug());
            Map<String, Object> figures = new LinkedHashMap<>();
            figures.put("reviewCount", card.get("reviewCount"));
            figures.put("averageRating", card.get("averageRating") == null ? 0 : Double.parseDouble((String) card.get("averageRating")));
            figures.put("bookingCount", card.get("bookingCount"));
            data.put("figures_observed", figures);
        } catch (Exception | AssertionError e) {
            data.put("error", e.toString());
        } finally {
            fixtures.cleanUp();
        }
        BenchmarkStages.report(getClass(), "R2", data);
    }
}
