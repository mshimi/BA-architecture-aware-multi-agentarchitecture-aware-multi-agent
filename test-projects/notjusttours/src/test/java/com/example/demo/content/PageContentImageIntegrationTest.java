package com.example.demo.content;

import com.example.demo.media.TestImages;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin content images end to end: an admin uploads a file to an addressed slot (hero background, service card) and
 * the media id lands in the page's content; deleting empties the slot; unknown slots are 400; writes are admin-only.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.frontend.revalidate-secret=test-frontend-key")
class PageContentImageIntegrationTest {

    private static final byte[] PNG = TestImages.PNG;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String tokenFor(Role role) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("u@example.com"), "U", role, null, false));
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B admin(B builder) {
        return builder.header("Authorization", tokenFor(Role.ADMIN))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B frontend(B builder) {
        return builder.header("X-Frontend-Key", "test-frontend-key");
    }

    private MockMultipartFile file() {
        return new MockMultipartFile("file", "hero.png", "image/png", PNG);
    }

    @Test
    void uploadsToTheHeroBackgroundThenRemovesIt() throws Exception {
        String body = mockMvc.perform(admin(multipart("/api/admin/pages/home/images"))
                        .file(file()).param("sectionKey", "hero").param("path", "background"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String mediaId = JsonPath.read(body, "$.mediaId");

        // The storefront read now carries the media id in the hero's background slot.
        mockMvc.perform(frontend(get("/api/frontend/pages/home")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("hero"))
                .andExpect(jsonPath("$[0].background.id").value(mediaId));

        // Remove: the slot is emptied.
        mockMvc.perform(admin(delete("/api/admin/pages/home/images"))
                        .param("sectionKey", "hero").param("path", "background"))
                .andExpect(status().isNoContent());
        mockMvc.perform(frontend(get("/api/frontend/pages/home")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].background.id").doesNotExist());
    }

    @Test
    void uploadsToAServiceCardByIndex() throws Exception {
        mockMvc.perform(admin(multipart("/api/admin/pages/home/images"))
                        .file(file()).param("sectionKey", "services").param("path", "cards/0/background"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mediaId").exists());
    }

    @Test
    void anUnknownSlotIsBadRequest() throws Exception {
        mockMvc.perform(admin(multipart("/api/admin/pages/home/images"))
                        .file(file()).param("sectionKey", "hero").param("path", "cards/0/background"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uploadingIsAdminOnly() throws Exception {
        mockMvc.perform(multipart("/api/admin/pages/home/images")
                        .file(file()).param("sectionKey", "hero").param("path", "background")
                        .header("Authorization", tokenFor(Role.CUSTOMER))
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isForbidden());
    }

}
