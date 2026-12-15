package com.example.demo.catalog.internal.application.usecases.excursion.attributes;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sets (or clears, with {@code null}) the excursion's time-zone <strong>override</strong> — the zone its wall-clock
 * times mean, when that is not its city's.
 *
 * <p>Clearing is the normal state and the right default: the zone is a fact about where a product runs, and that is
 * its city ({@code geography.City.zoneId}). The override exists for the genuine exception — a day trip sold out of
 * one city that actually runs in another zone — and every excursion that does not need one should have none, so the
 * city stays the single place a region's clock is set.
 *
 * <p><strong>Admin only, deliberately.</strong> This moves when lead-time and cancellation deadlines fall for the
 * product, so it is not a supplier's to change on their own listing; there is no supplier controller for it. The
 * command still carries {@code requesterSupplierId} and passes it to {@link #getForRequester} like every sibling —
 * the guard is uniform, and a supplier route added later inherits it rather than needing to remember it.
 *
 * <p>Bookings already sold are unaffected: each froze its own zone at purchase, so nothing paid for moves.
 *
 * <p>An unknown zone id is rejected by the aggregate ({@code IllegalArgumentException} → 400), not stored and
 * trusted — a typo must fail at the edit, not at some customer's cancellation months later.
 */
@UseCase
public class SetZoneOverrideUseCase extends ExcursionUseCase<SetZoneOverrideUseCase.Command, Void> {

    public SetZoneOverrideUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /**
     * @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check).
     * @param zoneId IANA zone id, or {@code null} / blank to clear the override and follow the city.
     */
    public record Command(UUID excursionId, UUID requesterSupplierId, String zoneId) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.setZoneOverride(command.zoneId());
            save(excursion);
            return Result.success(null);
        });
    }
}
