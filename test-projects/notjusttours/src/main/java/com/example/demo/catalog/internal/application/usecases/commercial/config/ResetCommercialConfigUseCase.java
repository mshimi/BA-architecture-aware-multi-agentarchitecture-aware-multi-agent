package com.example.demo.catalog.internal.application.usecases.commercial.config;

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
 * Retires the excursion's custom config so it falls back to the default policy (cheapest price wins, best offer
 * applied). No-op if the excursion is already on the defaults.
 */
@UseCase
public class ResetCommercialConfigUseCase
        extends CommercialsUseCase<ResetCommercialConfigUseCase.Command, Void> {

    public ResetCommercialConfigUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId) {
    }

    @Override
    @Transactional
    public Result<Void, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            commercials.resetConfig();
            save(commercials);
            return Result.success(null);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}