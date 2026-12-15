package com.example.demo.transferref.internal.web;

import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.transferref.TransferExtraUseCase;
import com.example.demo.transferref.TransferExtraView;
import com.example.demo.transferref.TransferRefException;
import com.example.demo.transferref.TransferRefQueries;
import com.example.demo.transferref.TransferRefSearch;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for transfer extras ({@code /api/admin/transfer-extras}; ROLE_ADMIN). Translatable title +
 * description, a physical size (length / width / height), a pax value, and an active flag. The list + get return
 * the full {@link TransferExtraView}, searchable by title / description and paginated. No supplier surface.
 */
@RestController
@RequestMapping("/api/admin/transfer-extras")
class TransferExtraAdminController {

    private final TransferExtraUseCase extras;
    private final TransferRefQueries queries;

    TransferExtraAdminController(TransferExtraUseCase extras, TransferRefQueries queries) {
        this.extras = extras;
        this.queries = queries;
    }

    /** Search by {@code q} (title / description), filter by {@code active}, sort + paginate. */
    @GetMapping
    Page<TransferExtraView> list(@RequestParam(value = "q", required = false) String query,
                                 @RequestParam(value = "active", required = false) Boolean active,
                                 @RequestParam(value = "sort", required = false) TransferRefSearch.TransferExtra.Sort sort,
                                 @RequestParam(value = "dir", defaultValue = "asc") String dir,
                                 @RequestParam(value = "page", defaultValue = "0") int page,
                                 @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchExtras(new TransferRefSearch.TransferExtra(
                query, active, sort, "desc".equalsIgnoreCase(dir), page, size));
    }

    @GetMapping("/{id}")
    TransferExtraView get(@PathVariable UUID id) {
        return queries.extra(id).orElseThrow(() -> new TransferRefException.TransferExtraNotFound(id));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request) {
        UUID id = extras.create(new TransferExtraUseCase.Create(
                request.title(), request.description(),
                request.length(), request.width(), request.height(), request.paxValue()));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /**
     * Partial update — one use-case call, one transaction (F1). A half-supplied spec group
     * (length/width/height/paxValue) is a 400 (rejected by the handler), no longer a silent no-op.
     */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        extras.update(new TransferExtraUseCase.Update(id, request.title(), request.description(),
                request.length(), request.width(), request.height(), request.paxValue(), request.active()));
        return ResponseEntity.noContent().build();
    }

    record CreateRequest(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> title,
            Translated<String> description,
            @NotNull @PositiveOrZero Double length,
            @NotNull @PositiveOrZero Double width,
            @NotNull @PositiveOrZero Double height,
            @NotNull @PositiveOrZero Double paxValue) {
    }

    record UpdateRequest(
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> title,
            Translated<String> description,
            @PositiveOrZero Double length,
            @PositiveOrZero Double width,
            @PositiveOrZero Double height,
            @PositiveOrZero Double paxValue,
            Boolean active) {
    }

    record CreatedResponse(UUID id) {
    }

}
