package com.example.demo.shared.web;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.MethodParameter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Resolves {@link CurrentCustomer @CurrentCustomer} into a {@link CustomerPrincipal}, read from the request's
 * access token.
 *
 * <p>The {@code shared} twin of {@code security}'s {@code CurrentPrincipalArgumentResolver}, running beside it
 * rather than replacing it — see {@link CurrentCustomer} for why both exist. It reads the <strong>same
 * claims</strong> that resolver's {@code SecurityMapper.fromJwt} reads, and applies the same rule for what a
 * customer is: a signed-in principal that is not a guest, an admin or a supplier.
 *
 * <p>Failure modes are deliberately identical to the security resolver's, because a caller cannot tell which
 * annotation an endpoint used and must not get a different answer for the same token:
 * <ul>
 *   <li>a non-JWT principal (the frontend-key filter's token) → {@code AccessDeniedException} → 403;</li>
 *   <li>a signature-valid but unusable token — {@code sub} missing or not a UUID → {@code
 *       InvalidBearerTokenException} → 401, the same answer an expired token gets, because the actionable next
 *       step is the same: get a new token;</li>
 *   <li>a valid token belonging to a guest, admin or supplier → {@code AccessDeniedException} → 403.</li>
 * </ul>
 *
 * <p>Registered by {@link CurrentCustomerWebConfig}. It claims only its own annotation type, so the two
 * resolvers never contend for the same parameter.
 */
class CurrentCustomerArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentCustomer.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            throw new AccessDeniedException("No authenticated principal on the request");
        }
        try {
            return customerOf(jwtAuthentication.getToken());
        } catch (JwtException | IllegalArgumentException unusable) {
            throw new InvalidBearerTokenException(unusable.getMessage(), unusable);
        }
    }

    /** The token's customer, or {@code AccessDeniedException} when it belongs to anyone else. */
    private static CustomerPrincipal customerOf(Jwt jwt) {
        List<String> claimed = jwt.getClaimAsStringList("authorities");
        Set<String> authorities = claimed == null ? Set.of() : Set.copyOf(claimed);

        boolean notACustomer = "guest".equals(jwt.getClaimAsString("typ"))
                || authorities.contains("ROLE_GUEST")
                || authorities.contains("ROLE_ADMIN")
                || authorities.contains("ROLE_SUPPLIER");
        if (notACustomer) {
            throw new AccessDeniedException("Principal is not a CustomerRole");
        }
        return new CustomerPrincipal(
                requireUuid(jwt.getSubject()),
                jwt.getClaimAsString("name"),
                jwt.getClaimAsString("email"));
    }

    /** The {@code sub} claim as a UUID, or {@link BadJwtException} — never an NPE from a null subject. */
    private static UUID requireUuid(String subject) {
        if (subject == null || subject.isBlank()) {
            throw new BadJwtException("token is missing the required 'sub' claim");
        }
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException notAUuid) {
            throw new BadJwtException("token claim 'sub' is not a UUID", notAUuid);
        }
    }
}
