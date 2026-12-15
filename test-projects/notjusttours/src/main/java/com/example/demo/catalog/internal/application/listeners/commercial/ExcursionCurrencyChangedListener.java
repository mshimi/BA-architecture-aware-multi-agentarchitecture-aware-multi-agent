package com.example.demo.catalog.internal.application.listeners.commercial;

import com.example.demo.catalog.ExcursionEvent;
import com.example.demo.catalog.internal.application.usecases.commercial.offer.WithdrawAllOffersUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.pricing.DeactivateAllPriceRulesUseCase;
import com.example.demo.shared.domain.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The currency-change commercials cascade — {@code ExcursionTypeChangedListener}'s twin, one step wider: when
 * an excursion's cost currency changes, every active price rule is retired <em>and</em> every live offer is
 * withdrawn, because all of them are denominated in (or advertised against) money that no longer exists on
 * this excursion. The aggregate already cleared its transfer area rules synchronously inside
 * {@code changeCostCurrency}. Until the excursion is re-priced in the new currency it has no active price, the
 * live recompute (driven by the {@code CommercialsEvent.Changed} these wipes publish) takes its card off sale,
 * and — where commercial readiness gates publication — it demotes out of PUBLISHED rather than selling
 * unpriced.
 *
 * <p>Idempotent: a redelivered event finds nothing active and flips zero. Failures are logged and rethrown so
 * the event publication stays incomplete and retries — silently losing this cascade would leave old-currency
 * amounts quoting as new-currency money.
 */
@Component
class ExcursionCurrencyChangedListener {

    private static final Logger log = LoggerFactory.getLogger(ExcursionCurrencyChangedListener.class);

    private final DeactivateAllPriceRulesUseCase deactivateAllRules;
    private final WithdrawAllOffersUseCase withdrawAllOffers;

    ExcursionCurrencyChangedListener(
            DeactivateAllPriceRulesUseCase deactivateAllRules, WithdrawAllOffersUseCase withdrawAllOffers) {
        this.deactivateAllRules = deactivateAllRules;
        this.withdrawAllOffers = withdrawAllOffers;
    }

    @ApplicationModuleListener
    void on(ExcursionEvent.ExcursionCurrencyChanged event) {
        int rules = require("price-rule wipe", event,
                deactivateAllRules.execute(new DeactivateAllPriceRulesUseCase.Command(event.excursionId())));
        int offers = require("offer wipe", event,
                withdrawAllOffers.execute(new WithdrawAllOffersUseCase.Command(event.excursionId())));
        if (rules > 0 || offers > 0) {
            log.info("Currency change {} → {} on excursion {}: retired {} price rule(s), withdrew {} offer(s) — "
                            + "re-price from scratch in {}",
                    event.previousCurrency(), event.currency(), event.excursionId(), rules, offers, event.currency());
        }
    }

    private int require(String step, ExcursionEvent.ExcursionCurrencyChanged event, Result<Integer, ?> result) {
        return switch (result) {
            case Result.Success<Integer, ?> success -> success.value();
            case Result.Failure<Integer, ?> failure -> {
                log.error("Currency-change {} failed for excursion {} — rethrowing so the event retries: {}",
                        step, event.excursionId(), failure.error());
                throw new IllegalStateException("currency-change " + step + " failed: " + failure.error());
            }
        };
    }
}
