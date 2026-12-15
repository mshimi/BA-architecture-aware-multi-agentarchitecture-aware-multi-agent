package com.example.demo.security.internal.web;

import com.example.demo.security.CurrentVisitorId;
import com.example.demo.security.TokenService;
import com.example.demo.security.UserRole;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Resolves {@link CurrentVisitorId} to the current visitor's id — a signed-in user's account id or a guest's
 * guest id — or {@code null} when the request carries no token. Unlike {@link CurrentPrincipalArgumentResolver}
 * (which reads the already-authenticated {@code SecurityContext} and rejects a missing / mismatched principal
 * with 403), this reads the access token straight from the request and verifies it via {@link
 * TokenService#resolve}, so it also works on the token-blind {@code /api/public/**} storefront reads. It never
 * throws: an absent / invalid token resolves to {@code null}.
 */
class CurrentVisitorIdArgumentResolver implements HandlerMethodArgumentResolver {

    private static final String ACCESS_TOKEN_COOKIE = "access_token";
    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenService tokens;

    CurrentVisitorIdArgumentResolver(TokenService tokens) {
        this.tokens = tokens;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentVisitorId.class)
                && UUID.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        if (request == null) {
            return null;
        }
        return tokens.resolve(accessToken(request))
                .map(role -> switch (role) {
                    case UserRole.AuthenticatedRole authenticated -> authenticated.id();
                    case UserRole.GuestRole guest -> guest.guestId();
                })
                .orElse(null);
    }

    /** The raw access token: the {@code access_token} cookie, falling back to the {@code Authorization: Bearer} header. */
    private static String accessToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (ACCESS_TOKEN_COOKIE.equals(cookie.getName())
                        && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
        }
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.startsWith(BEARER_PREFIX)) {
            return authorization.substring(BEARER_PREFIX.length());
        }
        return null;
    }
}
