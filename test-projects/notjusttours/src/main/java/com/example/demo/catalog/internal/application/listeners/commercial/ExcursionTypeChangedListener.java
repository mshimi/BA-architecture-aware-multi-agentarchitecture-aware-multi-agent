package com.example.demo.catalog.internal.application.listeners.commercial;

import com.example.demo.catalog.ExcursionEvent;
import com.example.demo.catalog.internal.application.usecases.commercial.pricing.DeactivateAllPriceRulesUseCase;
import com.example.demo.shared.domain.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The type-change pricing cascade (D2) — the listener {@code ExcursionType}'s Javadoc promised but that never
 * existed: when an excursion flips SHARED ↔ PRIVATE, every active price rule is retired, because the two types
 * price with different shapes (per-person units vs group brackets) and a surviving rule of the old shape quotes
 * wrong money. The excursion must then be re-priced from scratch; until it is, it has no active price, the live
 * recompute (driven by the {@code CommercialsEvent.Changed} this cascade publishes) takes its card off sale, and
 * — once commercial readiness gates publication — it demotes out of PUBLISHED rather than selling unpriced.
 *
 * <p>Idempotent: a redelivered event finds nothing active and deactivates zero. Failures are logged and
 * rethrown so the event publication stays incomplete and retries — silently losing this cascade would leave
 * wrong-shaped rules winning quotes.
 */
@Component
class ExcursionTypeChangedListener {

    private static final Logger log = LoggerFactory.getLogger(ExcursionTypeChangedListener.class);

    private final DeactivateAllPriceRulesUseCase deactivateAll;

    ExcursionTypeChangedListener(DeactivateAllPriceRulesUseCase deactivateAll) {
        this.deactivateAll = deactivateAll;
    }

    @ApplicationModuleListener
    void on(ExcursionEvent.ExcursionTypeChanged event) {
        Result<Integer, ?> result =
                deactivateAll.execute(new DeactivateAllPriceRulesUseCase.Command(event.excursionId()));
        switch (result) {
            case Result.Success<Integer, ?> success -> {
                if (success.value() > 0) {
                    log.info("Type change {} → {} on excursion {}: retired {} price rule(s) — re-price from scratch",
                            event.previousType(), event.type(), event.excursionId(), success.value());
                }
            }
            case Result.Failure<Integer, ?> failure -> {
                log.error("Type-change pricing cascade failed for excursion {} — rethrowing so the event retries: {}",
                        event.excursionId(), failure.error());
                throw new IllegalStateException("type-change pricing cascade failed: " + failure.error());
            }
        }
    }
}
