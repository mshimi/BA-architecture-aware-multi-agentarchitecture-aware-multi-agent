package com.example.demo.catalog.internal.application.usecases.commercial.stopsale;

import com.example.demo.catalog.internal.application.usecases.commercial.CommercialsUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Removes (lifts) an excursion's stop-sale by id, re-opening the departures it shut — kept for the record but no
 * longer in force. A no-op if the stop-sale is already inactive; {@link CommercialsException.StopSaleNotFound} if
 * no stop-sale with that id is attached to the excursion.
 */
@UseCase
public class RemoveStopSaleUseCase extends CommercialsUseCase<RemoveStopSaleUseCase.Command, Void> {

    public RemoveStopSaleUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, UUID stopSaleId) {
    }

    @Override
    @Transactional
    public Result<Void, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            commercials.removeStopSale(command.stopSaleId());
            save(commercials);
            return Result.success(null);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
