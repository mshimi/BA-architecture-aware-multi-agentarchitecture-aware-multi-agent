package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.live.CurateSocialProofUseCase;
import com.example.demo.catalog.internal.domain.live.SocialProofCuration;
import com.example.demo.catalog.internal.domain.live.SocialProofCurationRepository;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The curated social-proof figures ({@code /api/admin/excursions/{id}/social-proof}; ROLE_ADMIN via the
 * global admin rule). GET serves the excursion's curation (zeroes when nobody curated); PUT upserts it and
 * recomputes the live projection in the same transaction, so the storefront card moves immediately. The
 * REAL figures are not editable here or anywhere — they come from fulfilment and review, and stay auditable
 * next to whatever is curated.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/social-proof")
class SocialProofAdminController {

    private final SocialProofCurationRepository curations;
    private final CurateSocialProofUseCase curate;

    SocialProofAdminController(SocialProofCurationRepository curations, CurateSocialProofUseCase curate) {
        this.curations = curations;
        this.curate = curate;
    }

    @GetMapping
    CurationView get(@PathVariable UUID id) {
        return curations.find(id).map(CurationView::of).orElseGet(() -> CurationView.empty(id));
    }

    @PutMapping
    CurationView put(@PathVariable UUID id, @Valid @RequestBody CurateRequest request,
            @CurrentAdmin UserRole.AdminRole admin) {
        return CurationView.of(curate.execute(new CurateSocialProofUseCase.Command(
                id, request.fakeBookingCount(), request.fakeReviewCount(), request.fakeAverageRating(),
                admin.id())));
    }

    /** {@code fakeAverageRating} may be null — that clears the curated rating. */
    record CurateRequest(
            @Min(0) int fakeBookingCount,
            @Min(0) int fakeReviewCount,
            @DecimalMin("0.0") @DecimalMax("5.0") BigDecimal fakeAverageRating) {
    }

    record CurationView(UUID excursionId, int fakeBookingCount, int fakeReviewCount,
            BigDecimal fakeAverageRating, Instant updatedAt, UUID updatedBy) {

        static CurationView of(SocialProofCuration curation) {
            return new CurationView(curation.excursionId(), curation.fakeBookingCount(),
                    curation.fakeReviewCount(), curation.fakeAverageRating(), curation.updatedAt(),
                    curation.updatedBy());
        }

        static CurationView empty(UUID excursionId) {
            return new CurationView(excursionId, 0, 0, null, null, null);
        }
    }
}
