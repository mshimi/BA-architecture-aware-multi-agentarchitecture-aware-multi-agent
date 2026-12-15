package com.example.demo.shared.web;

import com.example.demo.language.Language;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.Optional;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Resolves a {@link SelectedLanguage @SelectedLanguage} parameter to the language the visitor is reading in.
 *
 * <p>Two sources, in this order:
 * <ol>
 *   <li>the <strong>{@code lang} cookie</strong> the storefront sets — it reflects a deliberate choice,
 *       including a switch away from the browser default, so it always wins;</li>
 *   <li><strong>{@code Accept-Language}</strong> — the browser's own ranked list, used when the cookie is
 *       absent. Tags are read left to right, which is already descending q-order, and the first supported one
 *       is taken: a browser asking for {@code cs-CZ,sk;q=0.9,en;q=0.8} resolves to Czech.</li>
 * </ol>
 *
 * <p>Anything unsupported or malformed resolves to {@code null} / {@code Optional.empty()} rather than throwing
 * or defaulting — a visitor whose languages this agency does not speak has expressed no preference we can honour,
 * and a wrong guess recorded as a choice is worse than none. Nothing is written back to the cookie; the
 * storefront owns that.
 *
 * <p>Registered by {@link SelectedLanguageWebConfig}; mirrors {@link SelectedCurrencyArgumentResolver}, minus the
 * never-null guarantee it can make and this one cannot.
 */
class SelectedLanguageArgumentResolver implements HandlerMethodArgumentResolver {

    static final String COOKIE_NAME = "lang";

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(SelectedLanguage.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Language resolved = resolve(webRequest);
        if (parameter.getParameterType() == Optional.class) {
            return Optional.ofNullable(resolved);
        }
        return resolved;
    }

    /** The cookie's language, else the best supported {@code Accept-Language} tag, else {@code null}. */
    private static Language resolve(NativeWebRequest webRequest) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        if (request == null) {
            return null;
        }
        Language fromCookie = parse(readCookie(request));
        return fromCookie != null ? fromCookie : fromHeader(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
    }

    private static String readCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /** The first supported language in the header's own priority order, or {@code null}. */
    private static Language fromHeader(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        for (String entry : header.split(",")) {
            // ";q=0.9" and friends split to an empty array — a header of pure separators must not index past it
            String[] parts = entry.split(";");
            Language language = parts.length == 0 ? null : parse(parts[0]);
            if (language != null) {
                return language;
            }
        }
        return null;
    }

    /**
     * One IETF tag to a supported {@link Language}: {@code de} and {@code de-DE} both mean German; {@code *}
     * ("any language") is not a preference; anything unsupported is {@code null} rather than a throw.
     */
    static Language parse(String tag) {
        if (tag == null || tag.isBlank()) {
            return null;
        }
        String value = tag.trim();
        if (value.equals("*")) {
            return null;
        }
        int separator = value.indexOf('-');
        String primary = (separator > 0 ? value.substring(0, separator) : value).toLowerCase(Locale.ROOT);
        try {
            return Language.fromCode(primary);
        } catch (IllegalArgumentException unsupported) {
            return null;
        }
    }
}
