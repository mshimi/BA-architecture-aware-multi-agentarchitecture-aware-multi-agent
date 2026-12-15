package com.example.demo.getyourguide;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The two inbound surfaces at once — the shape the real deployment runs during onboarding: the production
 * path at the root ({@code /1/**}, production pair) and the portal testing configuration's path
 * ({@code /gygtest/1/**}, its own pair) served by the same controllers. Each pair is restricted to its own surface;
 * anything else stays out as {@code AUTHORIZATION_FAILURE}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.getyourguide.base-path=",
        "app.getyourguide.inbound.username=gyg-prod",
        "app.getyourguide.inbound.password=gyg-prod-secret",
        "app.getyourguide.test.base-path=/gygtest",
        "app.getyourguide.test.username=gyg-alt",
        "app.getyourguide.test.password=gyg-alt-secret",
        "app.getyourguide.outbound.base-url=https://supplier-api.getyourguide.com/sandbox",
        "app.getyourguide.catalog.base-url=http://127.0.0.1:1",
        "app.getyourguide.push.enabled=false",
        "app.getyourguide.push.send-every=PT1H",
        "app.getyourguide.push.reevaluate-every=PT1H"})
@Transactional
class GygTestSurfaceTest {

    @Autowired
    MockMvc mockMvc;

    private static String basic(String user, String password) {
        return "Basic " + Base64.getEncoder()
                .encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void bothSurfacesAnswerWithTheirOwnPair() throws Exception {
        // production surface, production pair: through the chain, into the handler
        mockMvc.perform(get("/1/products/nope").header("Authorization", basic("gyg-prod", "gyg-prod-secret")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PRODUCT"));
        // testing surface, testing pair: same controllers, other root
        mockMvc.perform(get("/gygtest/1/products/nope").header("Authorization", basic("gyg-alt", "gyg-alt-secret")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PRODUCT"));
    }

    @Test
    void credentialsCannotCrossSurfaces() throws Exception {
        mockMvc.perform(get("/1/products/nope").header("Authorization", basic("gyg-alt", "gyg-alt-secret")))
                .andExpect(jsonPath("$.errorCode").value("AUTHORIZATION_FAILURE"));
        mockMvc.perform(get("/gygtest/1/products/nope").header("Authorization", basic("gyg-prod", "gyg-prod-secret")))
                .andExpect(jsonPath("$.errorCode").value("AUTHORIZATION_FAILURE"));
    }

    @Test
    void anythingElseStaysOutOnBothSurfaces() throws Exception {
        mockMvc.perform(get("/1/products/nope").header("Authorization", basic("gyg-alt", "wrong")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorCode").value("AUTHORIZATION_FAILURE"));
        mockMvc.perform(get("/gygtest/1/products/nope"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorCode").value("AUTHORIZATION_FAILURE"));
    }
}
