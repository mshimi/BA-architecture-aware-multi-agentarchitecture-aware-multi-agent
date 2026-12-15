package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The generated documentation says what {@link OpenApiConfig} promises: a real title, the two auth schemes,
 * module tags on every operation, and one document per audience whose paths stay inside their prefix. Read as
 * an admin — the docs are admin-gated (covered where the chain lives, {@code ActuatorSecurityTest}'s sibling).
 */
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiConfigTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String admin() {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("docs@example.com"), "Docs", Role.ADMIN, null, false));
    }

    private JsonNode spec(String path) throws Exception {
        String body = mockMvc.perform(get(path).header("Authorization", admin()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JSON.readTree(body);
    }

    private static List<String> paths(JsonNode spec) {
        List<String> out = new ArrayList<>();
        spec.path("paths").propertyNames().forEach(out::add);
        return out;
    }

    @Test
    void theSpecCarriesTitleAuthSchemesAndModuleTags() throws Exception {
        JsonNode all = spec("/v3/api-docs/all");

        assertThat(all.path("info").path("title").asText()).isEqualTo("Not Just Tours API");
        assertThat(all.path("info").path("version").asText()).isNotBlank();
        assertThat(all.path("components").path("securitySchemes").propertyNames())
                .containsExactlyInAnyOrder(OpenApiConfig.SESSION_COOKIE, OpenApiConfig.BEARER);
        assertThat(all.path("components").path("securitySchemes").path(OpenApiConfig.SESSION_COOKIE).path("name").asText())
                .isEqualTo("access_token");

        // every operation is tagged with exactly its module; the module list is declared, sorted, at the top
        JsonNode adminsGet = all.path("paths").path("/api/admin/admins").path("get");
        assertThat(adminsGet.path("tags")).hasSize(1);
        assertThat(adminsGet.path("tags").get(0).asText()).isEqualTo("admin");
        assertThat(all.path("paths").path("/api/me").path("get").path("tags").get(0).asText()).isEqualTo("security");
        List<String> declared = new ArrayList<>();
        all.path("tags").forEach(t -> declared.add(t.path("name").asText()));
        assertThat(declared).isSorted().contains("admin", "catalog", "security").doesNotContain("other");
        assertThat(paths(all)).allMatch(p -> p.startsWith("/api/"));
    }

    @Test
    void eachAudienceGroupStaysInsideItsPrefix() throws Exception {
        List<String> admin = paths(spec("/v3/api-docs/admin"));
        List<String> supplier = paths(spec("/v3/api-docs/supplier"));
        List<String> storefront = paths(spec("/v3/api-docs/storefront"));

        assertThat(admin).isNotEmpty().allMatch(p -> p.startsWith("/api/admin/"));
        assertThat(supplier).isNotEmpty().allMatch(p -> p.startsWith("/api/supplier/"));
        assertThat(storefront).isNotEmpty()
                .noneMatch(p -> p.startsWith("/api/admin/") || p.startsWith("/api/supplier/"))
                .contains("/api/me", "/api/auth/login");
    }

    @Test
    void theDocsAndTheUiAreAdminOnly() throws Exception {
        mockMvc.perform(get("/v3/api-docs/storefront")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/api-docs/storefront").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists());
    }

    /**
     * The trap this guards: springdoc consults a group's own path filters only while the GLOBAL
     * {@code springdoc.paths-to-match} / {@code paths-to-exclude} are empty — a global {@code /api/**} silently
     * turns every audience group into "everything". Tests never see the main properties file (the test one shadows
     * it), so the group assertions above cannot catch a regression there; this reads the file itself.
     */
    @Test
    void theMainPropertiesSetNoGlobalSpringdocPathFilter() throws Exception {
        String properties = Files.readString(Path.of("src/main/resources/application.properties"));
        assertThat(properties.lines().map(String::strip).filter(l -> !l.startsWith("#")))
                .noneMatch(l -> l.startsWith("springdoc.paths-to-match") || l.startsWith("springdoc.paths-to-exclude"));
    }

    @Test
    void moduleOfReadsTheFirstSegmentUnderTheRootPackage() {
        assertThat(OpenApiConfig.moduleOf("com.example.demo.catalog.internal.web")).isEqualTo("catalog");
        assertThat(OpenApiConfig.moduleOf("com.example.demo.security")).isEqualTo("security");
        assertThat(OpenApiConfig.moduleOf("org.springframework.boot.actuate")).isEqualTo("other");
    }
}
