package com.example.demo.language.internal.web;

import com.example.demo.language.Language;
import com.example.demo.language.LanguageAdminQueries;
import com.example.demo.language.LanguageCommands;
import com.example.demo.language.LanguageView;
import com.example.demo.language.ManageRequiredUseCase;
import com.example.demo.language.ManageServiceActivationUseCase;
import com.example.demo.language.ManageWebActivationUseCase;
import com.example.demo.language.RegisterLanguageUseCase;
import com.example.demo.language.internal.domain.LanguageAlreadyRegistered;
import com.example.demo.language.internal.infrastructure.LanguageFrontendRevalidator;
import com.example.demo.shared.web.ApiProblem;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for managing supported languages ({@code /api/admin/languages}; restricted to
 * {@code ROLE_ADMIN} by {@code AdminApiRules}). Exposes the {@code language} module's use cases — register
 * a language, toggle its service-side (booking) and public-web (switcher) activation — plus the admin read
 * side ({@link LanguageAdminQueries}). The path {@code {code}} is the ISO 639-1 code (e.g. {@code de}).
 *
 * <p>Reads the caller from the framework {@link Jwt} rather than the {@code security} module's
 * {@code @CurrentAdmin}: the {@code security} module depends on {@code language} (it reads the language
 * vocabulary for locale preferences), so depending back on it would create a module cycle. The
 * {@code /api/admin/**} chain already guarantees the caller is an admin.
 */
@RestController
@RequestMapping("/api/admin/languages")
class LanguageAdminController {

    private final LanguageAdminQueries adminQueries;
    private final RegisterLanguageUseCase register;
    private final ManageServiceActivationUseCase serviceActivation;
    private final ManageWebActivationUseCase webActivation;
    private final ManageRequiredUseCase requiredActivation;
    private final LanguageFrontendRevalidator frontendRevalidator;

    LanguageAdminController(LanguageAdminQueries adminQueries, RegisterLanguageUseCase register,
                            ManageServiceActivationUseCase serviceActivation, ManageWebActivationUseCase webActivation,
                            ManageRequiredUseCase requiredActivation, LanguageFrontendRevalidator frontendRevalidator) {
        this.adminQueries = adminQueries;
        this.register = register;
        this.serviceActivation = serviceActivation;
        this.webActivation = webActivation;
        this.requiredActivation = requiredActivation;
        this.frontendRevalidator = frontendRevalidator;
    }

    /** The languages registered in the database, ordered by sort order. */
    @GetMapping
    List<LanguageResponse> list() {
        return adminQueries.getAllInDb().stream().map(LanguageAdminController::toResponse).toList();
    }

    /** Supported languages not yet registered — the candidates an admin can add. */
    @GetMapping("/registerable")
    List<RegisterableResponse> registerable() {
        return adminQueries.getRegisterable().stream()
                .map(language -> new RegisterableResponse(
                        language.code(), language.nameEnglish(), language.nameNative(), language.flagEmoji()))
                .toList();
    }

    /** Register a new supported language. */
    @PostMapping
    ResponseEntity<Void> register(@RequestBody RegisterLanguageRequest request, @AuthenticationPrincipal Jwt admin) {
        int sortOrder = request.sortOrder() == null ? 0 : request.sortOrder();
        register.execute(new LanguageCommands.LanguageRegistration(
                Language.fromCode(request.code()), sortOrder, createdBy(admin)));
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    /** Audit actor: the admin's email claim, falling back to their user id (token subject). */
    private static String createdBy(Jwt admin) {
        String email = admin.getClaimAsString("email");
        return email != null ? email : admin.getSubject();
    }

    /** Activate / deactivate a language for service-side (booking) flows. */
    @PutMapping("/{code}/service")
    ResponseEntity<Void> setServiceActivation(@PathVariable String code, @RequestBody ActivationRequest request) {
        Language language = Language.fromCode(code);
        serviceActivation.execute(request.active()
                ? new LanguageCommands.ServiceActivation(language)
                : new LanguageCommands.ServiceDeactivation(language));
        return ResponseEntity.noContent().build();
    }

    /** Activate / deactivate a language for the public web language switcher. */
    @PutMapping("/{code}/web")
    ResponseEntity<Void> setWebActivation(@PathVariable String code, @RequestBody ActivationRequest request) {
        Language language = Language.fromCode(code);
        webActivation.execute(request.active()
                ? new LanguageCommands.WebActivation(language)
                : new LanguageCommands.WebDeactivation(language));
        return ResponseEntity.noContent().build();
    }

    /**
     * Mark / unmark a language as required. Can be set only while the language is enabled for service,
     * and cannot be cleared while it is enabled for web (a web language is always required) — a violation
     * maps to 409 {@code LANGUAGE_RULE_VIOLATION}.
     */
    @PutMapping("/{code}/required")
    ResponseEntity<Void> setRequired(@PathVariable String code, @RequestBody ActivationRequest request) {
        Language language = Language.fromCode(code);
        requiredActivation.execute(request.active()
                ? new LanguageCommands.MarkRequired(language)
                : new LanguageCommands.UnmarkRequired(language));
        return ResponseEntity.noContent().build();
    }

    /**
     * Manually bust the frontend's cached language list — the same webhook every language change fires
     * automatically, for when the frontend's cache is stale for any other reason (a redeploy, a missed
     * webhook). 204 when the frontend acknowledged; 409 when the frontend integration is not configured;
     * 502 when the webhook call failed.
     */
    @PostMapping("/revalidate-frontend")
    ResponseEntity<?> revalidateFrontend() {
        LanguageFrontendRevalidator.Outcome outcome = frontendRevalidator.revalidate();
        return switch (outcome.status()) {
            case REVALIDATED -> ResponseEntity.noContent().build();
            case NOT_CONFIGURED ->
                    ApiProblem.response(HttpStatus.CONFLICT, "REVALIDATION_NOT_CONFIGURED", outcome.detail());
            case FAILED ->
                    ApiProblem.response(HttpStatus.BAD_GATEWAY, "FRONTEND_REVALIDATION_FAILED", outcome.detail());
        };
    }

    /** An unknown ISO code, or activating a language that is not registered. */
    /**
     * Re-registering an already-registered code. A conflict rather than bad input: the code is perfectly valid, it
     * simply already has a row, which registration must not overwrite (F1). Change a registered language through
     * the web/service activation, required and sort-order endpoints instead.
     */
    @ExceptionHandler(LanguageAlreadyRegistered.class)
    ResponseEntity<ProblemDetail> onAlreadyRegistered(LanguageAlreadyRegistered ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "LANGUAGE_ALREADY_REGISTERED", ex.getMessage());
    }

    /**
     * An aggregate invariant refused the transition (web while service off, required while service off,
     * unmark-required while web on). 409, not 500: the request is well-formed, the current state simply
     * forbids it — same treatment as re-registering an existing code above.
     */
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ProblemDetail> onRuleViolation(IllegalStateException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "LANGUAGE_RULE_VIOLATION", ex.getMessage());
    }

    private static LanguageResponse toResponse(LanguageView.Detail detail) {
        Language code = detail.code();
        return new LanguageResponse(code.code(), code.name(), code.nameEnglish(), code.nameNative(),
                code.locale(), code.flagEmoji(), code.direction(), detail.enabledForWeb(),
                detail.enabledForService(), detail.required(), detail.sortOrder());
    }

    /**
     * {@code enumName} is the {@link Language} constant name ("GERMAN") — the key the {@code Translated}
     * JSON maps are written under. The admin frontend derives those keys from this field rather than
     * keeping its own code→enum table in sync with this enum.
     */
    record LanguageResponse(String code, String enumName, String nameEnglish, String nameNative, String locale,
                            String flagEmoji, String direction, boolean enabledForWeb, boolean enabledForService,
                            boolean required, int sortOrder) {
    }

    record RegisterableResponse(String code, String nameEnglish, String nameNative, String flagEmoji) {
    }

    record RegisterLanguageRequest(String code, Integer sortOrder) {
    }

    record ActivationRequest(boolean active) {
    }

}
