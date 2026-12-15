package com.example.demo.media.internal.web;

import com.example.demo.media.internal.application.MediaContentResolver.Requester;
import java.util.List;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Reduces the (possibly absent) JWT on a media request to the identity the access check needs.
 *
 * <p>Absent is a first-class case, not an error: {@code GET /api/media/**} is permit-all so most reads are anonymous,
 * and only private media consults the identity at all.
 */
final class MediaRequesters {

    private MediaRequesters() {
    }

    static Requester from(Jwt principal) {
        if (principal == null) {
            return Requester.anonymous();
        }
        List<String> authorities = principal.getClaimAsStringList("authorities");
        boolean admin = authorities != null && authorities.contains("ROLE_ADMIN");
        return new Requester(principal.getSubject(), admin);
    }
}
