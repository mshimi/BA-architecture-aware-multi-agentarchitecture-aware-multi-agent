package com.example.demo.content.internal.web;

import com.example.demo.content.internal.application.CreateFaqUseCase;
import com.example.demo.content.internal.application.DeleteFaqUseCase;
import com.example.demo.content.internal.application.SetFaqActiveUseCase;
import com.example.demo.content.internal.domain.faq.FaqCategory;
import com.example.demo.content.internal.infrastructure.ContentFrontendRevalidator;
import com.example.demo.content.internal.queries.FaqQueries;
import com.example.demo.content.internal.queries.FaqView;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.SupportedLanguages;
import com.example.demo.shared.domain.i18n.TranslationLength;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.web.ApiProblem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin surface for FAQs ({@code /api/admin/faqs}, ROLE_ADMIN via the global admin rule). List every FAQ (active or
 * not), add a new one, remove one, or activate / deactivate it. Every mutation busts the storefront's forever-cached
 * FAQ list. An unknown id on activate / deactivate is {@code 404}.
 */
@RestController
@RequestMapping("/api/admin/faqs")
class FaqAdminController {

    private final FaqQueries queries;
    private final CreateFaqUseCase create;
    private final com.example.demo.content.internal.application.EditFaqUseCase edit;
    private final com.example.demo.content.internal.application.ReorderFaqsUseCase reorder;
    private final DeleteFaqUseCase delete;
    private final SetFaqActiveUseCase setActive;
    private final ContentFrontendRevalidator frontendRevalidator;

    FaqAdminController(FaqQueries queries, CreateFaqUseCase create,
            com.example.demo.content.internal.application.EditFaqUseCase edit,
            com.example.demo.content.internal.application.ReorderFaqsUseCase reorder,
            DeleteFaqUseCase delete, SetFaqActiveUseCase setActive,
            ContentFrontendRevalidator frontendRevalidator) {
        this.queries = queries;
        this.create = create;
        this.edit = edit;
        this.reorder = reorder;
        this.delete = delete;
        this.setActive = setActive;
        this.frontendRevalidator = frontendRevalidator;
    }

    @GetMapping
    List<FaqView> all() {
        return queries.allFaqs();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedFaq add(@Valid @RequestBody CreateFaqRequest request) {
        UUID id = create.create(request.category(), request.question(), request.answer());
        return new CreatedFaq(id);
    }

    /** Replace a FAQ's category and texts (same payload shape as create); position and active state stay. */
    @org.springframework.web.bind.annotation.PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@PathVariable UUID id, @Valid @RequestBody CreateFaqRequest request) {
        edit.edit(id, request.category(), request.question(), request.answer());
    }

    /**
     * Rewrite the whole display order. The literal path wins over {@code /{id}} (a UUID-typed variable never
     * matches "order"). The list must name every FAQ exactly once — a partial list is refused with 400.
     */
    @org.springframework.web.bind.annotation.PutMapping("/order")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reorder(@Valid @RequestBody ReorderRequest request) {
        reorder.reorder(request.orderedIds());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable UUID id) {
        delete.delete(id);
    }

    /**
     * Manually bust the frontend's forever-cached FAQ list — the same webhook every FAQ change fires
     * automatically, for when the frontend's cache is stale for any other reason (a redeploy, a missed
     * webhook). 204 when the frontend acknowledged; 409 when the frontend integration is not configured;
     * 502 when the webhook call failed.
     */
    @PostMapping("/revalidate-frontend")
    ResponseEntity<?> revalidateFrontend() {
        ContentFrontendRevalidator.Outcome outcome =
                frontendRevalidator.revalidate(ContentFrontendRevalidator.Target.FAQS);
        return switch (outcome.status()) {
            case REVALIDATED -> ResponseEntity.noContent().build();
            case NOT_CONFIGURED ->
                    ApiProblem.response(HttpStatus.CONFLICT, "REVALIDATION_NOT_CONFIGURED", outcome.detail());
            case FAILED ->
                    ApiProblem.response(HttpStatus.BAD_GATEWAY, "FRONTEND_REVALIDATION_FAILED", outcome.detail());
        };
    }

    @PostMapping("/{id}/activate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void activate(@PathVariable UUID id) {
        setActive.setActive(id, true);
    }

    @PostMapping("/{id}/deactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(@PathVariable UUID id) {
        setActive.setActive(id, false);
    }

    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<ProblemDetail> notFound(NoSuchElementException ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, "FAQ_NOT_FOUND", ex.getMessage());
    }

    /**
     * New-FAQ payload: its category and translated question / answer. Constrained rather than trusted — an absent
     * field used to reach the aggregate and surface as a bodiless 500 instead of telling the admin what was missing.
     * English is the required language (it is the fallback every storefront read resolves against).
     */
    record CreateFaqRequest(
            @NotNull(message = "category is required")
            FaqCategory category,

            @NotNull(message = "question is required")
            @RequiredLanguages(Language.ENGLISH)
            @SupportedLanguages
            @NoBlankTranslations
            @TranslationLength(max = 300)
            Translated<String> question,

            @NotNull(message = "answer is required")
            @RequiredLanguages(Language.ENGLISH)
            @SupportedLanguages
            @NoBlankTranslations
            @TranslationLength(max = 4000)
            Translated<String> answer) {
    }

    record CreatedFaq(UUID id) {
    }

    record ReorderRequest(@jakarta.validation.constraints.NotEmpty List<UUID> orderedIds) {
    }
}
