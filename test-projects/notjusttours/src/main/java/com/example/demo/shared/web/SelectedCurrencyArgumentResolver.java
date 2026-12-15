package com.example.demo.shared.web;

import com.example.demo.currency.CurrencyQueries;
import com.example.demo.shared.domain.money.Currency;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.Optional;
import org.springframework.core.MethodParameter;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Resolves a {@link SelectedCurrency @SelectedCurrency} parameter to the visitor's display {@link Currency}:
 * reads the {@code currency} cookie and hands it to {@link CurrencyQueries#resolveSalesCurrency(String)}, which
 * returns it when it names an active sales currency or the default (base) currency otherwise — so the resolved
 * value is <strong>never {@code null}</strong> (also served as an already-present {@link Optional} when the
 * parameter is declared {@code Optional<Currency>}).
 *
 * <p>When the resolved currency differs from what the cookie held (missing, unknown, or no longer sold), it writes
 * the corrected code back as the {@code currency} cookie on the response, so the client's stored selection is
 * healed transparently. The cookie is readable by the frontend (not {@code HttpOnly}). Registered by
 * {@link SelectedCurrencyWebConfig}.
 */
class SelectedCurrencyArgumentResolver implements HandlerMethodArgumentResolver {

    static final String COOKIE_NAME = "currency";
    private static final int COOKIE_MAX_AGE_SECONDS = (int) Duration.ofDays(365).toSeconds();

    private final CurrencyQueries currencies;

    SelectedCurrencyArgumentResolver(CurrencyQueries currencies) {
        this.currencies = currencies;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(SelectedCurrency.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        String requested = readCookie(webRequest);
        Currency resolved = currencies.resolveSalesCurrency(requested);

        // Heal the client's stored selection when it was absent / invalid / no longer sold.
        if (requested == null || !resolved.code().equalsIgnoreCase(requested.trim())) {
            writeCookie(webRequest, resolved);
        }

        if (parameter.getParameterType() == Optional.class) {
            return Optional.of(resolved);
        }
        return resolved;
    }

    @Nullable
    private static String readCookie(NativeWebRequest webRequest) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        if (request == null || request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private static void writeCookie(NativeWebRequest webRequest, Currency currency) {
        HttpServletResponse response = webRequest.getNativeResponse(HttpServletResponse.class);
        if (response == null) {
            return;
        }
        Cookie cookie = new Cookie(COOKIE_NAME, currency.code());
        cookie.setPath("/");
        cookie.setMaxAge(COOKIE_MAX_AGE_SECONDS);
        cookie.setHttpOnly(false); // the frontend reads it via cookieStore.get("currency")
        response.addCookie(cookie);
    }
}
