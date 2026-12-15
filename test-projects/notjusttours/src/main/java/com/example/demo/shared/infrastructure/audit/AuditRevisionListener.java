package com.example.demo.shared.infrastructure.audit;

import java.util.List;
import java.util.UUID;
import org.hibernate.envers.RevisionListener;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Stamps the acting user onto each {@link AuditRevision} — the JWT of whoever is authenticated on the
 * persisting thread, read exactly the way {@code JpaAuditingConfig}'s auditor does, so a revision and a
 * row's {@code created_by} always name the same person.
 *
 * <p>Everything is parsed defensively and nothing here may throw: a revision is written inside somebody
 * else's transaction, and failing an audit stamp must never fail the write it audits. No token, a
 * non-UUID subject, missing claims — each simply leaves its field null, which reads as "the system".
 */
public class AuditRevisionListener implements RevisionListener {

    @Override
    public void newRevision(Object revisionEntity) {
        if (!(revisionEntity instanceof AuditRevision revision)) {
            return;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt)) {
            return;
        }
        revision.stamp(subject(jwt), jwt.getToken().getClaimAsString("name"), role(jwt));
    }

    private static UUID subject(JwtAuthenticationToken jwt) {
        try {
            String subject = jwt.getToken().getSubject();
            return subject == null ? null : UUID.fromString(subject);
        } catch (IllegalArgumentException subjectIsNotAUuid) {
            return null;
        }
    }

    private static String role(JwtAuthenticationToken jwt) {
        List<String> authorities = jwt.getToken().getClaimAsStringList("authorities");
        if (authorities == null) {
            return null;
        }
        return authorities.stream()
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .findFirst()
                .orElse(null);
    }
}
