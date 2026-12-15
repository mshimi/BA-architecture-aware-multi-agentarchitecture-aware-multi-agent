package com.example.demo.shared.web;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;
import org.springframework.core.MethodParameter;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Resolves an {@link Accommodation @Accommodation} parameter by decoding the {@code ACC} cookie into an
 * {@link AccommodationSelection}. The cookie value is {@code <prefix>_<uuid>}: {@code H} ⇒ {@code HOTEL},
 * {@code C} ⇒ {@code CITY}. A missing cookie or any malformed value (unknown prefix, missing {@code _} separator,
 * non-UUID id) resolves to {@code null} — or {@link Optional#empty()} when the parameter is declared
 * {@code Optional<AccommodationSelection>}. Registered by {@link AccommodationWebConfig}.
 */
class AccommodationArgumentResolver implements HandlerMethodArgumentResolver {

    static final String COOKIE_NAME = "ACC";

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(Accommodation.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        AccommodationSelection selection = read(webRequest);
        if (parameter.getParameterType() == Optional.class) {
            return Optional.ofNullable(selection);
        }
        return selection;
    }

    @Nullable
    private static AccommodationSelection read(NativeWebRequest webRequest) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        if (request == null || request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                return parse(cookie.getValue());
            }
        }
        return null;
    }

    /** Parse {@code H_<uuid>} / {@code C_<uuid>}; any malformed value yields {@code null} (treated as absent). */
    @Nullable
    static AccommodationSelection parse(@Nullable String value) {
        if (value == null || value.length() < 3 || value.charAt(1) != '_') {
            return null;
        }
        AccommodationSelection.Type type = switch (Character.toUpperCase(value.charAt(0))) {
            case 'H' -> AccommodationSelection.Type.HOTEL;
            case 'C' -> AccommodationSelection.Type.CITY;
            default -> null;
        };
        if (type == null) {
            return null;
        }
        try {
            return new AccommodationSelection(type, UUID.fromString(value.substring(2)));
        } catch (IllegalArgumentException malformedUuid) {
            return null;
        }
    }
}