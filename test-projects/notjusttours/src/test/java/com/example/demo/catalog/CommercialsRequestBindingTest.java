package com.example.demo.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.inputs.Email;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * JSON <em>binding</em> for the commercials write requests — the layer the use-case smoke tests skip.
 * Regression for the field bug where {@code IntroducePriceRuleRequest}/{@code OpenScheduleRequest}/
 * {@code LaunchOfferRequest} declared optional numbers as primitive {@code int}: Jackson refuses a missing
 * primitive creator argument, so the admin UI's minimal payloads (no {@code priority}, no {@code leadHours})
 * answered {@code 400 MALFORMED_REQUEST} before validation ever ran. Each test posts exactly the minimal
 * body the UI sends; a missing REQUIRED field must reach bean validation ({@code VALIDATION_FAILED}), never
 * die in deserialization.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CommercialsRequestBindingTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    private String adminToken() {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("bind@example.com"), "B", Role.ADMIN, null, false));
    }

    private MockHttpServletRequestBuilder postJson(String path, String body) {
        return post(path)
                .header("Authorization", adminToken())
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private UUID seed() {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Binding Test")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug("binding-test").orElseThrow().id();
    }

    @Test
    void priceRuleBindsWithoutOptionalPriority() throws Exception {
        UUID id = seed();
        mockMvc.perform(postJson("/api/admin/excursions/" + id + "/commercials/price-rules",
                        "{\"pricePerPerson\":\"23.00\",\"startFrom\":\"2099-01-01\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ruleId").isNotEmpty());
    }

    @Test
    void scheduleBindsWithoutOptionalWindowFields() throws Exception {
        UUID id = seed();
        mockMvc.perform(postJson("/api/admin/excursions/" + id + "/commercials/schedules",
                        "{\"pattern\":\"DAILY\",\"startTimes\":[\"08:00\"],\"capacity\":\"PER_DEPARTURE\",\"seats\":30}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scheduleId").isNotEmpty());
    }

    @Test
    void offerBindsWithoutOptionalNumbers() throws Exception {
        UUID id = seed();
        mockMvc.perform(postJson("/api/admin/excursions/" + id + "/commercials/offers",
                        "{\"kind\":\"FIXED_PRICE\",\"amount\":\"30.00\",\"startFrom\":\"2099-01-01\","
                                + "\"startTill\":\"2099-12-31\",\"bookingFrom\":\"2098-01-01\",\"bookingTill\":\"2099-12-31\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.offerId").isNotEmpty());
    }

    @Test
    void missingRequiredFieldsReachValidationNotDeserializationFailure() throws Exception {
        UUID id = seed();
        // An empty body binds (all fields optional at the JSON layer) and fails VALIDATION, not reading.
        mockMvc.perform(postJson("/api/admin/excursions/" + id + "/commercials/price-rules", "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(postJson("/api/admin/excursions/" + id + "/commercials/schedules", "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(postJson("/api/admin/excursions/" + id + "/commercials/offers", "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
}
