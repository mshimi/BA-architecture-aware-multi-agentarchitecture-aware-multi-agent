package com.example.demo.security.internal.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = {
        "server.forward-headers-strategy=framework",
        "app.integration.cooldown.enabled=true",
        "app.integration.cooldown.hash-key=test-only-integration-hash-key-123456",
        "app.integration.cooldown.forwarded-ip-position-from-right=2",
        "app.public.rate-limit.enabled=false",
        "app.public.rate-limit.proof-secret=test-only-proxy-signing-secret-123456",
        "stripe.webhook-secret=whsec_cooldown_test",
        "app.getyourguide.base-path=",
        "app.getyourguide.inbound.username=gyg-prod",
        "app.getyourguide.inbound.password=gyg-prod-secret",
        "app.getyourguide.test.base-path=/gygtest",
        "app.getyourguide.test.username=gyg-test",
        "app.getyourguide.test.password=gyg-test-secret",
        "app.getyourguide.push.enabled=false"
})
@AutoConfigureMockMvc
class IntegrationIpCooldownIntegrationTest {

    private static final String STRIPE = "/api/public/payments/stripe/webhook";
    private static final String PAYLOAD =
            "{\"id\":\"evt_cooldown\",\"object\":\"event\",\"type\":\"test.ignored\","
                    + "\"data\":{\"object\":{}}}";

    @Autowired
    MockMvc mvc;

    @Test
    void stripeFailureBlocksEvenValidCredentialsAndIgnoresForgedForwardedPrefixes()
            throws Exception {
        mvc.perform(webhook("203.0.113.1, 192.0.2.101, 10.0.0.1", false))
                .andExpect(status().isBadRequest());
        mvc.perform(webhook("203.0.113.99, 192.0.2.101, 10.0.0.1", true))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(webhook(via("192.0.2.102"), true)).andExpect(status().isOk());
        mvc.perform(get("/1/products/nope")
                        .header("X-Forwarded-For", via("192.0.2.101"))
                        .header("Authorization", basic("gyg-prod", "gyg-prod-secret")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PRODUCT"));
    }

    @Test
    void gygBlocksValidCredentialsAfterFailureWithoutBlockingItsOtherEnvironment()
            throws Exception {
        mvc.perform(get("/1/products/nope")
                        .header("X-Forwarded-For", via("192.0.2.103"))
                        .header("Authorization", basic("gyg-prod", "wrong")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorCode").value("AUTHORIZATION_FAILURE"));
        mvc.perform(get("/1/products/nope")
                        .header("X-Forwarded-For", via("192.0.2.103"))
                        .header("Authorization", basic("gyg-prod", "gyg-prod-secret")))
                .andExpect(status().isOk())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.errorCode").value("AUTHORIZATION_FAILURE"));
        mvc.perform(get("/gygtest/1/products/nope")
                        .header("X-Forwarded-For", via("192.0.2.103"))
                        .header("Authorization", basic("gyg-test", "gyg-test-secret")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PRODUCT"));
        mvc.perform(get("/1/products/nope")
                        .header("X-Forwarded-For", via("192.0.2.104"))
                        .header("Authorization", basic("gyg-prod", "gyg-prod-secret")))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PRODUCT"));
    }

    @Test
    void missingOrInvalidClientIpEvidenceCannotReachStripe() throws Exception {
        mvc.perform(webhook("192.0.2.105", true))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(webhook(via("192.0.2.106"), true)
                        .header(ClientAddressProof.IP, "192.0.2.200"))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(webhook(via("192.0.2.106"), true)).andExpect(status().isOk());
    }

    @Test
    void signedFrontendProofBlocksTheCallerRatherThanTheFrontendProxy() throws Exception {
        mvc.perform(webhook(via("192.0.2.107"), false).with(proof("192.0.2.108")))
                .andExpect(status().isBadRequest());
        mvc.perform(webhook(via("192.0.2.107"), true).with(proof("192.0.2.108")))
                .andExpect(status().isTooManyRequests());
        mvc.perform(webhook(via("192.0.2.107"), true).with(proof("192.0.2.109")))
                .andExpect(status().isOk());
    }

    private static MockHttpServletRequestBuilder webhook(String forwarded, boolean valid)
            throws Exception {
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String signature = valid
                ? hmac("whsec_cooldown_test", timestamp + "." + PAYLOAD) : "bad";
        return post(STRIPE).contentType(MediaType.APPLICATION_JSON).content(PAYLOAD)
                .header("X-Forwarded-For", forwarded)
                .header("Stripe-Signature", "t=" + timestamp + ",v1=" + signature);
    }

    private static String via(String ip) {
        return ip + ", 10.0.0.1";
    }

    private static String basic(String user, String password) {
        return "Basic " + Base64.getEncoder().encodeToString(
                (user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    private static String hmac(String secret, String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static RequestPostProcessor proof(String ip) {
        return request -> {
            try {
                String time = Long.toString(Instant.now().getEpochSecond());
                String payload = String.join("\n", "njt-client-ip-v1", time,
                        request.getMethod(), request.getRequestURI(), ip);
                request.addHeader(ClientAddressProof.IP, ip);
                request.addHeader(ClientAddressProof.TIME, time);
                request.addHeader(ClientAddressProof.SIGNATURE,
                        hmac("test-only-proxy-signing-secret-123456", payload));
                return request;
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
        };
    }
}
