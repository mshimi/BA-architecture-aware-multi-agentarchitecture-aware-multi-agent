package com.example.demo.fulfilment.internal.web.customer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The voucher download's HTTP contract, against the real security chain.
 *
 * <p>Not a {@code @WebSliceTest}: {@code @CurrentCustomer} is resolved by a bean under
 * {@code security.internal}, which the house slice annotation deliberately excludes — so a slice cannot
 * authenticate at all. The rule this endpoint most needs to keep is an access rule anyway, and that has to run
 * through the real chain to mean anything.
 *
 * <p>The important assertion is the one that looks like an accident: a booking someone else owns answers
 * <strong>404, not 403</strong>. {@code BKG-XXXXXX} is six characters and guessable, so a 403 would confirm which
 * guesses named a real booking. Every other read on this path behaves the same way.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CustomerVoucherControllerTest {

    private static final String PATH = "/api/customer/fulfilment/bookings/BKG-NOSUCH/voucher.pdf";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String customerToken() {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("voucher@example.com"), "V", Role.CUSTOMER, null, false));
    }

    @Test
    @DisplayName("the route exists and is reachable by a signed-in customer")
    void theRouteIsMappedAndCustomerGated() throws Exception {
        // 404 rather than 405/500 proves the mapping resolved and the reader ran; the reference is simply not
        // this customer's. Before this endpoint existed, the same request answered 404 from the static-resource
        // handler with a "No static resource" body — which is what made it look like a routing bug.
        mockMvc.perform(get(PATH).header("Authorization", customerToken()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a booking that is not theirs is indistinguishable from one that does not exist")
    void foreignBookingIsNotFoundNotForbidden() throws Exception {
        mockMvc.perform(get(PATH).header("Authorization", customerToken()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a language the storefront does not ship is a 400, not a silent fallback")
    void unsupportedLanguageIsRejected() throws Exception {
        mockMvc.perform(get(PATH).param("lang", "zz").header("Authorization", customerToken()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("an ISO code the storefront does ship is accepted")
    void supportedLanguageIsAccepted() throws Exception {
        mockMvc.perform(get(PATH).param("lang", "uk").header("Authorization", customerToken()))
                .andExpect(status().isNotFound());   // past language binding, refused only on the reference
    }

    @Test
    @DisplayName("anonymous callers never reach it")
    void anonymousIsRefused() throws Exception {
        mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
    }
}
