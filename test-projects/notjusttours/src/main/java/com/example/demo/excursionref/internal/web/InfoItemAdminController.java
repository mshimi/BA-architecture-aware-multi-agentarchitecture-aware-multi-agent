package com.example.demo.excursionref.internal.web;

import com.example.demo.excursionref.ExcursionRefException;
import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.ExcursionRefSearch;
import com.example.demo.excursionref.InfoItemUseCase;
import com.example.demo.excursionref.InfoItemView;
import com.example.demo.excursionref.InfoType;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for reusable info items ({@code /api/admin/info-items}; ROLE_ADMIN). Translatable text +
 * {@link InfoType}; no slug, no image. The list returns {@link InfoItemView.Summary}s; {@code GET /{id}?view=
 * summary|detail} returns the summary or the full {@link InfoItemView.Detail} (default detail).
 */
@RestController
@RequestMapping("/api/admin/info-items")
class InfoItemAdminController {

    private final InfoItemUseCase infoItems;
    private final ExcursionRefQueries queries;
    private final ExcursionRefPatches patches;

    InfoItemAdminController(InfoItemUseCase infoItems, ExcursionRefQueries queries, ExcursionRefPatches patches) {
        this.infoItems = infoItems;
        this.queries = queries;
        this.patches = patches;
    }

    /** {@code ?view=summary|detail} (default summary) selects the shape of the page items. */
    @GetMapping
    Page<InfoItemView> list(@RequestParam(value = "q", required = false) String query,
                            @RequestParam(value = "active", required = false) Boolean active,
                            @RequestParam(value = "type", required = false) InfoType type,
                            @RequestParam(value = "sort", required = false) ExcursionRefSearch.InfoItem.Sort sort,
                            @RequestParam(value = "dir", defaultValue = "asc") String dir,
                            @RequestParam(value = "view", defaultValue = "summary") String view,
                            @RequestParam(value = "page", defaultValue = "0") int page,
                            @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchInfoItems(
                new ExcursionRefSearch.InfoItem(query, active, type, sort, ListParams.desc(dir), page, size),
                ListParams.detailed(view));
    }

    /**
     * Every item of ONE type — active and inactive — in canonical order, unpaged: what the console's Arrange view
     * edits. Positions are a sequence per type, so the type is required.
     */
    @GetMapping("/order")
    List<InfoItemView.Detail> order(@RequestParam("type") InfoType type) {
        return queries.infoItemDetails(type);
    }

    /**
     * Re-sequence every item of one type in one transaction: {@code ids} is a permutation of all items of
     * {@code type}, first = position 0. 422 {@code InvalidReorder} when it is not.
     */
    @PutMapping("/order")
    ResponseEntity<Void> reorder(@Valid @RequestBody ReorderRequest request) {
        infoItems.reorder(new InfoItemUseCase.Reorder(request.type(), request.ids()));
        return ResponseEntity.noContent().build();
    }

    /** {@code ?view=summary|detail} (default detail). */
    @GetMapping("/{id}")
    InfoItemView get(@PathVariable UUID id,
                     @RequestParam(value = "view", defaultValue = "detail") String view) {
        return ListParams.summary(view)
                ? queries.infoItemSummary(id).orElseThrow(() -> new ExcursionRefException.InfoItemNotFound(id))
                : queries.infoItem(id).orElseThrow(() -> new ExcursionRefException.InfoItemNotFound(id));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt admin) {
        UUID id = infoItems.create(new InfoItemUseCase.Create(
                request.text(), request.type(), request.sortOrder(), createdBy(admin))); // null = append at end
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /** Partial update; the supplied groups are applied atomically in one transaction (W5). */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        patches.patchInfoItem(id, request.text(), request.type(), request.active(), request.sortOrder());
        return ResponseEntity.noContent().build();
    }

    private static String createdBy(Jwt admin) {
        String email = admin.getClaimAsString("email");
        return email != null ? email : admin.getSubject();
    }

    // @TranslationLength budgets the serialized {lang: text} map into the varchar(4000) column (W8).
    record CreateRequest(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 250) Translated<String> text,
            @NotNull InfoType type,
            Integer sortOrder) {
    }

    record UpdateRequest(
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 250) Translated<String> text,
            InfoType type,
            Boolean active,
            Integer sortOrder) {
    }

    record CreatedResponse(UUID id) {
    }

    /** The full new order of one type — every item of that type, first = position 0. */
    record ReorderRequest(@NotNull(message = "type is required") InfoType type,
                          @NotNull(message = "ids is required") List<@NotNull UUID> ids) {
    }
}
