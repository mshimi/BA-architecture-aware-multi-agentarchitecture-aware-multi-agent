package com.example.demo.cart.internal.cart.application;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.security.TokenService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regression test for cart W2: the storefront cart's mutation endpoints used to throw the failure away — every
 * add-to-cart problem was a bare {@code 409} with no body and every fill / remove problem a bare {@code 404}, so
 * "an identical item is already in your cart" and "that excursion cannot be priced for those dates" looked
 * identical to the customer. Each now answers its own status with a {@code code}.
 */
@AutoConfigureMockMvc
class CartFailureResponseIntegrationTest extends CartPricingFixtures {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String guest(UUID guestId) {
        return "Bearer " + tokenService.issueGuest(guestId);
    }

    private static String addItem(String slug) {
        return """
                {"serviceType":"EXCURSION","adults":1,
                 "excursion":{"excursionSlug":"%s","date":"%s","timeSlot":"%s"}}
                """.formatted(slug, DEPARTURE, SLOT);
    }

    @Test
    @Transactional
    void anIdenticalItemIsARejectedDuplicateWithItsOwnCode() throws Exception {
        UUID id = seedExcursion("Dup Guard", ExcursionType.SHARED, TransferRequirement.UNAVAILABLE, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        makeLive(id);
        String token = guest(UUID.randomUUID());

        mockMvc.perform(post("/api/cart").header("Authorization", token)
                        .cookie(new jakarta.servlet.http.Cookie("XSRF-TOKEN", "test-csrf"))
                        .header("X-XSRF-TOKEN", "test-csrf").contentType(MediaType.APPLICATION_JSON).content(addItem(slug("Dup Guard"))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/cart").header("Authorization", token)
                        .cookie(new jakarta.servlet.http.Cookie("XSRF-TOKEN", "test-csrf"))
                        .header("X-XSRF-TOKEN", "test-csrf").contentType(MediaType.APPLICATION_JSON).content(addItem(slug("Dup Guard"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DuplicateItem"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @Transactional
    void anItemThatCannotBePricedIsUnprocessableNotAConflict() throws Exception {
        mockMvc.perform(post("/api/cart").header("Authorization", guest(UUID.randomUUID()))
                        .cookie(new jakarta.servlet.http.Cookie("XSRF-TOKEN", "test-csrf"))
                        .header("X-XSRF-TOKEN", "test-csrf").contentType(MediaType.APPLICATION_JSON).content(addItem("no-such-excursion")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("NotPriceable"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @Transactional
    void removingAnItemThatIsNotInTheCallersCartNamesTheFailure() throws Exception {
        mockMvc.perform(delete("/api/cart/items/{itemId}", UUID.randomUUID())
                        .cookie(new jakarta.servlet.http.Cookie("XSRF-TOKEN", "test-csrf"))
                        .header("X-XSRF-TOKEN", "test-csrf")
                        .header("Authorization", guest(UUID.randomUUID())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ItemNotFound"));
    }
}
