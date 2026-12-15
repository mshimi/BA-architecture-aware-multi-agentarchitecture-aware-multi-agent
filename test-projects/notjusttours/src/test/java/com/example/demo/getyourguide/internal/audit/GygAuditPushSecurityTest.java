package com.example.demo.getyourguide.internal.audit;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitConfig(GygAuditPushSecurityTest.Config.class)
@WebAppConfiguration
@TestPropertySource(properties="app.getyourguide.audit.enabled=true")
class GygAuditPushSecurityTest {
    @Autowired WebApplicationContext context;
    MockMvc mvc;
    @BeforeEach void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain",jakarta.servlet.Filter.class)).build();
    }
    @Test void anonymousCookiesAndMalformedBearerCannotReachPushHandler() throws Exception {
        mvc.perform(post(GygAuditPushSecurity.PATH)).andExpect(status().isUnauthorized());
        mvc.perform(post(GygAuditPushSecurity.PATH).cookie(new jakarta.servlet.http.Cookie("access_token","admin-cookie")))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(GygAuditPushSecurity.PATH).header("Authorization","Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }
    @Test void validLookingTokenSignedWithAnApplicationStyleSecretIsRejected() throws Exception {
        var s = GygAuditDeliveryTest.settings();
        var claims = new com.nimbusds.jwt.JWTClaimsSet.Builder().issuer("https://accounts.google.com")
                .audience(s.pushAudience()).claim("email",s.pushServiceAccount()).claim("email_verified",true)
                .expirationTime(java.util.Date.from(java.time.Instant.now().plusSeconds(300))).build();
        var token = new com.nimbusds.jwt.SignedJWT(new com.nimbusds.jose.JWSHeader(com.nimbusds.jose.JWSAlgorithm.HS256),claims);
        token.sign(new com.nimbusds.jose.crypto.MACSigner("untrusted-application-secret-32-bytes-long"));
        mvc.perform(post(GygAuditPushSecurity.PATH).header("Authorization","Bearer "+token.serialize()))
                .andExpect(status().isUnauthorized());
    }
    @Configuration @EnableWebMvc @EnableWebSecurity @Import(GygAuditPushSecurity.class)
    static class Config {
        @Bean GygAuditConfiguration.Settings settings() { return GygAuditDeliveryTest.settings(); }
        @Bean Probe probe() { return new Probe(); }
    }
    @RestController static class Probe {
        @PostMapping(GygAuditPushSecurity.PATH) String accept() { return "must authenticate first"; }
    }
}
