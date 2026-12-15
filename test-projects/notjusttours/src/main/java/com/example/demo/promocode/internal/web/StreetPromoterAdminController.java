package com.example.demo.promocode.internal.web;

import com.example.demo.promocode.internal.application.PartnerHandler;
import com.example.demo.promocode.internal.queries.PartnerView;
import com.example.demo.promocode.internal.queries.PromoCodeQueriesHandler;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for street promoters ({@code /api/admin/street-promoters}; ROLE_ADMIN via the global admin
 * rule) — individuals marketing on the street, tracked so their sourced bookings can be counted. Backed
 * by the same unified partner model as agency workers.
 */
@RestController
@RequestMapping("/api/admin/street-promoters")
class StreetPromoterAdminController {

    private final PartnerHandler partners;
    private final PromoCodeQueriesHandler queries;

    StreetPromoterAdminController(PartnerHandler partners, PromoCodeQueriesHandler queries) {
        this.partners = partners;
        this.queries = queries;
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody PromoterRequest request,
            @CurrentAdmin UserRole.AdminRole admin) {
        UUID id = partners.createPromoter(new PartnerHandler.CreatePromoter(request.name(), request.phone(),
                request.note(), admin.id()));
        return ResponseEntity.created(URI.create("/api/admin/street-promoters/" + id)).body(new CreatedResponse(id));
    }

    /** All street promoters (newest first); {@code ?active=} filters by state. */
    @GetMapping
    List<PartnerView> list(@RequestParam(name = "active", required = false) Boolean active) {
        return queries.listPromoters(active);
    }

    @PostMapping("/{id}/deactivate")
    ResponseEntity<Void> deactivate(@PathVariable UUID id, @CurrentAdmin UserRole.AdminRole admin) {
        partners.deactivate(id, admin.id());
        return ResponseEntity.noContent().build();
    }

    record PromoterRequest(@NotBlank String name, String phone, String note) {
    }

    record CreatedResponse(UUID id) {
    }
}
