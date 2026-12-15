package com.example.demo.supplier.internal.web;

import com.example.demo.shared.Page;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.web.ApiProblem;
import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SupplierException;
import com.example.demo.supplier.SupplierQueries;
import com.example.demo.supplier.SupplierSearch;
import com.example.demo.supplier.SupplierStatus;
import com.example.demo.supplier.SupplierUseCase;
import com.example.demo.supplier.SupplierView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin API for partner suppliers ({@code /api/admin/suppliers}; ROLE_ADMIN). Wraps the supplier
 * {@link SupplierUseCase} and {@link SupplierQueries}. The list returns {@link SupplierView.Summary}s
 * ({@code ?view=summary|detail}); {@code GET /{id}} defaults to the full {@link SupplierView.Detail}. The
 * profile and company-details edits are wholesale replacements; the logo follows the media flow (upload via
 * {@code POST /{id}/logo}, served at {@code /api/media/{logoImageId}}). Caller id comes from the Jwt.
 */
@RestController
@RequestMapping("/api/admin/suppliers")
class SupplierAdminController {

    private final SupplierUseCase suppliers;
    private final SupplierQueries queries;

    SupplierAdminController(SupplierUseCase suppliers, SupplierQueries queries) {
        this.suppliers = suppliers;
        this.queries = queries;
    }

    /** Flexible list: filter by text + status + validated + service, sort, paginate. {@code ?view} default summary. */
    @GetMapping
    Page<SupplierView> list(@RequestParam(value = "q", required = false) String query,
                            @RequestParam(value = "status", required = false) SupplierStatus status,
                            @RequestParam(value = "validated", required = false) Boolean validated,
                            @RequestParam(value = "service", required = false) ServiceType service,
                            @RequestParam(value = "sort", required = false) SupplierSearch.Sort sort,
                            @RequestParam(value = "dir", defaultValue = "asc") String dir,
                            @RequestParam(value = "view", defaultValue = "summary") String view,
                            @RequestParam(value = "page", defaultValue = "0") int page,
                            @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.search(
                new SupplierSearch(query, status, validated, service, sort, "desc".equalsIgnoreCase(dir), page, size),
                "detail".equalsIgnoreCase(view));
    }

    /** Pickable suppliers (active + validated) for a combobox; optionally narrowed to a service. */
    @GetMapping("/selectable")
    List<SupplierView.Summary> selectable(@RequestParam(value = "service", required = false) ServiceType service) {
        return queries.selectable(service);
    }

    /** {@code ?view=summary|detail} (default detail). */
    @GetMapping("/{id}")
    SupplierView get(@PathVariable UUID id, @RequestParam(value = "view", defaultValue = "detail") String view) {
        return "summary".equalsIgnoreCase(view)
                ? queries.supplierSummary(id).orElseThrow(() -> new SupplierException.SupplierNotFound(id))
                : queries.supplier(id).orElseThrow(() -> new SupplierException.SupplierNotFound(id));
    }

    /** Register a new (active, not-yet-validated) supplier; upload the logo separately. */
    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt admin) {
        UUID id = suppliers.register(new SupplierUseCase.Register(
                request.companyName(), request.reservationEmail(), request.ownerEmail(), request.phone(),
                request.country(), request.description(), null, createdBy(admin)));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    @PatchMapping("/{id}/profile")
    ResponseEntity<Void> updateProfile(@PathVariable UUID id, @Valid @RequestBody ProfileRequest request) {
        suppliers.updateProfile(new SupplierUseCase.UpdateProfile(
                id, request.companyName(), request.reservationEmail(), request.ownerEmail(), request.phone(),
                request.country(), request.description()));
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/details")
    ResponseEntity<Void> updateDetails(@PathVariable UUID id, @RequestBody DetailsRequest request) {
        suppliers.updateDetails(new SupplierUseCase.UpdateDetails(
                id, request.vatNumber(), request.registrationNumber(), request.addressLine1(), request.addressLine2(),
                request.city(), request.postalCode(), request.websiteUrl()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/services")
    ResponseEntity<Void> assignService(@PathVariable UUID id, @Valid @RequestBody ServiceRequest request) {
        suppliers.assignService(new SupplierUseCase.AssignService(id, request.service()));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/services/{service}")
    ResponseEntity<Void> removeService(@PathVariable UUID id, @PathVariable ServiceType service) {
        suppliers.removeService(new SupplierUseCase.RemoveService(id, service));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/payouts")
    ResponseEntity<Void> assignPayout(@PathVariable UUID id, @Valid @RequestBody PayoutRequest request) {
        suppliers.assignPayout(new SupplierUseCase.AssignPayout(
                id, request.accountHolderName(), request.iban(), request.bicSwift(), request.bankName(),
                request.bankCountry(), request.currency()));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/payouts/{currency}")
    ResponseEntity<Void> removePayout(@PathVariable UUID id, @PathVariable Currency currency) {
        suppliers.removePayout(new SupplierUseCase.RemovePayout(id, currency));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/validate")
    ResponseEntity<Void> validate(@PathVariable UUID id, @AuthenticationPrincipal Jwt admin) {
        suppliers.validate(new SupplierUseCase.Validate(id, createdBy(admin)));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/invalidate")
    ResponseEntity<Void> invalidate(@PathVariable UUID id) {
        suppliers.invalidate(new SupplierUseCase.Invalidate(id));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/activate")
    ResponseEntity<Void> activate(@PathVariable UUID id) {
        suppliers.activate(new SupplierUseCase.Activate(id));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/suspend")
    ResponseEntity<Void> suspend(@PathVariable UUID id, @Valid @RequestBody SuspendRequest request) {
        suppliers.suspend(new SupplierUseCase.Suspend(id, request.note()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/deactivate")
    ResponseEntity<Void> deactivate(@PathVariable UUID id) {
        suppliers.deactivate(new SupplierUseCase.Deactivate(id));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/logo")
    ResponseEntity<Void> uploadLogo(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        suppliers.setLogo(new SupplierUseCase.SetLogo(id, file));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/logo")
    ResponseEntity<Void> removeLogo(@PathVariable UUID id) {
        suppliers.removeLogo(new SupplierUseCase.RemoveLogo(id));
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(SupplierException.SupplierNotFound.class)
    ResponseEntity<ProblemDetail> onNotFound(RuntimeException ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(SupplierException.SlugAlreadyExists.class)
    ResponseEntity<ProblemDetail> onConflict(RuntimeException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "ALREADY_EXISTS", ex.getMessage());
    }

    /**
     * The register slug check is check-then-act; a concurrent registration whose name slugifies identically
     * slips past it and dies on the DB unique constraint at commit — the same 409 as the sequential path,
     * not a 500 (F3). The suppliers table's only unique constraint is the slug, so the mapping is accurate.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> onLostSlugRace(DataIntegrityViolationException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "ALREADY_EXISTS",
                "A supplier with a conflicting slug already exists");
    }

    @ExceptionHandler({
            SupplierException.ServiceRequiredForValidation.class,
            SupplierException.LastServiceCannotBeRemoved.class,
            SupplierException.SuspensionNoteRequired.class})
    ResponseEntity<ProblemDetail> onRuleViolation(RuntimeException ex) {
        return ApiProblem.response(HttpStatus.UNPROCESSABLE_ENTITY, "RULE_VIOLATION", ex.getMessage());
    }

    private static String createdBy(Jwt admin) {
        String email = admin.getClaimAsString("email");
        return email != null ? email : admin.getSubject();
    }

    record CreateRequest(
            @NotBlank String companyName,
            @NotBlank String reservationEmail,
            String ownerEmail,
            String phone,
            String country,
            @NotBlank String description) {
    }

    record ProfileRequest(
            @NotBlank String companyName,
            @NotBlank String reservationEmail,
            String ownerEmail,
            String phone,
            String country,
            @NotBlank String description) {
    }

    record DetailsRequest(
            String vatNumber,
            String registrationNumber,
            String addressLine1,
            String addressLine2,
            String city,
            String postalCode,
            String websiteUrl) {
    }

    record ServiceRequest(@NotNull ServiceType service) {
    }

    record PayoutRequest(
            @NotBlank String accountHolderName,
            @NotBlank String iban,
            @NotBlank String bicSwift,
            String bankName,
            @NotBlank String bankCountry,
            @NotNull Currency currency) {
    }

    record SuspendRequest(@NotBlank String note) {
    }

    record CreatedResponse(UUID id) {
    }

}
