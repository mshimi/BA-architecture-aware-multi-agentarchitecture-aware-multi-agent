package com.example.demo.catalog.internal.application.usecases.commercial.config;

import com.example.demo.catalog.internal.application.usecases.commercial.CommercialsUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sets the excursion's commercial config — creating its custom config if it only had the defaults so far,
 * overwriting (and re-activating) the existing one otherwise. The resolution strategies plus the showcase "from"
 * price settings (reference pax + rate window); a {@code null} field falls back to its default, so the resulting
 * config is always usable.
 */
@UseCase
public class AdjustCommercialConfigUseCase
        extends CommercialsUseCase<AdjustCommercialConfigUseCase.Command, Void> {

    public AdjustCommercialConfigUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    /**
     * @param conflict / {@code offer} the resolution strategies; {@code referencePax} the group size and
     *     {@code rateWindowDays} the rolling window the showcase "from" price uses. Any {@code null} falls back to
     *     its default.
     */
    public record Command(UUID excursionId, ConflictStrategy conflict, OfferStrategy offer, Integer referencePax,
            Integer rateWindowDays) {
    }

    @Override
    @Transactional
    public Result<Void, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            commercials.adjustConfig(command.conflict(), command.offer(), command.referencePax(),
                    command.rateWindowDays());
            save(commercials);
            return Result.success(null);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}