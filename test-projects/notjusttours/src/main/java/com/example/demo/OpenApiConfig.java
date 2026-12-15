package com.example.demo;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springdoc.core.customizers.GlobalOperationCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The generated API documentation — what springdoc adds on top of the controllers and Bean Validation.
 *
 * <p>Springdoc derives paths, parameters, bodies and constraints from the code; this class supplies what it
 * cannot infer: the title and running version, how a caller authenticates, one spec <em>per audience</em>, and
 * tags that mean something. Root package on purpose (beside {@link TimeConfig}): it is not a module's concern,
 * and it must see every module's controllers.
 *
 * <p><strong>Tags = modules.</strong> Left alone, springdoc tags each operation with its controller's class name
 * (152 controllers → 152 headings). Instead every operation is tagged with the Modulith module its controller
 * lives in — read from the package, {@code com.example.demo.<module>.…} — so Swagger UI groups by the same
 * names the codebase does, and a controller added tomorrow lands under the right heading with no annotation.
 *
 * <p><strong>Groups = audiences.</strong> {@code admin} ({@code /api/admin/**}), {@code supplier}
 * ({@code /api/supplier/**}), {@code storefront} (everything else under {@code /api/**} — public catalogue, cart,
 * orders, customer self-service, auth) and {@code all}. Each is its own document at
 * {@code /v3/api-docs/<group>} and a dropdown entry in the UI; the storefront one is the handoff contract the
 * frontend repo builds against.
 *
 * <p>Both surfaces are admin-only (see {@code ActuatorSecurityConfig}) — the spec discloses the entire API,
 * constraint messages included.
 */
@Configuration
class OpenApiConfig {

    static final String SESSION_COOKIE = "sessionCookie";
    static final String BEARER = "bearerToken";
    private static final String BASE_PACKAGE = "com.example.demo.";

    @Bean
    OpenAPI notJustToursOpenApi(ObjectProvider<BuildProperties> build) {
        BuildProperties props = build.getIfAvailable();
        String version = props == null ? "dev" : props.getVersion();
        return new OpenAPI()
                .info(new Info()
                        .title("Not Just Tours API")
                        .version(version)
                        .description(DESCRIPTION))
                .components(new Components()
                        .addSecuritySchemes(SESSION_COOKIE, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .name("access_token")
                                .description("The JWT set at sign-in as an HttpOnly cookie — what browsers use. "
                                        + "State-changing requests must also echo the XSRF-TOKEN cookie in the "
                                        + "X-XSRF-TOKEN header (double submit)."))
                        .addSecuritySchemes(BEARER, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("The same JWT as an Authorization: Bearer header — for non-browser "
                                        + "clients; no CSRF header needed on this path.")))
                .addSecurityItem(new SecurityRequirement().addList(SESSION_COOKIE))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    @Bean
    GroupedOpenApi adminApi() {
        return GroupedOpenApi.builder()
                .group("admin")
                .displayName("Admin console")
                .pathsToMatch("/api/admin/**")
                .build();
    }

    @Bean
    GroupedOpenApi supplierApi() {
        return GroupedOpenApi.builder()
                .group("supplier")
                .displayName("Supplier portal")
                .pathsToMatch("/api/supplier/**")
                .build();
    }

    @Bean
    GroupedOpenApi storefrontApi() {
        return GroupedOpenApi.builder()
                .group("storefront")
                .displayName("Storefront (public, cart, customer, auth)")
                .pathsToMatch("/api/**")
                .pathsToExclude("/api/admin/**", "/api/supplier/**")
                .build();
    }

    @Bean
    GroupedOpenApi allApi() {
        return GroupedOpenApi.builder()
                .group("all")
                .displayName("Everything")
                .pathsToMatch("/api/**")
                .build();
    }

    /** Every operation is tagged with the module its controller belongs to — nothing else. */
    @Bean
    GlobalOperationCustomizer moduleTagCustomizer() {
        return (Operation operation, org.springframework.web.method.HandlerMethod handlerMethod) -> {
            operation.setTags(List.of(moduleOf(handlerMethod.getBeanType().getPackageName())));
            return operation;
        };
    }

    /**
     * Declares the tags actually used, alphabetically, at the top of each document — Swagger UI then lists the
     * modules in a stable order, and a reader of the raw spec sees the module list without scanning every path.
     */
    @Bean
    GlobalOpenApiCustomizer declaredTagsCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            TreeSet<String> used = new TreeSet<>();
            openApi.getPaths().values().forEach(item -> item.readOperations()
                    .forEach(op -> {
                        if (op.getTags() != null) {
                            used.addAll(op.getTags());
                        }
                    }));
            openApi.setTags(used.stream()
                    .map(name -> new Tag().name(name).description("The `" + name + "` module's endpoints."))
                    .sorted(Comparator.comparing(Tag::getName))
                    .toList());
        };
    }

    /** {@code com.example.demo.catalog.internal.web.X} → {@code catalog}; anything outside the tree → {@code other}. */
    static String moduleOf(String packageName) {
        if (!packageName.startsWith(BASE_PACKAGE)) {
            return "other";
        }
        String rest = packageName.substring(BASE_PACKAGE.length());
        int dot = rest.indexOf('.');
        return dot < 0 ? rest : rest.substring(0, dot);
    }

    private static final String DESCRIPTION = """
            The Not Just Tours platform API — one HTTP surface serving three audiences, each documented as its own \
            group (top-right dropdown): **Admin console** (`/api/admin/**`, role ADMIN — some areas additionally \
            need a granted permission, e.g. `/api/admin/admins/**` needs `MANAGE_ADMINS`), **Supplier portal** \
            (`/api/supplier/**`, role SUPPLIER) and **Storefront** (everything else: public catalogue, cart and \
            orders, customer self-service, sign-in). Tags are the backend's Modulith modules.

            **Authentication.** A JWT issued at sign-in (`POST /api/auth/login`), carried either as the HttpOnly \
            `access_token` cookie (browsers) or as `Authorization: Bearer …`. Cookie callers must send the \
            `XSRF-TOKEN` cookie's value back in the `X-XSRF-TOKEN` header on every non-GET request. `GET /api/me` \
            describes the current session, including an admin's granted permission codes.

            **Errors.** Every `/api/**` failure is an RFC 9457 problem body (`application/json`): \
            `{type, title, status, detail, code, message}` — `code` is the machine-readable key clients switch on \
            (a failure's simple class name, e.g. `SlugAlreadyExists`, or a framework code such as \
            `MALFORMED_REQUEST`); `message` mirrors `detail`.

            **Conventions.** Lists are paged as `{items, page, size, total}` (page is 0-based); language keys in \
            translated fields are enum names (`ENGLISH`, `GERMAN`, …); instants are ISO-8601 UTC strings; money is \
            `{amount, currency}` — a decimal number and an ISO-4217 code.
            """;
}
