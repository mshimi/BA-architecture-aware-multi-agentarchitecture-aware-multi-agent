package com.example.demo.getyourguide.internal.security;

import com.example.demo.getyourguide.internal.audit.GygRequestAuditEvent;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.web.IntegrationIpCooldown;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitConfig(GygAuditSecurityTest.Config.class)
@WebAppConfiguration
@TestPropertySource(properties = {"app.getyourguide.base-path=", "app.getyourguide.inbound.username=prod",
        "app.getyourguide.inbound.password=prod-pass", "app.getyourguide.test.base-path=/gygtest",
        "app.getyourguide.test.username=test", "app.getyourguide.test.password=test-pass"})
class GygAuditSecurityTest {
    @Autowired WebApplicationContext context;
    @Autowired Recorder recorder;
    MockMvc mvc;
    @BeforeEach void setup() {
        recorder.events.clear();
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class)).build();
    }
    @Test void rejectedCredentialsOnAllSurfacesProduceOneEventBeforeTheController() throws Exception {
        for (var path : List.of("/1/book", "/gygtest/1/book", "/gyg-sandbox/1/book")) {
            mvc.perform(post(path).contentType("application/json").content("{\"secret\":\"hidden\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value("AUTHORIZATION_FAILURE"));
        }
        assertThat(recorder.events).hasSize(3);
        assertThat(recorder.events).extracting(GygRequestAuditEvent::environment)
                .containsExactly(ChannelEnvironment.PRODUCTION, ChannelEnvironment.SANDBOX, ChannelEnvironment.SANDBOX);
        assertThat(recorder.events).allSatisfy(event -> {
            assertThat(event.errorCode()).isEqualTo("AUTHORIZATION_FAILURE");
            assertThat(event.request().state()).isEqualTo(GygRequestAuditEvent.BodyState.NOT_READ);
        });
    }
    @Test void authenticatedCallsAndCooldownRejectionsAreCaptured() throws Exception {
        mvc.perform(get("/1/probe").header("Authorization", "Basic " + java.util.Base64.getEncoder()
                .encodeToString("prod:prod-pass".getBytes(java.nio.charset.StandardCharsets.UTF_8))))
                .andExpect(status().isOk()).andExpect(content().json("{\"data\":{}}"));
        mvc.perform(get("/1/probe").header("X-Test-Cooldown", "true"))
                .andExpect(status().isTooManyRequests());
        assertThat(recorder.events).hasSize(2);
        assertThat(recorder.events.get(1).httpStatus()).isEqualTo(429);
    }
    static class Recorder implements GygRequestAuditEvent.Delivery {
        final List<GygRequestAuditEvent> events = new ArrayList<>();
        public void publish(GygRequestAuditEvent event) { events.add(event); }
    }
    @Configuration @EnableWebMvc @EnableWebSecurity @Import(GygInboundSecurityConfig.class)
    static class Config {
        @Bean Recorder recorder() { return new Recorder(); }
        @Bean Probe probe() { return new Probe(); }
        @Bean IntegrationIpCooldown cooldown() {
            return (channel, configured) -> (req, res, chain) -> {
                if ("true".equals(((jakarta.servlet.http.HttpServletRequest) req).getHeader("X-Test-Cooldown"))) {
                    ((jakarta.servlet.http.HttpServletResponse) res).setStatus(429);
                } else chain.doFilter(req, res);
            };
        }
    }
    @RestController static class Probe {
        @GetMapping(value = "/1/probe", produces = "application/json") String probe() { return "{\"data\":{}}"; }
    }
}
