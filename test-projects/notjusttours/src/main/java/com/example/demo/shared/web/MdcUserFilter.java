package com.example.demo.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Puts the authenticated principal's id into the logging {@link MDC} for the duration of the request, so
 * every log line a request produces carries {@code userId} — as a plain prefix in dev, as a first-class
 * JSON field under the prod profile's ECS format. Cleared in {@code finally}: MDC is thread-bound and the
 * Tomcat worker is reused by the next request.
 *
 * <p>Ordered last among servlet filters so it runs <em>after</em> the security chain has populated the
 * {@link SecurityContextHolder}; anonymous/public requests simply log without the field. Work handed to
 * executors does not inherit MDC — background jobs log their own identifiers.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
class MdcUserFilter extends OncePerRequestFilter {

    private static final String USER_ID = "userId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt) {
            MDC.put(USER_ID, jwt.getToken().getSubject());
        }
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(USER_ID);
        }
    }
}
