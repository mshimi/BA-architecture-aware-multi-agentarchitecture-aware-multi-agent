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
 * The UI's "edit price rule", honouring immutability: in one transaction the ACTIVE target is retired and a
 * corrected rule created — both rows survive as history. Replacing an already-retired rule is refused
 * ({@link CommercialsException.ReplaceTargetRetired}, 409): history is not editable and must not be resurrected.
 * Returns the new rule's id.
 */
@UseCase
public class ReplacePriceRuleUseCase extends CommercialsUseCase<ReplacePriceRuleUseCase.Command, UUID> {

    public ReplacePriceRuleUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, UUID ruleId, PriceRuleInput input) {
    }

    @Override
    @Transactional
    public Result<UUID, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            UUID newRuleId = commercials.replacePriceRule(command.ruleId(), command.input());
            save(commercials);
            return Result.success(newRuleId);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
