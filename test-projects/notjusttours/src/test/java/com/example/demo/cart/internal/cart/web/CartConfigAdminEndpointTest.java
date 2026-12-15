package com.example.demo.cart.internal.cart.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code /api/admin/cart-config}: GET serves the built-in default until the first tune; PUT appends a fresh
 * active row and the next GET reflects it (including the on-request windows the booking-request flow reads).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CartConfigAdminEndpointTest {

    private static final String PATH = "/api/admin/cart-config";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B builder) {
        return builder.header("Authorization", "Bearer " + tokenService.issue(new AuthenticatedUser(
                        UUID.randomUUID(), new Email("a@example.com"), "A", Role.ADMIN, null, false)))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    @Test
    void servesTheBuiltInDefaultUntilTuned() throws Exception {
        mockMvc.perform(asAdmin(get(PATH)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxElements").value(20))
                .andExpect(jsonPath("$.requestAnswerHours").value(24))
                .andExpect(jsonPath("$.payAfterConfirmationHours").value(48));
    }

    @Test
    void tuningAppendsANewActiveConfig() throws Exception {
        mockMvc.perform(asAdmin(put(PATH)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"maxElements":30,"maxExcursionItems":15,"maxTransferItems":15,
                         "maxValueAmount":"5000","maxValueCurrency":"EUR","holdMinutes":45,
                         "requestAnswerHours":12,"payAfterConfirmationHours":72}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxElements").value(30));

        mockMvc.perform(asAdmin(get(PATH)))
                .andExpect(jsonPath("$.maxElements").value(30))
                .andExpect(jsonPath("$.requestAnswerHours").value(12))
                .andExpect(jsonPath("$.payAfterConfirmationHours").value(72));
    }

    @Test
    void outOfBoundsLimitsAreRefused() throws Exception {
        mockMvc.perform(asAdmin(put(PATH)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"maxElements":0,"maxExcursionItems":15,"maxTransferItems":15,
                         "maxValueAmount":"5000","maxValueCurrency":"EUR","holdMinutes":45,
                         "requestAnswerHours":12,"payAfterConfirmationHours":72}
                        """))
                .andExpect(status().isBadRequest());
    }
}
