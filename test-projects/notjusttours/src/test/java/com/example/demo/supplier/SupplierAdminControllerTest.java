package com.example.demo.supplier;

import com.example.demo.media.TestImages;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web tests for the supplier admin API over {@code /api/admin/suppliers}: admin gating, create / fetch
 * (summary vs detail) / list-and-filter, the validation + suspension lifecycle and the validate-needs-a-
 * service rule, the active+validated selectable list, masked-IBAN payout add/remove, and logo upload.
 * Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SupplierAdminControllerTest {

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

    private UUID createSupplier() throws Exception {
        MvcResult result = mockMvc.perform(asAdmin(post("/api/admin/suppliers"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Red Sea Diving Co\",\"reservationEmail\":\"book@redsea.example\","
                                + "\"description\":\"We run dives.\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }

    private void assignExcursions(UUID id) throws Exception {
        mockMvc.perform(asAdmin(post("/api/admin/suppliers/" + id + "/services"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"service\":\"EXCURSIONS\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/suppliers").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsFetchesAndListsWithSummaryAndDetailViews() throws Exception {
        UUID id = createSupplier();

        // Single fetch defaults to the full Detail (admin-created → ACTIVE, not validated).
        mockMvc.perform(get("/api/admin/suppliers/" + id).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companyName").value("Red Sea Diving Co"))
                .andExpect(jsonPath("$.slug").value("red-sea-diving-co"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.validated").value(false))
                .andExpect(jsonPath("$.description").value("We run dives."));

        // List defaults to Summary items (no detail-only fields)...
        mockMvc.perform(get("/api/admin/suppliers?q=red").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].companyName").value("Red Sea Diving Co"))
                .andExpect(jsonPath("$.items[0].description").doesNotExist());

        // ...and ?view=detail switches the page items to the full Detail shape.
        mockMvc.perform(get("/api/admin/suppliers?q=red&view=detail").header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.items[0].description").value("We run dives."));
    }

    @Test
    void validateRequiresAServiceThenSuspendNeedsANote() throws Exception {
        UUID id = createSupplier();

        // No service yet → 422.
        mockMvc.perform(asAdmin(post("/api/admin/suppliers/" + id + "/validate")))
                .andExpect(status().isUnprocessableEntity());

        assignExcursions(id);
        mockMvc.perform(asAdmin(post("/api/admin/suppliers/" + id + "/validate")))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/suppliers/" + id).header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.validated").value(true));

        // Blank note is rejected by bean validation (400).
        mockMvc.perform(asAdmin(post("/api/admin/suppliers/" + id + "/suspend"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\" \"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(asAdmin(post("/api/admin/suppliers/" + id + "/suspend"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Late payouts\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/suppliers/" + id).header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.suspensionNote").value("Late payouts"));
    }

    @Test
    void selectableReturnsOnlyActiveValidatedSuppliers() throws Exception {
        UUID id = createSupplier();

        // Active but not validated yet → not selectable.
        mockMvc.perform(get("/api/admin/suppliers/selectable?service=EXCURSIONS").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        assignExcursions(id);
        mockMvc.perform(asAdmin(post("/api/admin/suppliers/" + id + "/validate")))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/admin/suppliers/selectable?service=EXCURSIONS").header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].companyName").value("Red Sea Diving Co"));
        mockMvc.perform(get("/api/admin/suppliers/selectable?service=TRANSFERS").header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void payoutIsStoredAndReturnedMasked() throws Exception {
        UUID id = createSupplier();

        mockMvc.perform(asAdmin(post("/api/admin/suppliers/" + id + "/payouts"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountHolderName\":\"Red Sea Diving Co\",\"iban\":\"DE89370400440532013000\","
                                + "\"bicSwift\":\"COBADEFFXXX\",\"bankCountry\":\"DE\",\"currency\":\"EUR\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/admin/suppliers/" + id).header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.payouts[0].ibanMasked").value("DE89****3000"))
                .andExpect(jsonPath("$.payouts[0].currency").value("EUR"))
                .andExpect(jsonPath("$.payouts[0].iban").doesNotExist()); // raw IBAN never leaves the module

        mockMvc.perform(asAdmin(delete("/api/admin/suppliers/" + id + "/payouts/EUR")))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/suppliers/" + id).header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.payouts.length()").value(0));
    }

    @Test
    void detailsEditPreservesTheLogo() throws Exception {
        UUID id = createSupplier();

        MockMultipartFile logo = new MockMultipartFile("file", "logo.png", "image/png", TestImages.PNG);
        mockMvc.perform(asAdmin(multipart("/api/admin/suppliers/" + id + "/logo").file(logo)))
                .andExpect(status().isNoContent());
        String logoId = JsonPath.read(mockMvc.perform(get("/api/admin/suppliers/" + id).header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.logoImageId").isNotEmpty())
                .andReturn().getResponse().getContentAsString(), "$.logoImageId");

        // A wholesale details edit must keep the separately-managed logo.
        mockMvc.perform(asAdmin(patch("/api/admin/suppliers/" + id + "/details"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vatNumber\":\"EG123\",\"websiteUrl\":\"https://redsea.example\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/admin/suppliers/" + id).header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.vatNumber").value("EG123"))
                .andExpect(jsonPath("$.websiteUrl").value("https://redsea.example"))
                .andExpect(jsonPath("$.logoImageId").value(logoId));
    }
}
