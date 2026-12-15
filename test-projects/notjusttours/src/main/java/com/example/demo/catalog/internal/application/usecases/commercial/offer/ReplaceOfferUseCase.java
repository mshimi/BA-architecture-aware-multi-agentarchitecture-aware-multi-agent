package com.example.demo.catalog.internal.application.usecases.commercial.offer;

import com.example.demo.catalog.internal.application.usecases.commercial.CommercialsUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferInput;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * The UI's "edit offer", honouring immutability: withdraw the live target and launch the corrected offer in one
 * transaction (see {@link com.example.demo.catalog.internal.application.usecases.commercial.pricing
 * .ReplacePriceRuleUseCase} for the contract's rationale). Returns the new id.
 */
@UseCase
public class ReplaceOfferUseCase extends CommercialsUseCase<ReplaceOfferUseCase.Command, UUID> {

    public ReplaceOfferUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, UUID offerId, OfferInput input) {
    }

    @Override
    @Transactional
    public Result<UUID, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            UUID newOfferId = commercials.replaceOffer(command.offerId(), command.input());
            save(commercials);
            return Result.success(newOfferId);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
