package com.example.demo.security.internal.web;

import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.CurrentAuthenticated;
import com.example.demo.security.CurrentCustomer;
import com.example.demo.security.CurrentGuest;
import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.CurrentUser;
import com.example.demo.security.UserRole;
import com.example.demo.shared.web.SupplierAccessGate;
import com.example.demo.security.internal.authority.SecurityMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.MethodParameter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Resolves the {@code @Current*} parameter annotations into a {@link UserRole}, rebuilt from the request's
 * access token via {@link SecurityMapper#fromJwt}. One resolver covers every annotation; each enforces its
 * own contract, rejecting a mismatch with {@link AccessDeniedException} (→ 403):
 *
 * <ul>
 *   <li>{@link CurrentUser} — the base role, guest or signed-in. Never null: the security chain guarantees
 *       an authenticated principal (a tokenless request is already 401 and never reaches here).</li>
 *   <li>{@link CurrentAuthenticated} — any signed-in {@link UserRole.AuthenticatedRole}; rejects guests.</li>
 *   <li>{@link CurrentAdmin} / {@link CurrentSupplier} / {@link CurrentCustomer} — the specific role.</li>
 *   <li>{@link CurrentGuest} — a {@link UserRole.GuestRole}; rejects signed-in users.</li>
 * </ul>
 *
 * <p>{@code @CurrentSupplier} additionally consults the {@link SupplierAccessGate}: a token whose supplier
 * has since been suspended or deactivated is rejected (403) even though its signature and claims are still
 * valid — JWTs are stateless, so supplier revocation must happen here, where the role is used (supplier F5).
 */
class CurrentPrincipalArgumentResolver implements HandlerMethodArgumentResolver {

    private final ObjectProvider<SupplierAccessGate> supplierAccess;

    CurrentPrincipalArgumentResolver(ObjectProvider<SupplierAccessGate> supplierAccess) {
        this.supplierAccess = supplierAccess;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentUser.class)
                || parameter.hasParameterAnnotation(CurrentAuthenticated.class)
                || parameter.hasParameterAnnotation(CurrentAdmin.class)
                || parameter.hasParameterAnnotation(CurrentSupplier.class)
                || parameter.hasParameterAnnotation(CurrentCustomer.class)
                || parameter.hasParameterAnnotation(CurrentGuest.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        UserRole role = currentRole();

        if (parameter.hasParameterAnnotation(CurrentGuest.class)) {
            return require(role, UserRole.GuestRole.class);
        }
        if (parameter.hasParameterAnnotation(CurrentAdmin.class)) {
            return require(role, UserRole.AdminRole.class);
        }
        if (parameter.hasParameterAnnotation(CurrentSupplier.class)) {
            return requireLiveSupplier(require(role, UserRole.SupplierRole.class));
        }
        if (parameter.hasParameterAnnotation(CurrentCustomer.class)) {
            return require(role, UserRole.CustomerRole.class);
        }
        if (parameter.hasParameterAnnotation(CurrentAuthenticated.class)) {
            return require(role, UserRole.AuthenticatedRole.class);
        }
        // @CurrentUser — any role.
        return role;
    }

    /**
     * The current principal as a {@link UserRole}. A non-JWT principal (the frontend-key filter's
     * {@code UsernamePasswordAuthenticationToken}) is an {@link AccessDeniedException} → 403, as documented on
     * the {@code @Current*} annotations.
     *
     * <p>A token that is signature-valid but <em>unusable</em> — a claim renamed by a deploy, a hand-minted ops
     * token, a second issuer sharing the key — is reported as {@link InvalidBearerTokenException} → 401, the same
     * answer an expired or malformed token already gets, because the actionable next step is the same: get a new
     * token. Before A1 it was an NPE out of this method, i.e. a 500 on every {@code @Current*} endpoint.
     */
    private static UserRole currentRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            throw new AccessDeniedException("No authenticated principal on the request");
        }
        try {
            return SecurityMapper.fromJwt(jwtAuthentication.getToken());
        } catch (JwtException | IllegalArgumentException unusable) {
            throw new InvalidBearerTokenException(unusable.getMessage(), unusable);
        }
    }

    private static <T extends UserRole> T require(UserRole role, Class<T> expected) {
        if (expected.isInstance(role)) {
            return expected.cast(role);
        }
        throw new AccessDeniedException("Principal is not a " + expected.getSimpleName());
    }

    /**
     * The live supplier-status check (see class Javadoc). Skipped when no {@link SupplierAccessGate} bean
     * exists — that only happens in test slices without the supplier module; the full application always
     * provides one, and with it present an unknown or non-active supplier fails closed.
     */
    private UserRole.SupplierRole requireLiveSupplier(UserRole.SupplierRole role) {
        SupplierAccessGate gate = supplierAccess.getIfAvailable();
        if (gate != null && !gate.allowsSupplierAccess(role.supplierId())) {
            throw new AccessDeniedException("The supplier account is suspended or deactivated");
        }
        return role;
    }
}
