package com.example.demo.security.internal.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientAddressProofTest {

    private static final String SECRET = "test-only-proxy-signing-secret-123456";
    private static final Instant NOW = Instant.ofEpochSecond(1_800_000_000L);
    private static final String SIGNATURE =
            "4d77f1ab87763007a49d570931fd18f24a86e322df4e1dc1a73f3c709839dc60";

    @Test
    void acceptsTheFrontendSignatureVector() {
        assertThat(ClientAddressProof.verify(validRequest(), SECRET, NOW)).contains("192.0.2.10");
    }

    @Test
    void rejectsExpiredAndFutureProofs() {
        assertThat(ClientAddressProof.verify(validRequest(), SECRET, NOW.plusSeconds(61))).isEmpty();
        assertThat(ClientAddressProof.verify(validRequest(), SECRET, NOW.minusSeconds(6))).isEmpty();
        assertThat(ClientAddressProof.verify(validRequest(), SECRET, NOW.plusSeconds(60))).isPresent();
    }

    @Test
    void rejectsChangingTheIpMethodOrPath() {
        var ip = validRequest();
        ip.removeHeader(ClientAddressProof.IP);
        ip.addHeader(ClientAddressProof.IP, "192.0.2.11");
        assertThat(ClientAddressProof.verify(ip, SECRET, NOW)).isEmpty();

        var method = validRequest();
        method.setMethod("POST");
        assertThat(ClientAddressProof.verify(method, SECRET, NOW)).isEmpty();

        var path = validRequest();
        path.setRequestURI("/api/public/places");
        assertThat(ClientAddressProof.verify(path, SECRET, NOW)).isEmpty();
    }

    @Test
    void rejectsDuplicateHeadersAndWrongSecrets() {
        var duplicate = validRequest();
        duplicate.addHeader(ClientAddressProof.IP, "192.0.2.10");
        assertThat(ClientAddressProof.verify(duplicate, SECRET, NOW)).isEmpty();
        assertThat(ClientAddressProof.verify(validRequest(), SECRET + "-wrong", NOW)).isEmpty();
        assertThat(ClientAddressProof.verify(validRequest(), "", NOW)).isEmpty();
    }

    @Test
    void plainForwardedHeadersAreNotProof() {
        var request = new MockHttpServletRequest("GET", "/api/public/destinations");
        request.addHeader("X-Forwarded-For", "192.0.2.10");
        assertThat(ClientAddressProof.verify(request, SECRET, NOW)).isEmpty();
    }

    private static MockHttpServletRequest validRequest() {
        var request = new MockHttpServletRequest("GET", "/api/public/destinations");
        request.addHeader(ClientAddressProof.IP, "192.0.2.10");
        request.addHeader(ClientAddressProof.TIME, "1800000000");
        request.addHeader(ClientAddressProof.SIGNATURE, SIGNATURE);
        return request;
    }
}
