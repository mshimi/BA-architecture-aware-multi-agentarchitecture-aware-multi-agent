package com.example.demo.promocode;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
 * Web tests for the travel-agency + street-promoter admin APIs: admin gating, agency CRUD with the
 * nested worker sub-resource, the deactivated-agency rule, and the promoter surface backed by the same
 * partner model. Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TravelAgencyAdminControllerTest {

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

    private UUID createAgency(String name) throws Exception {
        MvcResult result = mockMvc.perform(asAdmin(post("/api/admin/travel-agencies"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"contactPerson\":\"Frau Sonne\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/travel-agencies").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void agencyCrudWithNestedWorkers() throws Exception {
        UUID agencyId = createAgency("Sunny Tours");

        // Add a worker, see it in the nested list and the agency detail + head-count.
        MvcResult worker = mockMvc.perform(asAdmin(post("/api/admin/travel-agencies/" + agencyId + "/workers"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Mona Worker\",\"phone\":\"+20 100\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID workerId = UUID.fromString(JsonPath.read(worker.getResponse().getContentAsString(), "$.id"));

        mockMvc.perform(get("/api/admin/travel-agencies/" + agencyId).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agency.name").value("Sunny Tours"))
                .andExpect(jsonPath("$.agency.workerCount").value(1))
                .andExpect(jsonPath("$.workers[0].name").value("Mona Worker"))
                .andExpect(jsonPath("$.workers[0].agencyName").value("Sunny Tours"))
                .andExpect(jsonPath("$.workers[0].type").value("AGENCY_WORKER"));

        // Update, then verify the list reflects it.
        mockMvc.perform(asAdmin(patch("/api/admin/travel-agencies/" + agencyId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sunny Tours GmbH\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/travel-agencies?active=true").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='Sunny Tours GmbH')]").exists());

        // Deactivate the worker, then the agency; a second agency deactivation conflicts.
        mockMvc.perform(asAdmin(post("/api/admin/travel-agencies/" + agencyId + "/workers/" + workerId + "/deactivate")))
                .andExpect(status().isNoContent());
        mockMvc.perform(asAdmin(post("/api/admin/travel-agencies/" + agencyId + "/deactivate")))
                .andExpect(status().isNoContent());
        mockMvc.perform(asAdmin(post("/api/admin/travel-agencies/" + agencyId + "/deactivate")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("AGENCY_DEACTIVATED"));
    }

    @Test
    void aWorkerCannotJoinADeactivatedAgency() throws Exception {
        UUID agencyId = createAgency("Fading Tours");
        mockMvc.perform(asAdmin(post("/api/admin/travel-agencies/" + agencyId + "/deactivate")))
                .andExpect(status().isNoContent());

        mockMvc.perform(asAdmin(post("/api/admin/travel-agencies/" + agencyId + "/workers"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Late Larry\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("AGENCY_DEACTIVATED"));
    }

    @Test
    void unknownAgencyIsNotFound() throws Exception {
        mockMvc.perform(get("/api/admin/travel-agencies/" + UUID.randomUUID() + "/workers")
                        .header("Authorization", adminAuth()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AGENCY_NOT_FOUND"));
    }

    @Test
    void streetPromotersHaveTheirOwnSurface() throws Exception {
        MvcResult created = mockMvc.perform(asAdmin(post("/api/admin/street-promoters"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sam Street\",\"note\":\"beach strip\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID promoterId = UUID.fromString(JsonPath.read(created.getResponse().getContentAsString(), "$.id"));

        mockMvc.perform(get("/api/admin/street-promoters?active=true").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='Sam Street')].type").value("STREET_PROMOTER"));

        mockMvc.perform(asAdmin(post("/api/admin/street-promoters/" + promoterId + "/deactivate")))
                .andExpect(status().isNoContent());
        mockMvc.perform(asAdmin(post("/api/admin/street-promoters/" + promoterId + "/deactivate")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PARTNER_DEACTIVATED"));
    }
}
