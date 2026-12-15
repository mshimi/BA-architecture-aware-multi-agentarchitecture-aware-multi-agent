package com.example.demo.excursionref.internal.web;

import com.example.demo.excursionref.CategoryUseCase;
import com.example.demo.excursionref.CategoryView;
import com.example.demo.excursionref.ExcursionRefException;
import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.ExcursionRefSearch;
import com.example.demo.excursionref.internal.application.ExcursionRefPatches;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslationLength;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin API for excursion categories ({@code /api/admin/categories}; ROLE_ADMIN). Translatable name +
 * sort order + cover image. The list returns {@link CategoryView.Summary}s; {@code GET /{id}?view=summary|
 * detail} returns the summary or the full {@link CategoryView.Detail} (default detail).
 */
@RestController
@RequestMapping("/api/admin/categories")
class CategoryAdminController {

    private final CategoryUseCase categories;
    private final ExcursionRefQueries queries;
    private final ExcursionRefPatches patches;

    CategoryAdminController(CategoryUseCase categories, ExcursionRefQueries queries, ExcursionRefPatches patches) {
        this.categories = categories;
        this.queries = queries;
        this.patches = patches;
    }

    /** {@code ?view=summary|detail} (default summary) selects the shape of the page items. */
    @GetMapping
    Page<CategoryView> list(@RequestParam(value = "q", required = false) String query,
                            @RequestParam(value = "active", required = false) Boolean active,
                            @RequestParam(value = "sort", required = false) ExcursionRefSearch.Category.Sort sort,
                            @RequestParam(value = "dir", defaultValue = "asc") String dir,
                            @RequestParam(value = "view", defaultValue = "summary") String view,
                            @RequestParam(value = "page", defaultValue = "0") int page,
                            @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchCategories(
                new ExcursionRefSearch.Category(query, active, sort, ListParams.desc(dir), page, size),
                ListParams.detailed(view));
    }

    /**
     * The whole list — active and inactive — in canonical order, unpaged: what the console's Arrange view edits.
     * Declared as a literal segment so it never reads as {@code /{id}}.
     */
    @GetMapping("/order")
    List<CategoryView.Detail> order() {
        return queries.categoryDetails();
    }

    /**
     * Re-sequence the whole list in one transaction: {@code ids} is a permutation of every category, first =
     * position 0. 422 {@code InvalidReorder} when it is not.
     */
    @PutMapping("/order")
    ResponseEntity<Void> reorder(@Valid @RequestBody ReorderRequest request) {
        categories.reorder(new CategoryUseCase.Reorder(request.ids()));
        return ResponseEntity.noContent().build();
    }

    /** {@code ?view=summary|detail} (default detail). */
    @GetMapping("/{id}")
    CategoryView get(@PathVariable UUID id,
                     @RequestParam(value = "view", defaultValue = "detail") String view) {
        return ListParams.summary(view)
                ? queries.categorySummary(id).orElseThrow(() -> new ExcursionRefException.CategoryNotFound(id))
                : queries.category(id).orElseThrow(() -> new ExcursionRefException.CategoryNotFound(id));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt admin) {
        UUID id = categories.create(new CategoryUseCase.Create(
                request.name(), request.sortOrder(), null, createdBy(admin))); // null sortOrder = append at end
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /** Partial update; the supplied groups are applied atomically in one transaction (W5). */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        patches.patchCategory(id, request.name(), request.active(), request.sortOrder());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/image")
    ResponseEntity<Void> uploadImage(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        categories.setCoverImage(new CategoryUseCase.SetCoverImage(id, file));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/image")
    ResponseEntity<Void> removeImage(@PathVariable UUID id) {
        categories.removeCoverImage(new CategoryUseCase.RemoveCoverImage(id));
        return ResponseEntity.noContent().build();
    }

    private static String createdBy(Jwt admin) {
        String email = admin.getClaimAsString("email");
        return email != null ? email : admin.getSubject();
    }

    // @TranslationLength budgets the serialized {lang: text} map into the varchar(4000) column (W8).
    record CreateRequest(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 150) Translated<String> name,
            Integer sortOrder) {
    }

    record UpdateRequest(
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 150) Translated<String> name,
            Boolean active,
            Integer sortOrder) {
    }

    record CreatedResponse(UUID id) {
    }

    /** The full new order — every category, first = position 0. */
    record ReorderRequest(@NotNull(message = "ids is required") List<@NotNull UUID> ids) {
    }
}
