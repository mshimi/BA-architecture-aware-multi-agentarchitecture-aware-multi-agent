package com.example.demo.promocode.internal.web;

import com.example.demo.promocode.internal.application.PartnerHandler;
import com.example.demo.promocode.internal.application.TravelAgencyHandler;
import com.example.demo.promocode.internal.queries.PartnerView;
import com.example.demo.promocode.internal.queries.PromoCodeQueriesHandler;
import com.example.demo.promocode.internal.queries.TravelAgencyView;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for travel agencies and their workers ({@code /api/admin/travel-agencies}; ROLE_ADMIN via the
 * global admin rule). Workers are the agency's people who hand printed promo-code lists to clients —
 * managed as a nested sub-resource of their agency.
 */
@RestController
@RequestMapping("/api/admin/travel-agencies")
class TravelAgencyAdminController {

    private final TravelAgencyHandler agencies;
    private final PartnerHandler partners;
    private final PromoCodeQueriesHandler queries;

    TravelAgencyAdminController(TravelAgencyHandler agencies, PartnerHandler partners,
            PromoCodeQueriesHandler queries) {
        this.agencies = agencies;
        this.partners = partners;
        this.queries = queries;
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody AgencyRequest request,
            @CurrentAdmin UserRole.AdminRole admin) {
        UUID id = agencies.create(new TravelAgencyHandler.CreateAgency(request.name(), request.contactPerson(),
                request.phone(), request.email(), request.note(), admin.id()));
        return ResponseEntity.created(URI.create("/api/admin/travel-agencies/" + id)).body(new CreatedResponse(id));
    }

    /** All agencies (newest first), each with its worker head-count; {@code ?active=} filters by state. */
    @GetMapping
    List<TravelAgencyView> list(@RequestParam(name = "active", required = false) Boolean active) {
        return queries.listAgencies(active);
    }

    /** One agency with its workers. */
    @GetMapping("/{id}")
    ResponseEntity<PromoCodeQueriesHandler.AgencyDetail> detail(@PathVariable UUID id) {
        return queries.agencyDetail(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody AgencyRequest request) {
        agencies.update(new TravelAgencyHandler.UpdateAgency(id, request.name(), request.contactPerson(),
                request.phone(), request.email(), request.note()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/deactivate")
    ResponseEntity<Void> deactivate(@PathVariable UUID id, @CurrentAdmin UserRole.AdminRole admin) {
        agencies.deactivate(id, admin.id());
        return ResponseEntity.noContent().build();
    }

    // ── workers (nested) ─────────────────────────────────────────────────────

    @PostMapping("/{id}/workers")
    ResponseEntity<CreatedResponse> createWorker(@PathVariable UUID id, @Valid @RequestBody WorkerRequest request,
            @CurrentAdmin UserRole.AdminRole admin) {
        UUID workerId = partners.createWorker(new PartnerHandler.CreateWorker(id, request.name(), request.phone(),
                request.note(), admin.id()));
        return ResponseEntity.created(URI.create("/api/admin/travel-agencies/" + id + "/workers/" + workerId))
                .body(new CreatedResponse(workerId));
    }

    @GetMapping("/{id}/workers")
    List<PartnerView> listWorkers(@PathVariable UUID id) {
        return queries.listWorkers(id);
    }

    @PostMapping("/{agencyId}/workers/{workerId}/deactivate")
    ResponseEntity<Void> deactivateWorker(@PathVariable UUID agencyId, @PathVariable UUID workerId,
            @CurrentAdmin UserRole.AdminRole admin) {
        partners.deactivate(workerId, admin.id());
        return ResponseEntity.noContent().build();
    }

    record AgencyRequest(@NotBlank String name, String contactPerson, String phone, String email, String note) {
    }

    record WorkerRequest(@NotBlank String name, String phone, String note) {
    }

    record CreatedResponse(UUID id) {
    }
}
