package com.example.demo.excursionref.internal.web;

import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.excursionref.BookingFieldUseCase;
import com.example.demo.excursionref.BookingFieldView;
import com.example.demo.excursionref.ExcursionRefException;
import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.ExcursionRefSearch;
import com.example.demo.excursionref.PrefillSource;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for reusable booking fields ({@code /api/admin/booking-fields}; ROLE_ADMIN). Translatable
 * label / placeholder / help text + a {@link BookingFieldType} and (for SELECT) options; the code is
 * derived from the English label. The list returns {@link BookingFieldView.Summary}s; {@code GET /{id}?view=
 * summary|detail} returns the summary or the full {@link BookingFieldView.Detail} (default detail).
 */
@RestController
@RequestMapping("/api/admin/booking-fields")
class BookingFieldAdminController {

    private final BookingFieldUseCase bookingFields;
    private final ExcursionRefQueries queries;
    private final ExcursionRefPatches patches;

    BookingFieldAdminController(BookingFieldUseCase bookingFields, ExcursionRefQueries queries,
                                ExcursionRefPatches patches) {
        this.bookingFields = bookingFields;
        this.queries = queries;
        this.patches = patches;
    }

    /** {@code ?view=summary|detail} (default summary) selects the shape of the page items. */
    @GetMapping
    Page<BookingFieldView> list(@RequestParam(value = "q", required = false) String query,
                                @RequestParam(value = "active", required = false) Boolean active,
                                @RequestParam(value = "type", required = false) BookingFieldType type,
                                @RequestParam(value = "sort", required = false) ExcursionRefSearch.BookingField.Sort sort,
                                @RequestParam(value = "dir", defaultValue = "asc") String dir,
                                @RequestParam(value = "view", defaultValue = "summary") String view,
                                @RequestParam(value = "page", defaultValue = "0") int page,
                                @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchBookingFields(
                new ExcursionRefSearch.BookingField(query, active, type, sort, ListParams.desc(dir), page, size),
                ListParams.detailed(view));
    }

    /** {@code ?view=summary|detail} (default detail). */
    @GetMapping("/{id}")
    BookingFieldView get(@PathVariable UUID id,
                         @RequestParam(value = "view", defaultValue = "detail") String view) {
        return ListParams.summary(view)
                ? queries.bookingFieldSummary(id).orElseThrow(() -> new ExcursionRefException.BookingFieldNotFound(id))
                : queries.bookingField(id).orElseThrow(() -> new ExcursionRefException.BookingFieldNotFound(id));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt admin) {
        UUID id = bookingFields.create(new BookingFieldUseCase.Create(
                request.label(), request.placeholder(), request.helpText(), request.type(), request.selectOptions(),
                request.prefillSource(), request.sortOrder() == null ? 0 : request.sortOrder(), createdBy(admin)));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /**
     * Partial update in three independent groups: content (when {@code label} is present), type+options
     * (when {@code type} is present), and/or {@code active}. Within the content group, PATCH semantics
     * apply: an omitted {@code placeholder}/{@code helpText}/{@code prefillSource} keeps its current value;
     * clear a text by sending it empty ({@code {}}) and the prefill by sending {@code "NONE"}. Omitted
     * {@code selectOptions} keep the current list when the type is unchanged; switching to an
     * option-carrying type without options (or with an empty list) is a 400. The supplied groups are
     * applied atomically in one transaction (W5).
     */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        patches.patchBookingField(id, request.label(), request.placeholder(), request.helpText(),
                request.prefillSource(), request.type(), request.selectOptions(),
                request.active(), request.sortOrder());
        return ResponseEntity.noContent().build();
    }

    private static String createdBy(Jwt admin) {
        String email = admin.getClaimAsString("email");
        return email != null ? email : admin.getSubject();
    }

    // @TranslationLength budgets the serialized {lang: text} maps into their varchar(4000) columns (W8).
    record CreateRequest(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 150) Translated<String> label,
            @TranslationLength(max = 200) Translated<String> placeholder,
            @TranslationLength(max = 250) Translated<String> helpText,
            @NotNull BookingFieldType type,
            List<String> selectOptions,
            PrefillSource prefillSource,
            Integer sortOrder) {
    }

    record UpdateRequest(
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 150) Translated<String> label,
            @TranslationLength(max = 200) Translated<String> placeholder,
            @TranslationLength(max = 250) Translated<String> helpText,
            BookingFieldType type,
            List<String> selectOptions,
            PrefillSource prefillSource,
            Boolean active,
            Integer sortOrder) {
    }

    record CreatedResponse(UUID id) {
    }
}
