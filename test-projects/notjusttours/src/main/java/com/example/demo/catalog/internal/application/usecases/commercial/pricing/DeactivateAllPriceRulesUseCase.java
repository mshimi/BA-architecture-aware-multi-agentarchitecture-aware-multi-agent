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
 * Retires <em>every</em> active price rule of an excursion in one transaction — the type-change cascade (D2):
 * after SHARED ↔ PRIVATE no existing rule's pricing shape can be right, so the slate is wiped and the excursion
 * re-priced from scratch. Rules are kept as history, exactly like a single retire. Returns how many rules
 * actually flipped; zero (a redelivered event, an unpriced excursion) skips the save so no phantom
 * {@code CommercialsEvent.Changed} is published.
 */
@UseCase
public class DeactivateAllPriceRulesUseCase
        extends CommercialsUseCase<DeactivateAllPriceRulesUseCase.Command, Integer> {

    public DeactivateAllPriceRulesUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId) {
    }

    @Override
    @Transactional
    public Result<Integer, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            int deactivated = commercials.deactivateAllPriceRules();
            if (deactivated > 0) {
                save(commercials);
            }
            return Result.success(deactivated);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
