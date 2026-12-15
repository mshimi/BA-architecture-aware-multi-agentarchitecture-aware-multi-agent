package com.example.demo.catalog.internal.application.usecases.live;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.live.SocialProofCuration;
import com.example.demo.catalog.internal.domain.live.SocialProofCurationRepository;
import com.example.demo.shared.annotations.UseCase;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sets an excursion's curated (fake) social-proof figures and recomputes its live projection in the same
 * transaction — the card shows the new numbers immediately, not at the next price change or nightly sweep.
 * Upserts the excursion's single {@link SocialProofCuration} row; the recompute is what copies the figures
 * onto the projection, so the two can never say different things.
 */
@UseCase
public class CurateSocialProofUseCase {

    private final ExcursionRepository excursions;
    private final SocialProofCurationRepository curations;
    private final RecalculateUseCase recalculate;
    private final Clock clock;

    public CurateSocialProofUseCase(ExcursionRepository excursions, SocialProofCurationRepository curations,
            RecalculateUseCase recalculate, Clock clock) {
        this.excursions = excursions;
        this.curations = curations;
        this.recalculate = recalculate;
        this.clock = clock;
    }

    /** {@code fakeAverageRating} null clears the curated rating; counts are floors shown on the card. */
    public record Command(UUID excursionId, int fakeBookingCount, int fakeReviewCount,
            BigDecimal fakeAverageRating, UUID adminId) {
    }

    @Transactional
    public SocialProofCuration execute(Command command) {
        excursions.findById(command.excursionId())
                .orElseThrow(() -> new ExcursionException.ExcursionNotFound(command.excursionId()));

        SocialProofCuration curation = curations.find(command.excursionId())
                .orElseGet(() -> SocialProofCuration.forExcursion(command.excursionId()));
        curation.curate(command.fakeBookingCount(), command.fakeReviewCount(), command.fakeAverageRating(),
                command.adminId(), clock.instant());
        SocialProofCuration saved = curations.save(curation);

        // Not sellable right now is fine — the recompute is a no-op then, and the next mint reads the store.
        recalculate.execute(new RecalculateUseCase.Command(command.excursionId()));
        return saved;
    }
}
