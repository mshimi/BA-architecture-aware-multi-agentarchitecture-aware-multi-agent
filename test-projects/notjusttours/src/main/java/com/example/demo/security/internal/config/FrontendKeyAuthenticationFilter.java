package com.example.demo.security.internal.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates trusted server-to-server reads from the Next.js frontend to the {@code /api/frontend/**} zone.
 * The frontend's SSR sends a shared secret in the {@code X-Frontend-Key} header — the same value it uses for the
 * SSR-cache revalidation webhook ({@code app.frontend.revalidate-secret}); a match authenticates the request as
 * {@code ROLE_FRONTEND}, so {@code /api/frontend/**} is reachable by the frontend and by admins (their JWT grants
 * {@code ROLE_ADMIN}) but not the open web.
 *
 * <p>No header / no match falls through unauthenticated — an admin JWT may still authorize, otherwise the
 * {@code /api/frontend/**} rule denies it (401). A blank configured secret disables the mechanism entirely (nothing
 * authenticates via the key), mirroring the cache-revalidation listener; the secret must be configured for the
 * storefront to read this zone. The compare is constant-time.
 */
@Component
class FrontendKeyAuthenticationFilter extends OncePerRequestFilter {

    static final String HEADER = "X-Frontend-Key";
    private static final String PREFIX = "/api/frontend/";
    private static final String ROLE_FRONTEND = "ROLE_FRONTEND";

    private final String secret;

    FrontendKeyAuthenticationFilter(@Value("${app.frontend.revalidate-secret:}") String secret) {
        this.secret = secret;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!secret.isBlank()
                && request.getRequestURI().startsWith(PREFIX)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String provided = request.getHeader(HEADER);
            if (provided != null && matches(provided)) {
                var authentication = new UsernamePasswordAuthenticationToken("frontend", null,
                        List.of(new SimpleGrantedAuthority(ROLE_FRONTEND)));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }
        chain.doFilter(request, response);
    }

    private boolean matches(String provided) {
        return MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8), secret.getBytes(StandardCharsets.UTF_8));
    }
}
