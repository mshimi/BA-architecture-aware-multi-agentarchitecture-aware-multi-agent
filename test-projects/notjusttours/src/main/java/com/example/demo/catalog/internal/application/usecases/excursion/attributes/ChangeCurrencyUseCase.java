package com.example.demo.catalog.internal.application.usecases.excursion.attributes;

import com.example.demo.catalog.SoldSeatsProvider;
import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.annotation.Transactional;

/**
 * Changes the excursion's cost {@link Currency}. This is a <strong>wipe, never a re-denomination</strong>:
 * "25" in the old currency is not "25" in the new one, so nothing monetary survives. The aggregate clears its
 * transfer area rules synchronously and records {@code ExcursionCurrencyChanged}, on which
 * {@code ExcursionCurrencyChangedListener} retires <em>every</em> active price rule and withdraws
 * <em>every</em> live offer; the live recompute then takes the unpriced card off sale until the excursion is
 * re-priced in the new currency.
 *
 * <p><strong>Refused while travellers hold seats</strong> (the type-change gate's twin): a standing hold was
 * quoted in the old currency and must keep meaning the money it was sold for. The seat ledger answers through
 * the {@link SoldSeatsProvider} SPI; where no ledger is on the classpath the gate, like seat subtraction
 * itself, does not exist.
 */
@UseCase
public class ChangeCurrencyUseCase extends ExcursionUseCase<ChangeCurrencyUseCase.Command, Void> {

    private final ObjectProvider<SoldSeatsProvider> soldSeats;

    public ChangeCurrencyUseCase(ExcursionRepository repo, ObjectProvider<SoldSeatsProvider> soldSeats) {
        super(repo);
        this.soldSeats = soldSeats;
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, Currency currency) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            SoldSeatsProvider ledger = soldSeats.getIfAvailable();
            if (ledger != null && ledger.hasStandingHolds(command.excursionId())) {
                throw new ExcursionException.CurrencyChangeBlockedByBookings(command.excursionId());
            }
            excursion.changeCostCurrency(command.currency());
            save(excursion);
            return Result.success(null);
        });
    }
}
