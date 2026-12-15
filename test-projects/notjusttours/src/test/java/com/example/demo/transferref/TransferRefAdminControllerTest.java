package com.example.demo.transferref;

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
 * Web tests for the transfer-review-point admin API: admin gating, the create / fetch / activate flow, the
 * route preview, and the error contract (409 on a slug clash, 404, and the 400s for a malformed route rule,
 * an unknown place type and a missing parameter). Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TransferRefAdminControllerTest {

    private static final String PATH = "/api/admin/transfer-review-points";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("admin@example.com"), "Admin", role, null, false));
    }

    private <B extends org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B b) {
        return b.header("Authorization", "Bearer " + tokenFor(Role.ADMIN))
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    private String adminAuth() {
        return "Bearer " + tokenFor(Role.ADMIN);
    }

    private UUID createReturningId(String body) throws Exception {
        MvcResult result = mockMvc.perform(asAdmin(post(PATH)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }

    @Test
    void adminEndpointsAreGated() throws Exception {
        mockMvc.perform(get(PATH).header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void createFetchAndActivate() throws Exception {
        UUID id = createReturningId("""
                {"label":{"ENGLISH":"Flight pickup"},"iconKey":"plane",
                 "routes":[{"start":"HOTEL","target":"AIRPORT"}]}""");

        mockMvc.perform(get(PATH + "/" + id).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("flight-pickup"))
                .andExpect(jsonPath("$.label.ENGLISH").value("Flight pickup"))
                .andExpect(jsonPath("$.iconKey").value("plane"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.routes[0].start").value("HOTEL"))
                .andExpect(jsonPath("$.routes[0].target").value("AIRPORT"));

        // Born inactive, so it resolves nowhere until activated.
        mockMvc.perform(get(PATH + "/for-route?start=HOTEL&target=AIRPORT").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(asAdmin(patch(PATH + "/" + id)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(PATH + "/for-route?start=HOTEL&target=AIRPORT").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slug").value("flight-pickup"));

        // Direction matters: the return leg asks different points.
        mockMvc.perform(get(PATH + "/for-route?start=AIRPORT&target=HOTEL").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void aGeneralPointResolvesForEveryRoute() throws Exception {
        UUID id = createReturningId("""
                {"label":{"ENGLISH":"Driver friendliness"},"routes":[{"start":null,"target":null}]}""");
        mockMvc.perform(asAdmin(patch(PATH + "/" + id)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":true}")).andExpect(status().isNoContent());

        mockMvc.perform(get(PATH + "/for-route?start=PORT&target=RESTAURANT").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slug").value("driver-friendliness"));
    }

    @Test
    void aDuplicateLabelConflicts() throws Exception {
        createReturningId("{\"label\":{\"ENGLISH\":\"Punctuality\"},\"routes\":[{\"start\":null,\"target\":null}]}");

        mockMvc.perform(asAdmin(post(PATH)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":{\"ENGLISH\":\"Punctuality\"},\"routes\":[]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_EXISTS"));
    }

    @Test
    void unknownIdIsNotFound() throws Exception {
        mockMvc.perform(get(PATH + "/" + UUID.randomUUID()).header("Authorization", adminAuth()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void aOneSidedRouteRuleFailsValidation() throws Exception {
        mockMvc.perform(asAdmin(post(PATH)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"label":{"ENGLISH":"Half a rule"},"routes":[{"start":"HOTEL","target":null}]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void forRouteRejectsAnUnknownPlaceTypeAndAMissingParameter() throws Exception {
        mockMvc.perform(get(PATH + "/for-route?start=NOPE&target=AIRPORT").header("Authorization", adminAuth()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        mockMvc.perform(get(PATH + "/for-route?start=HOTEL").header("Authorization", adminAuth()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_PARAMETER"));
    }
}
