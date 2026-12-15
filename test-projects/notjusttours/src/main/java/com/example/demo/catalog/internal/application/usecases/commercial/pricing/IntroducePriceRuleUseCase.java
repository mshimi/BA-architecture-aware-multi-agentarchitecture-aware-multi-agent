package com.example.demo.catalog.internal.application.usecases.commercial.pricing;

import com.example.demo.catalog.internal.application.usecases.commercial.CommercialsUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Introduces a new price rule for an excursion from validated {@link PriceRuleInput}, returning the new rule's id.
 * The rule is built in the excursion's own type and currency; its invariants (structure-vs-type coherence,
 * non-negative amounts, ordered non-overlapping brackets, coherent windows) are enforced by the domain
 * ({@code PriceRule.create}) and surface as {@link CommercialsException.InvalidPriceRule}.
 */
@UseCase
public class IntroducePriceRuleUseCase extends CommercialsUseCase<IntroducePriceRuleUseCase.Command, UUID> {

    public IntroducePriceRuleUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, PriceRuleInput input) {
    }

    @Override
    @Transactional
    public Result<UUID, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            UUID ruleId = commercials.introducePriceRule(command.input());
            save(commercials);
            return Result.success(ruleId);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
