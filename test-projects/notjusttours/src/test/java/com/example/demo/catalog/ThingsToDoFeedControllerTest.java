package com.example.demo.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.catalog.internal.domain.live.SocialProof;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.inputs.Email;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Things to do feed export: Google's product-feed shape from a real seeded live excursion — snapshot
 * metadata, localized texts, landing page, per-person price, duration — and, as everywhere on
 * {@code /api/admin/**}, nothing below ROLE_ADMIN gets it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ThingsToDoFeedControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    LiveExcursionRepository liveRepository;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email(role.name().toLowerCase() + "@example.com"), "Feed Admin", role,
                null, false));
    }

    @Test
    void feedCarriesTheLiveCatalogInGooglesShapeAndOnlyForAdmins() throws Exception {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Feed Sample Cruise", Language.GERMAN, "Feed-Beispielfahrt")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        UUID id = queries.bySlug("feed-sample-cruise").orElseThrow().id();
        liveRepository.save(LiveExcursion.create(id, "feed-sample-cruise", ExcursionType.SHARED,
                TransferRequirement.OPTIONAL, ConfirmationMode.INSTANT,
                FromPrice.of(new BigDecimal("79.50"), Currency.EUR), new BigDecimal("79.50"),
                List.of("2099-12-31"), SocialProof.none()));
        em.flush();

        mockMvc.perform(get("/api/admin/feeds/things-to-do")
                        .header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.feed_metadata.total_shards_count").value(1))
                .andExpect(jsonPath("$.feed_metadata.processing_instruction").value("PROCESS_AS_COMPLETE_SNAPSHOT"))
                .andExpect(jsonPath("$.products.length()").value(1))
                .andExpect(jsonPath("$.products[0].id").value("feed-sample-cruise"))
                .andExpect(jsonPath("$.products[0].title.localized_texts[?(@.language_code=='en')].text")
                        .value("Feed Sample Cruise"))
                .andExpect(jsonPath("$.products[0].title.localized_texts[?(@.language_code=='de')].text")
                        .value("Feed-Beispielfahrt"))
                // no real reviews seeded → the genuine-only rule keeps rating out entirely
                .andExpect(jsonPath("$.products[0].rating").doesNotExist())
                .andExpect(jsonPath("$.products[0].options[0].landing_page.url")
                        .value(org.hamcrest.Matchers.endsWith("/excursions/feed-sample-cruise")))
                .andExpect(jsonPath("$.products[0].options[0].price_options[0].price.currency_code").value("EUR"))
                .andExpect(jsonPath("$.products[0].options[0].price_options[0].fees_and_taxes_included").value(true));

        mockMvc.perform(get("/api/admin/feeds/things-to-do")
                        .header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/feeds/things-to-do"))
                .andExpect(status().isUnauthorized());
    }
}
