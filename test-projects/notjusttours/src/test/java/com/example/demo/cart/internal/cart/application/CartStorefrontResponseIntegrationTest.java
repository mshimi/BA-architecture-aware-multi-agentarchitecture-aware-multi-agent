package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.security.TokenService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leak guard for the storefront cart JSON ({@code GET /api/cart/items}) — the endpoint every guest can call
 * through the frontend's same-origin proxy. Asserts the serialized response is <em>sales-only</em>: the
 * internal pricing the domain carries (supplier cost, markup, FX) must never appear in the payload, whatever
 * the view classes do internally.
 */
@AutoConfigureMockMvc
class CartStorefrontResponseIntegrationTest extends CartPricingFixtures {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Test
    @Transactional
    void cartJsonCarriesSalesPricesOnlyAndNoInternalPricingKeys() throws Exception {
        UUID id = seedExcursion("Leak Guard", ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00"); // NET; default 50% markup → 75.00 sales
        attachCancellation(id);
        makeLive(id);

        UUID guestId = UUID.randomUUID();
        addAndLoadItem(command(guestId, OwnerType.GUEST, slug("Leak Guard"), DEPARTURE, SLOT, null, 1, List.of()));

        String json = mockMvc.perform(get("/api/cart/items")
                        .header("Authorization", "Bearer " + tokenService.issueGuest(guestId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("EUR"))
                .andExpect(jsonPath("$.items[0].excursionSlug").value("leak-guard"))
                .andExpect(jsonPath("$.items[0].title.ENGLISH").value("Leak Guard"))
                .andExpect(jsonPath("$.items[0].breakdown.excursion").value(75.00))
                .andExpect(jsonPath("$.items[0].breakdown.total").value(75.00))
                .andExpect(jsonPath("$.items[0].cancellation.tiers[0].hoursBeforeDeparture").value(48))
                .andExpect(jsonPath("$.items[0].cancellation.tiers[0].refundPercent").value(100))
                .andReturn().getResponse().getContentAsString();

        // The words below only exist on internal fields — none may survive serialization.
        // ("Standard" is the fixture cancellation policy's name: policy id / name stay internal.)
        assertThat(json).doesNotContain("cost", "markup", "fxRate", "grandTotal", "itemCount", "Standard");
    }
}
