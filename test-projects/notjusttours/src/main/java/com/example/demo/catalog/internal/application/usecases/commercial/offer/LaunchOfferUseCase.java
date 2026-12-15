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
 * Launches a new offer for an excursion from validated {@link OfferInput}, returning the new offer's id. The
 * offer is built in the excursion's currency; its invariants (per-kind percent/amount/days-before, fully-closed
 * windows) are enforced by the domain ({@code Offer.create}) and surface as
 * {@link CommercialsException.InvalidOffer}.
 */
@UseCase
public class LaunchOfferUseCase extends CommercialsUseCase<LaunchOfferUseCase.Command, UUID> {

    public LaunchOfferUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, OfferInput input) {
    }

    @Override
    @Transactional
    public Result<UUID, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            UUID offerId = commercials.launchOffer(command.input());
            save(commercials);
            return Result.success(offerId);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
