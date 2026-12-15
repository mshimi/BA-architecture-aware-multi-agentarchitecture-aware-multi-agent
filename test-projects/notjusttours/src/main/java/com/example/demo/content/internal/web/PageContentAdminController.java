package com.example.demo.content.internal.web;

import com.example.demo.content.internal.application.ResetPageContentUseCase;
import com.example.demo.content.internal.application.SavePageContentUseCase;
import com.example.demo.content.internal.application.SetPageLocaleReadinessUseCase;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.infrastructure.ContentFrontendRevalidator;
import com.example.demo.content.internal.queries.PageContentQueries;
import com.example.demo.content.internal.queries.PageContentView;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.web.ApiProblem;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin surface for page content ({@code /api/admin/pages/**}, ROLE_ADMIN via the global admin rule). Read a page (its
 * ordered sections + audit stamp — including hidden ones, so they can be toggled), replace all its sections wholesale
 * — the page is edited and saved as a unit, so texts / images / section copy change with no code change — or reset it
 * back to the copy the application ships with. Sections are typed and polymorphic (each carries its {@code type}
 * discriminator); the body is the ordered list of them. Writing to an unregistered page key is {@code 404}; a section
 * list with a blank / duplicated key or a type foreign to the page is {@code 400}. Failures are shaped by
 * {@link ContentExceptionAdvice}.
 */
@RestController
@RequestMapping("/api/admin/pages")
class PageContentAdminController {

    private final PageContentQueries queries;
    private final SavePageContentUseCase save;
    private final ResetPageContentUseCase reset;
    private final SetPageLocaleReadinessUseCase setReadiness;
    private final ContentFrontendRevalidator frontendRevalidator;

    PageContentAdminController(PageContentQueries queries, SavePageContentUseCase save, ResetPageContentUseCase reset,
            SetPageLocaleReadinessUseCase setReadiness, ContentFrontendRevalidator frontendRevalidator) {
        this.queries = queries;
        this.save = save;
        this.reset = reset;
        this.setReadiness = setReadiness;
        this.frontendRevalidator = frontendRevalidator;
    }

    @GetMapping("/{key}")
    ResponseEntity<PageContentView> page(@PathVariable String key) {
        return queries.page(key).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Replace all of the page's sections (in the given order). */
    @PutMapping("/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void replace(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String key,
            @Valid @RequestBody List<Section> sections) {
        save.replaceSections(key, sections, admin.id());
    }

    /**
     * Discard the page's saved override so the copy the application ships with is served again — the way back from an
     * edit that went wrong. Idempotent: resetting a page that was never saved is a no-op.
     */
    @DeleteMapping("/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetToDefaults(@PathVariable String key) {
        reset.reset(key);
    }

    /** The page's ready-for-indexing locale codes (SEO batch 3) — {@code ["en"]} until anything is flagged. */
    @GetMapping("/{key}/locale-readiness")
    LocaleReadinessView localeReadiness(@PathVariable String key) {
        return new LocaleReadinessView(queries.localeReadiness(key));
    }

    /** Replace the page's ready locales wholesale (enum names, e.g. {@code GERMAN}; English implied). */
    @PutMapping("/{key}/locale-readiness")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void replaceLocaleReadiness(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String key,
            @Valid @RequestBody LocaleReadinessInput input) {
        setReadiness.replace(key, input.locales(), admin.id());
    }

    record LocaleReadinessView(java.util.List<String> locales) {
    }

    record LocaleReadinessInput(
            @jakarta.validation.constraints.NotNull java.util.Set<com.example.demo.language.Language> locales) {
    }

    /**
     * Manually bust the frontend's forever-cached page content — the same webhook every page save fires
     * automatically, for when the frontend's cache is stale for any other reason (a redeploy, a missed
     * webhook). 204 when the frontend acknowledged; 409 when the frontend integration is not configured;
     * 502 when the webhook call failed.
     */
    @PostMapping("/revalidate-frontend")
    ResponseEntity<?> revalidateFrontend() {
        ContentFrontendRevalidator.Outcome outcome =
                frontendRevalidator.revalidate(ContentFrontendRevalidator.Target.CONTENT);
        return switch (outcome.status()) {
            case REVALIDATED -> ResponseEntity.noContent().build();
            case NOT_CONFIGURED ->
                    ApiProblem.response(HttpStatus.CONFLICT, "REVALIDATION_NOT_CONFIGURED", outcome.detail());
            case FAILED ->
                    ApiProblem.response(HttpStatus.BAD_GATEWAY, "FRONTEND_REVALIDATION_FAILED", outcome.detail());
        };
    }
}
