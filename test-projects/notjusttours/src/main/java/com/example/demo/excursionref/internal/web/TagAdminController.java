package com.example.demo.excursionref.internal.web;

import com.example.demo.excursionref.ExcursionRefException;
import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.ExcursionRefSearch;
import com.example.demo.excursionref.TagUseCase;
import com.example.demo.excursionref.TagView;
import com.example.demo.excursionref.internal.application.ExcursionRefPatches;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for excursion tags ({@code /api/admin/tags}; ROLE_ADMIN). Translatable keyword with a unique
 * slug derived from the English name at creation; no image. The list returns {@link TagView.Summary}s;
 * {@code GET /{id}?view=summary|detail} returns the summary or the full {@link TagView.Detail} (default
 * detail).
 */
@RestController
@RequestMapping("/api/admin/tags")
class TagAdminController {

    private final TagUseCase tags;
    private final ExcursionRefQueries queries;
    private final ExcursionRefPatches patches;

    TagAdminController(TagUseCase tags, ExcursionRefQueries queries, ExcursionRefPatches patches) {
        this.tags = tags;
        this.queries = queries;
        this.patches = patches;
    }

    /** {@code ?view=summary|detail} (default summary) selects the shape of the page items. */
    @GetMapping
    Page<TagView> list(@RequestParam(value = "q", required = false) String query,
                       @RequestParam(value = "active", required = false) Boolean active,
                       @RequestParam(value = "sort", required = false) ExcursionRefSearch.Tag.Sort sort,
                       @RequestParam(value = "dir", defaultValue = "asc") String dir,
                       @RequestParam(value = "view", defaultValue = "summary") String view,
                       @RequestParam(value = "page", defaultValue = "0") int page,
                       @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchTags(
                new ExcursionRefSearch.Tag(query, active, sort, ListParams.desc(dir), page, size),
                ListParams.detailed(view));
    }

    /** {@code ?view=summary|detail} (default detail). */
    @GetMapping("/{id}")
    TagView get(@PathVariable UUID id, @RequestParam(value = "view", defaultValue = "detail") String view) {
        return ListParams.summary(view)
                ? queries.tagSummary(id).orElseThrow(() -> new ExcursionRefException.TagNotFound(id))
                : queries.tag(id).orElseThrow(() -> new ExcursionRefException.TagNotFound(id));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt admin) {
        UUID id = tags.create(new TagUseCase.Create(request.name(), createdBy(admin)));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /** Partial update; the supplied groups are applied atomically in one transaction (W5). */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        patches.patchTag(id, request.name(), request.active());
        return ResponseEntity.noContent().build();
    }

    private static String createdBy(Jwt admin) {
        String email = admin.getClaimAsString("email");
        return email != null ? email : admin.getSubject();
    }

    record CreateRequest(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name) {
    }

    record UpdateRequest(
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name,
            Boolean active) {
    }

    record CreatedResponse(UUID id) {
    }
}
