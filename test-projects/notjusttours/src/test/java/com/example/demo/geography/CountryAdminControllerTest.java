package com.example.demo.geography;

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
 * Web tests for {@link com.example.demo.geography.internal.web.CountryAdminController} over
 * {@code /api/admin/countries}: admin gating, the translatable create + fetch + patch flow, the paged
 * list, and cover-image upload/delete. Transactional so each method rolls back (no cross-test data /
 * async rendition). With no languages configured in this context, the only required name is English.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CountryAdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("admin@example.com"), "Admin", role, null, false));
    }

    /** Auth header + a matching double-submit CSRF cookie/header (CSRF is on for /api/admin/**). */
    private <B extends org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B builder) {
        return builder.header("Authorization", "Bearer " + tokenFor(Role.ADMIN))
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/countries").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsUpdatesAndFetchesACountry() throws Exception {
        UUID id = createCountry("EG", "{\"ENGLISH\":\"Egypt\"}");

        mockMvc.perform(get("/api/admin/countries/" + id).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isoCode").value("EG"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.name.ENGLISH").value("Egypt"));

        mockMvc.perform(asAdmin(patch("/api/admin/countries/" + id))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true,\"name\":{\"ENGLISH\":\"Arab Republic of Egypt\"}}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/admin/countries/" + id).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.name.ENGLISH").value("Arab Republic of Egypt"));
    }

    @Test
    void listIsPagedAndFilterable() throws Exception {
        createCountry("FR", "{\"ENGLISH\":\"France\"}");

        mockMvc.perform(get("/api/admin/countries?q=fra&size=10")
                        .header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.items[0].isoCode").value("FR"))
                .andExpect(jsonPath("$.items[0].active").doesNotExist());   // summary by default

        // ?view=detail switches the page items to the full Detail shape.
        mockMvc.perform(get("/api/admin/countries?q=fra&view=detail")
                        .header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].isoCode").value("FR"))
                .andExpect(jsonPath("$.items[0].active").value(false));
    }

    @Test
    void uploadsAndRemovesTheCoverImage() throws Exception {
        UUID id = createCountry("IT", "{\"ENGLISH\":\"Italy\"}");
        MockMultipartFile file = new MockMultipartFile("file", "flag.png", "image/png", TestImages.PNG);

        mockMvc.perform(asAdmin(multipart("/api/admin/countries/" + id + "/image").file(file)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/countries/" + id).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(jsonPath("$.coverImageId").isNotEmpty());

        mockMvc.perform(asAdmin(delete("/api/admin/countries/" + id + "/image")))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/countries/" + id).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(jsonPath("$.coverImageId").doesNotExist());
    }

    private UUID createCountry(String isoCode, String nameJson) throws Exception {
        MvcResult result = mockMvc.perform(asAdmin(post("/api/admin/countries"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isoCode\":\"" + isoCode + "\",\"name\":" + nameJson + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return UUID.fromString(id);
    }
}
