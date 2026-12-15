package com.example.demo.security.internal.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Forces the deferred {@link CsrfToken} to load on every request so {@code CookieCsrfTokenRepository}
 * writes the readable {@code XSRF-TOKEN} cookie — the SPA reads that cookie and echoes it in the
 * {@code X-XSRF-TOKEN} header on mutating requests (the double-submit pattern). Runs right after the
 * {@code CsrfFilter}.
 */
final class CsrfCookieFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        CsrfToken csrfToken = (CsrfToken) request.getAttribute("_csrf");
        if (csrfToken != null) {
            csrfToken.getToken(); // render the token → repository sets the XSRF-TOKEN cookie
        }
        filterChain.doFilter(request, response);
    }
}
