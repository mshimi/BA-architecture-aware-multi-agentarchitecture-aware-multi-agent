package com.example.demo.security.internal.config;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Verifies a frontend assertion; correct selection of the ingress IP must be verified at deployment. */
final class ClientAddressProof {

    static final String IP = "x-njt-client-ip";
    static final String TIME = "x-njt-client-time";
    static final String SIGNATURE = "x-njt-client-signature";

    private ClientAddressProof() {}

    static Optional<String> verify(HttpServletRequest request, String secret, Instant now) {
        if (secret == null || secret.isBlank()
                || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            return Optional.empty();
        }
        String ip = single(request, IP);
        String time = single(request, TIME);
        String signature = single(request, SIGNATURE);
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (ip == null || ip.length() > 64 || ip.contains("%")
                || time == null || !time.matches("[1-9][0-9]{0,11}")
                || signature == null || !signature.matches("[0-9a-f]{64}")
                || !request.getMethod().matches("[A-Z]{1,16}")
                || !path.startsWith("/api/") || path.length() > 2048
                || path.chars().anyMatch(c -> c < 32 || c == 127 || c == '?' || c == '#')) {
            return Optional.empty();
        }
        try {
            long issued = Long.parseLong(time);
            if (issued < now.getEpochSecond() - 60 || issued > now.getEpochSecond() + 5) {
                return Optional.empty();
            }
            String payload = String.join("\n",
                    "njt-client-ip-v1", time, request.getMethod(), path, ip);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            if (!MessageDigest.isEqual(expected, HexFormat.of().parseHex(signature))) {
                return Optional.empty();
            }
            // Literal parsing performs no DNS lookup.
            return Optional.of(InetAddress.ofLiteral(ip).getHostAddress());
        } catch (IllegalArgumentException invalid) {
            return Optional.empty();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Cannot verify client-address proof", failure);
        }
    }

    private static String single(HttpServletRequest request, String name) {
        var values = request.getHeaders(name);
        if (values == null || !values.hasMoreElements()) {
            return null;
        }
        String value = values.nextElement();
        return values.hasMoreElements() ? null : value;
    }
}
