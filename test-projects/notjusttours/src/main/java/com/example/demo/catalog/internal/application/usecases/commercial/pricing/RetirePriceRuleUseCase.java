package com.example.demo.catalog.internal.application.usecases.commercial.pricing;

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
 * Retires an excursion's price rule by id — kept as price history but no longer priced against. A no-op if the
 * rule is already retired; {@link CommercialsException.PriceRuleNotFound} if no rule with that id is attached to
 * the excursion.
 */
@UseCase
public class RetirePriceRuleUseCase extends CommercialsUseCase<RetirePriceRuleUseCase.Command, Void> {

    public RetirePriceRuleUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, UUID ruleId) {
    }

    @Override
    @Transactional
    public Result<Void, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            commercials.retirePriceRule(command.ruleId());
            save(commercials);
            return Result.success(null);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
