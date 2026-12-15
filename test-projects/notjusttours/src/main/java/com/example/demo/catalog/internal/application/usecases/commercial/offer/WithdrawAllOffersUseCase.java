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
 * Withdraws <em>every</em> live offer of an excursion in one transaction — the currency-change cascade's
 * sibling to {@code DeactivateAllPriceRulesUseCase}: amount offers are denominated in the old currency, and
 * even percentage offers advertised against prices that no longer exist. Offers are kept as history, exactly
 * like a single withdraw. Returns how many actually flipped; zero (a redelivered event, an excursion with no
 * live offers) skips the save so no phantom {@code CommercialsEvent.Changed} is published.
 */
@UseCase
public class WithdrawAllOffersUseCase extends CommercialsUseCase<WithdrawAllOffersUseCase.Command, Integer> {

    public WithdrawAllOffersUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId) {
    }

    @Override
    @Transactional
    public Result<Integer, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            int withdrawn = commercials.withdrawAllOffers();
            if (withdrawn > 0) {
                save(commercials);
            }
            return Result.success(withdrawn);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
