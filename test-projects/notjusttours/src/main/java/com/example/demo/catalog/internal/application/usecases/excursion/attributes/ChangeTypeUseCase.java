package com.example.demo.catalog.internal.application.usecases.excursion.attributes;

import com.example.demo.catalog.SoldSeatsProvider;
import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.annotation.Transactional;

/**
 * Changes the excursion's {@link ExcursionType} (SHARED ↔ PRIVATE); the aggregate records
 * {@code ExcursionTypeChanged}, on which {@code ExcursionTypeChangedListener} retires <em>every</em> active
 * price rule (the two types price with different shapes, so none can survive — D2) and the live recompute
 * takes the unpriced card off sale until the excursion is re-priced.
 *
 * <p><strong>Refused while travellers hold seats</strong> (A2): the two types mean different capacity
 * semantics — a seat on a SHARED boat is one of many, a PRIVATE charter is the whole boat — and a sold seat
 * must keep meaning what it meant when it was sold. The seat ledger answers through the
 * {@link SoldSeatsProvider} SPI; where no ledger is on the classpath the catalog quotes against raw supply
 * and this gate, like seat subtraction itself, does not exist.
 */
@UseCase
public class ChangeTypeUseCase extends ExcursionUseCase<ChangeTypeUseCase.Command, Void> {

    private final ObjectProvider<SoldSeatsProvider> soldSeats;

    public ChangeTypeUseCase(ExcursionRepository repo, ObjectProvider<SoldSeatsProvider> soldSeats) {
        super(repo);
        this.soldSeats = soldSeats;
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, ExcursionType type) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            SoldSeatsProvider ledger = soldSeats.getIfAvailable();
            if (ledger != null && ledger.hasStandingHolds(command.excursionId())) {
                throw new ExcursionException.TypeChangeBlockedByBookings(command.excursionId());
            }
            excursion.changeType(command.type());
            save(excursion);
            return Result.success(null);
        });
    }
}
