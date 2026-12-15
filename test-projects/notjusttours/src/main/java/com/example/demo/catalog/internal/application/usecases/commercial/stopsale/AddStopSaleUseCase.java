package com.example.demo.catalog.internal.application.usecases.commercial.stopsale;

import com.example.demo.catalog.internal.application.usecases.commercial.CommercialsUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleInput;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adds a stop-sale to an excursion from validated {@link StopSaleInput} — shutting an explicit set of departures —
 * returning the new stop-sale's id. The input's invariants are enforced by the domain ({@code StopSale.create});
 * anything invalid surfaces as {@link CommercialsException.InvalidStopSale}.
 */
@UseCase
public class AddStopSaleUseCase extends CommercialsUseCase<AddStopSaleUseCase.Command, UUID> {

    public AddStopSaleUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, StopSaleInput input) {
    }

    @Override
    @Transactional
    public Result<UUID, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            UUID stopSaleId = commercials.addStopSale(command.input());
            save(commercials);
            return Result.success(stopSaleId);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
