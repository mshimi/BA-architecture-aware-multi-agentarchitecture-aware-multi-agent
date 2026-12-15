package com.example.demo.security.internal.web;

import com.example.demo.security.TokenService;
import com.example.demo.security.internal.config.AuthTokenProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Keeps an <em>active</em> session alive past one token's lifetime: when the request's token is more than half
 * spent, a fresh one is minted and set as the {@code access_token} cookie on the way out. Without this a session
 * hard-stopped at {@code app.auth.token-ttl} — 60 minutes, possibly mid-checkout — and the SPA's only recovery
 * was to send the user back to the sign-in screen (CC-5).
 *
 * <p>Deliberately not a refresh-token flow: no second cookie, no server-side token store, and nothing for the
 * frontend to call or change. The cost is stated in {@link TokenService#renew(String)} — renewal copies the
 * token's claims, so a role change lands only when the current token expires, and a leaked cookie can be slid
 * forward too. Both are bounded by {@code app.auth.session-max} (12h by default), after which the session ends
 * regardless of activity. Set {@code app.auth.session-max=PT0S} to switch renewal off and restore the hard stop.
 *
 * <p>Two exclusions matter:
 * <ul>
 *   <li><strong>{@code /api/auth/**} is skipped.</strong> Those endpoints own the cookie themselves — renewing
 *       during {@code POST /api/auth/logout} would add a second {@code Set-Cookie} for the same name and could
 *       resurrect the session the user just ended.</li>
 *   <li><strong>Only cookie-borne tokens are renewed.</strong> A client sending an {@code Authorization} header
 *       manages its own tokens; handing it a cookie would do nothing useful.</li>
 * </ul>
 */
@Component
public class SlidingSessionFilter extends OncePerRequestFilter {

    private final TokenService tokens;
    private final AuthCookieFactory cookies;
    private final AuthTokenProperties properties;

    SlidingSessionFilter(TokenService tokens, AuthCookieFactory cookies, AuthTokenProperties properties) {
        this.tokens = tokens;
        this.cookies = cookies;
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.renewalEnabled() || request.getRequestURI().startsWith("/api/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        renewedTokenFor(request).ifPresent(token ->
                response.addHeader(HttpHeaders.SET_COOKIE, cookies.token(token, properties.tokenTtl()).toString()));
        chain.doFilter(request, response);
    }

    /**
     * The renewal for this request, if it is due. Reads the authenticated {@link JwtAuthenticationToken} rather
     * than re-decoding the cookie, so the signature has already been verified by the resource-server filter this
     * one runs after.
     */
    private Optional<String> renewedTokenFor(HttpServletRequest request) {
        if (cookieToken(request) == null) {
            return Optional.empty();
        }
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken authenticated)) {
            return Optional.empty();
        }
        return tokens.renew(authenticated.getToken().getTokenValue());
    }

    private static String cookieToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (AuthCookieFactory.ACCESS_TOKEN.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
