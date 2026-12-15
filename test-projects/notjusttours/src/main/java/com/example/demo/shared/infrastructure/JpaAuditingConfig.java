package com.example.demo.shared.infrastructure;

import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Turns on JPA auditing for entities extending {@link com.example.demo.shared.domain.AuditedEntity} and
 * supplies the auditor: the JWT subject of whoever is authenticated on the persisting thread — the same
 * identity {@code MdcUserFilter} stamps on log lines, so a row's {@code created_by} and the request's log
 * trail agree.
 *
 * <p>Empty (→ {@code created_by} stays null, meaning "the system") whenever there is no
 * {@link JwtAuthenticationToken}: anonymous requests, async {@code @ApplicationModuleListener} threads,
 * scheduled jobs, webhook deliveries. The subject is parsed defensively — a token whose subject is not a
 * UUID (there are none today; guests and users both carry UUID subjects) audits as system rather than
 * failing the write.
 */
@Configuration
@EnableJpaAuditing
class JpaAuditingConfig {

    @Bean
    AuditorAware<UUID> jwtAuditorAware() {
        return () -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (!(authentication instanceof JwtAuthenticationToken jwt)) {
                return Optional.empty();
            }
            try {
                return Optional.of(UUID.fromString(jwt.getToken().getSubject()));
            } catch (IllegalArgumentException subjectIsNotAUuid) {
                return Optional.empty();
            }
        };
    }
}
