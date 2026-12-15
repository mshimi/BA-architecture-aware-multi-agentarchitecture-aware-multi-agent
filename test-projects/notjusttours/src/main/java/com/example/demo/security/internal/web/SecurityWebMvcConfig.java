package com.example.demo.security.internal.web;

import com.example.demo.security.TokenService;
import com.example.demo.shared.web.SupplierAccessGate;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Registers the security module's web extensions — the argument resolvers that let any controller inject the
 * current principal without touching the {@code SecurityContext}: {@link CurrentPrincipalArgumentResolver} for
 * the strict {@code @Current*} annotations (403 when the required principal is absent), and
 * {@link CurrentVisitorIdArgumentResolver} for the lenient {@link com.example.demo.security.CurrentVisitorId}
 * (the current visitor's id — guest or signed-in — or {@code null}, safe on the token-blind
 * {@code /api/public/**} reads).
 */
@Configuration
class SecurityWebMvcConfig implements WebMvcConfigurer {

    private final TokenService tokens;
    private final ObjectProvider<SupplierAccessGate> supplierAccess;

    SecurityWebMvcConfig(TokenService tokens, ObjectProvider<SupplierAccessGate> supplierAccess) {
        this.tokens = tokens;
        this.supplierAccess = supplierAccess;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new CurrentPrincipalArgumentResolver(supplierAccess));
        resolvers.add(new CurrentVisitorIdArgumentResolver(tokens));
    }
}
