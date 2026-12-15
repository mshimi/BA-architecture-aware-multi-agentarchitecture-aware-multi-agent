package com.example.demo.promocode;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web tests for the promo-code admin API: admin gating, single create (custom + generated values),
 * duplicate handling, batch generation with the print endpoints, the filtered listing, deactivation and
 * the error-code mapping. Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PromoCodeAdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("admin@example.com"), "Admin", role, null, false));
    }

    private String adminAuth() {
        return "Bearer " + tokenFor(Role.ADMIN);
    }

    private <B extends org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B b) {
        return b.header("Authorization", adminAuth())
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    private UUID createPromoter(String name) throws Exception {
        MvcResult result = mockMvc.perform(asAdmin(post("/api/admin/street-promoters"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/promo-codes").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsACustomCodeOnceAndConflictsOnTheDuplicate() throws Exception {
        mockMvc.perform(asAdmin(post("/api/admin/promo-codes"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"summer-25\",\"percentage\":25}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("SUMMER-25"));

        mockMvc.perform(asAdmin(post("/api/admin/promo-codes"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"SUMMER-25\",\"percentage\":10}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_CODE"));
    }

    @Test
    void createsAGeneratedCodeWhenNoValueIsGiven() throws Exception {
        MvcResult result = mockMvc.perform(asAdmin(post("/api/admin/promo-codes"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"percentage\":15}"))
                .andExpect(status().isCreated())
                .andReturn();
        String code = JsonPath.read(result.getResponse().getContentAsString(), "$.code");
        org.assertj.core.api.Assertions.assertThat(code).matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{8}");
    }

    @Test
    void generatesABatchAndServesItForPrinting() throws Exception {
        UUID promoterId = createPromoter("Sam Street");

        MvcResult result = mockMvc.perform(asAdmin(post("/api/admin/promo-codes/batch"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"partnerId\":\"" + promoterId + "\",\"count\":5,\"percentage\":10,"
                                + "\"maxRedemptions\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codes.length()").value(5))
                .andExpect(jsonPath("$.codes[0].partnerName").value("Sam Street"))
                .andReturn();
        String batchId = JsonPath.read(result.getResponse().getContentAsString(), "$.batchId");

        // The print endpoint returns the same batch; the partner filter lists the worker's codes.
        mockMvc.perform(get("/api/admin/promo-codes/batches/" + batchId).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codes.length()").value(5));
        mockMvc.perform(get("/api/admin/promo-codes?partnerId=" + promoterId).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.items[0].maxRedemptions").value(1));
    }

    @Test
    void batchGenerationValidatesThePartner() throws Exception {
        mockMvc.perform(asAdmin(post("/api/admin/promo-codes/batch"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"partnerId\":\"" + UUID.randomUUID() + "\",\"count\":5,\"percentage\":10}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PARTNER_NOT_FOUND"));
    }

    @Test
    void anUnknownSupplierReferenceIsRejected() throws Exception {
        mockMvc.perform(asAdmin(post("/api/admin/promo-codes"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"percentage\":15,\"supplierId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SUPPLIER_NOT_FOUND"));
    }

    @Test
    void anInvalidWindowIsABadRequest() throws Exception {
        mockMvc.perform(asAdmin(post("/api/admin/promo-codes"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"percentage\":15,\"travelFrom\":\"2026-09-01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_WINDOW"));
    }

    @Test
    void deactivatesOnceThenConflicts() throws Exception {
        MvcResult created = mockMvc.perform(asAdmin(post("/api/admin/promo-codes"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"GONE-25\",\"percentage\":25}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(JsonPath.read(created.getResponse().getContentAsString(), "$.id"));

        mockMvc.perform(asAdmin(post("/api/admin/promo-codes/" + id + "/deactivate")))
                .andExpect(status().isNoContent());
        mockMvc.perform(asAdmin(post("/api/admin/promo-codes/" + id + "/deactivate")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_DEACTIVATED"));

        mockMvc.perform(get("/api/admin/promo-codes/" + id).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }
}
