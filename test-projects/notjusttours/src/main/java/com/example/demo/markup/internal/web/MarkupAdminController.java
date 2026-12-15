package com.example.demo.markup.internal.web;

import com.example.demo.markup.MarkupException;
import com.example.demo.markup.MarkupProvider;
import com.example.demo.markup.MarkupQueries;
import com.example.demo.markup.MarkupScope;
import com.example.demo.markup.MarkupSearch;
import com.example.demo.markup.MarkupUseCase;
import com.example.demo.markup.MarkupView;
import com.example.demo.markup.internal.infrastructure.MarkupProperties;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.Page;
import com.example.demo.shared.web.ApiProblem;
import com.example.demo.supplier.ServiceType;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for markups ({@code /api/admin/markups}; ROLE_ADMIN). Author a scoped percentage markup
 * (optionally with a validity window), list/filter/page the active set or the full history, preview what the
 * resolver answers for a concrete request, read the live default, and deactivate a row. Rows are immutable,
 * so "edit" is a create with {@code replaceExisting=true}.
 */
@RestController
@RequestMapping("/api/admin/markups")
class MarkupAdminController {

    private final MarkupUseCase markups;
    private final MarkupQueries queries;
    private final MarkupProvider provider;
    private final MarkupProperties properties;

    MarkupAdminController(MarkupUseCase markups, MarkupQueries queries, MarkupProvider provider,
                          MarkupProperties properties) {
        this.markups = markups;
        this.queries = queries;
        this.provider = provider;
        this.properties = properties;
    }

    /**
     * The markups matching the filters — active set (most-specific scope first) or, with
     * {@code ?history=true}, the full audit history (newest first), paged because it grows monotonically.
     */
    @GetMapping(version = "1")
    Page<MarkupView> list(@RequestParam(name = "history", defaultValue = "false") boolean history,
                          @RequestParam(name = "serviceType", required = false) ServiceType serviceType,
                          @RequestParam(name = "supplierId", required = false) UUID supplierId,
                          @RequestParam(name = "page", defaultValue = "0") int page,
                          @RequestParam(name = "size", defaultValue = "20") int size) {
        return queries.search(new MarkupSearch(history, serviceType, supplierId, page, size));
    }

    /** The live markup configuration — currently the synthetic default percentage the resolver falls back to. */
    @GetMapping(path = "/config", version = "1")
    ConfigResponse config() {
        return new ConfigResponse(properties.defaultPercentage());
    }

    /**
     * Preview what the resolver answers for a concrete request — the winning rule (enriched view) or the
     * synthetic default. {@code supplierId} is required, mirroring the resolve contract; a missing one is the
     * usual {@code MISSING_SUPPLIER_ID} 400.
     */
    @GetMapping(path = "/resolve", version = "1")
    ResolveResponse resolve(@RequestParam(name = "serviceType", required = false) ServiceType serviceType,
                            @RequestParam(name = "serviceId", required = false) UUID serviceId,
                            @RequestParam(name = "supplierId", required = false) UUID supplierId) {
        MarkupProvider.MarkupResult result = provider.resolve(
                new MarkupProvider.MarkupRequest(serviceType, serviceId, supplierId));
        boolean isDefault = MarkupProvider.isDefault(result.markupId());
        MarkupView rule = isDefault ? null : queries.byId(result.markupId()).orElse(null);
        return new ResolveResponse(result.percentage(), result.scope(), isDefault, rule);
    }

    /** Author a new markup at a scope; {@code replaceExisting=true} supersedes the overlapping active rows. */
    @PostMapping(version = "1")
    ResponseEntity<CreatedResponse> create(@RequestBody CreateMarkupRequest request,
            @CurrentAdmin UserRole.AdminRole admin) {
        UUID id = markups.create(new MarkupUseCase.CreateMarkup(
                request.serviceType(), request.serviceId(), request.supplierId(), request.percentage(),
                request.note(), request.validFrom(), request.validUntil(), admin.id(), request.replaceExisting()));
        return ResponseEntity.created(URI.create("/api/admin/markups/" + id)).body(new CreatedResponse(id));
    }

    /** Deactivate a markup row (kept as history). */
    @PostMapping(path = "/{id}/deactivate", version = "1")
    ResponseEntity<Void> deactivate(@PathVariable UUID id, @CurrentAdmin UserRole.AdminRole admin) {
        markups.deactivate(new MarkupUseCase.DeactivateMarkup(id, admin.id()));
        return ResponseEntity.noContent().build();
    }

    /**
     * The exclusion constraint on the active scope+window rejecting a concurrent create (F1/V6). Two admins —
     * or one double-submit — both pass the handler's find-then-insert check and both insert; the database
     * refuses the second. That is the same condition {@code ScopeConflict} already describes, so it gets the
     * same 409 rather than a 500. Mapped here rather than caught in the handler because the violation surfaces
     * when the transaction flushes, by which point Postgres has aborted it.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> onScopeConstraintViolation(DataIntegrityViolationException ex) {
        String message = ex.getMessage();
        if (message != null && (message.contains("xcl_markups_active_scope_window")
                || message.contains("uq_markups_active_scope"))) {
            return onMarkupException(new MarkupException.ScopeConflict());
        }
        throw ex;
    }

    @ExceptionHandler(MarkupException.class)
    ResponseEntity<ProblemDetail> onMarkupException(MarkupException ex) {
        HttpStatus status;
        String code;
        switch (ex) {
            case MarkupException.NotFound ignored -> {
                status = HttpStatus.NOT_FOUND;
                code = "MARKUP_NOT_FOUND";
            }
            case MarkupException.ScopeConflict conflict -> {
                // The blocking row's essentials ride along so the dialog can show what "Replace existing"
                // would supersede (null after a constraint race, where only the database saw the loser).
                ProblemDetail problem = ApiProblem.of(HttpStatus.CONFLICT, "SCOPE_CONFLICT", ex.getMessage());
                if (conflict.existingId() != null) {
                    problem.setProperty("existingId", conflict.existingId());
                    problem.setProperty("existingPercentage", conflict.existingPercentage());
                    problem.setProperty("existingCreatedAt", conflict.existingCreatedAt());
                }
                return ApiProblem.response(problem);
            }
            case MarkupException.AlreadyDeactivated ignored -> {
                status = HttpStatus.CONFLICT;
                code = "ALREADY_DEACTIVATED";
            }
            case MarkupException.InvalidPercentage ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "INVALID_PERCENTAGE";
            }
            case MarkupException.InvalidScope ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "INVALID_SCOPE";
            }
            case MarkupException.InvalidValidityWindow ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "INVALID_VALIDITY_WINDOW";
            }
            case MarkupException.MissingSupplierId ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "MISSING_SUPPLIER_ID";
            }
            case MarkupException.MissingAdminId ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "MISSING_ADMIN_ID";
            }
            case MarkupException.MissingMarkupId ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "MISSING_MARKUP_ID";
            }
        }
        return ApiProblem.response(status, code, ex.getMessage());
    }

    record CreateMarkupRequest(
            ServiceType serviceType,
            UUID serviceId,
            UUID supplierId,
            BigDecimal percentage,
            String note,
            Instant validFrom,
            Instant validUntil,
            boolean replaceExisting) {}

    record CreatedResponse(UUID id) {}

    /** The resolver's answer for a preview request: the winning rule, or the synthetic default. */
    record ResolveResponse(BigDecimal percentage, MarkupScope scope, boolean isDefault, MarkupView rule) {}

    /** The live markup configuration (see {@code MarkupProperties}). */
    record ConfigResponse(BigDecimal defaultPercentage) {}
}
