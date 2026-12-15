package com.example.demo.catalog.internal.application.usecases.commercial.offer;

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
 * Withdraws an excursion's offer by id (a manual kill switch) — kept for the record but no longer applied. A
 * no-op if the offer is already withdrawn; {@link CommercialsException.OfferNotFound} if no offer with that id is
 * attached to the excursion.
 */
@UseCase
public class WithdrawOfferUseCase extends CommercialsUseCase<WithdrawOfferUseCase.Command, Void> {

    public WithdrawOfferUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, UUID offerId) {
    }

    @Override
    @Transactional
    public Result<Void, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            commercials.withdrawOffer(command.offerId());
            save(commercials);
            return Result.success(null);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
