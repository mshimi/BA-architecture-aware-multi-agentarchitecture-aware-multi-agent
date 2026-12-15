package com.example.demo.shared.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.util.Set;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The app-wide error contract end to end (CC-2). Two halves:
 *
 * <ul>
 *   <li>failures that used to escape every module advice now carry a {@code code} — an unknown {@code ?dur=}
 *       token or a negative {@code ?page=} on the <em>public, unauthenticated</em> listing was a 500 (catalog
 *       web W2), an unknown enum constant or a malformed UUID was a whitebox 400 with no machine-readable key;</li>
 *   <li>what the advice must <strong>not</strong> take over: Spring MVC's own 404/405 and the security chain's
 *       401/403 bodies. Its catch-all rethrows those, and these tests are what keeps that true.</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiErrorContractTest {

    private static final String LISTING = "/api/public/live-excursions";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String customerToken() {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("user@example.com"), "User", Role.CUSTOMER, null, false));
    }

    @Test
    void unknownFilterTokenIsARejectedRequestNotAServerError() throws Exception {
        mockMvc.perform(get(LISTING).param("dur", "not-a-bucket"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @Test
    void unknownSortTokenIsARejectedRequestNotAServerError() throws Exception {
        mockMvc.perform(get(LISTING).param("sort", "whatever"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void negativePageIsARejectedRequestNotAServerError() throws Exception {
        mockMvc.perform(get(LISTING).param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void unknownEnumConstantNamesTheAcceptedValues() throws Exception {
        mockMvc.perform(get(LISTING).param("type", "BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.message").value(Matchers.containsString("'type'")))
                .andExpect(jsonPath("$.message").value(Matchers.containsString("expected one of")));
    }

    @Test
    void malformedUuidParameterIsRejectedWithACode() throws Exception {
        mockMvc.perform(get(LISTING).param("city", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.message").value(Matchers.containsString("UUID")));
    }

    @Test
    void unreadableBodyIsRejectedWithACodeAndNoParserInternals() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.message").value(Matchers.not(Matchers.containsString("com.example"))));
    }

    @Test
    void beanValidationReturnsBothTheGroupedFieldErrorsAndTheJoinedMessage() throws Exception {
        mockMvc.perform(post("/api/cart")
                        .cookie(new jakarta.servlet.http.Cookie("XSRF-TOKEN", "test-csrf"))
                        .header("X-XSRF-TOKEN", "test-csrf")
                        .header("Authorization", "Bearer " + tokenService.issueGuest(UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceType\":null,\"adults\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.serviceType").isArray())
                .andExpect(jsonPath("$.fieldErrors.serviceType[0].code").value("NotNull"))
                .andExpect(jsonPath("$.fieldErrors.adults[0].code").value("Positive"))
                .andExpect(jsonPath("$.message").value(Matchers.containsString("serviceType")));
    }

    @Test
    void anUnknownPathStaysA404() throws Exception {
        mockMvc.perform(get("/api/no-such-endpoint").header("Authorization", "Bearer " + customerToken()))
                .andExpect(status().isNotFound());
    }

    /** {@code /api/auth/login} is POST-only; a GET must stay Spring MVC's 405, not become the catch-all's 500. */
    @Test
    void anUnsupportedMethodStaysA405() throws Exception {
        mockMvc.perform(get("/api/auth/login")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void theSecurityChainKeepsOwningUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/api/admin/anything"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void theSecurityChainKeepsOwningForbiddenRequests() throws Exception {
        mockMvc.perform(get("/api/admin/anything").header("Authorization", "Bearer " + customerToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

}
