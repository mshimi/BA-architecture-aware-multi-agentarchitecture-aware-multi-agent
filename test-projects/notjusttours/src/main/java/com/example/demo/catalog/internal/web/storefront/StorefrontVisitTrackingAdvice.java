package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.analytics.AnalyticsEvent;
import com.example.demo.security.TokenService;
import com.example.demo.security.UserRole;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Records a storefront excursion view <strong>without a client beacon</strong>: it observes the {@code details}
 * response of {@link LiveExcursionStorefrontController} and, for a served (200) live excursion, publishes an
 * {@link AnalyticsEvent.ExcursionViewed} for the event-only analytics module. Complements the explicit
 * {@code /api/track} beacon — both feed the same event.
 *
 * <p>Two constraints shape it: the detail endpoint is under {@code /api/public/**}, which the security layer
 * deliberately treats as <em>token-blind</em>, so the visitor is resolved from the {@code access_token} cookie
 * directly (via {@link TokenService#resolve}) rather than {@code @CurrentUser}; and the page is server-rendered, so
 * {@code device} is left null (the request's User-Agent is the SSR server's, not the browser's). Publishing rides a
 * short transaction so analytics' after-commit listener is durably triggered (the GET itself is not transactional),
 * and any failure is swallowed — tracking must never break the page.
 */
@ControllerAdvice(assignableTypes = LiveExcursionStorefrontController.class)
class StorefrontVisitTrackingAdvice implements ResponseBodyAdvice<Object> {

    private static final String ACCESS_TOKEN_COOKIE = "access_token";
    private static final String LANG_COOKIE = "lang";
    private static final String COUNTRY_HEADER = "CF-IPCountry";

    private final TokenService tokens;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;

    StorefrontVisitTrackingAdvice(TokenService tokens, ApplicationEventPublisher events,
            PlatformTransactionManager transactionManager) {
        this.tokens = tokens;
        this.events = events;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return returnType.getMethod() != null && "details".equals(returnType.getMethod().getName());
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
            Class<? extends HttpMessageConverter<?>> selectedConverterType, ServerHttpRequest request,
            ServerHttpResponse response) {
        if (body instanceof StorefrontLiveExcursionView view && request instanceof ServletServerHttpRequest servlet) {
            record(view.excursion().id(), servlet.getServletRequest());
        }
        return body;
    }

    private void record(UUID excursionId, HttpServletRequest request) {
        try {
            UserRole visitor = tokens.resolve(cookie(request, ACCESS_TOKEN_COOKIE)).orElse(null);
            String language = cookie(request, LANG_COOKIE);
            String country = request.getHeader(COUNTRY_HEADER);
            tx.executeWithoutResult(status -> events.publishEvent(new AnalyticsEvent.ExcursionViewed(
                    excursionId, visitorId(visitor), visitorType(visitor), language, null, country)));
        } catch (RuntimeException ignored) {
            // tracking is best-effort — never fail the page over analytics
        }
    }

    private static UUID visitorId(UserRole visitor) {
        return switch (visitor) {
            case null -> null;
            case UserRole.AuthenticatedRole authenticated -> authenticated.id();
            case UserRole.GuestRole guest -> guest.guestId();
        };
    }

    private static AnalyticsEvent.VisitorType visitorType(UserRole visitor) {
        return switch (visitor) {
            case null -> AnalyticsEvent.VisitorType.GUEST;
            case UserRole.AdminRole ignored -> AnalyticsEvent.VisitorType.ADMIN;
            case UserRole.SupplierRole ignored -> AnalyticsEvent.VisitorType.SUPPLIER;
            case UserRole.CustomerRole ignored -> AnalyticsEvent.VisitorType.CUSTOMER;
            case UserRole.GuestRole ignored -> AnalyticsEvent.VisitorType.GUEST;
        };
    }

    private static String cookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (name.equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }
}
