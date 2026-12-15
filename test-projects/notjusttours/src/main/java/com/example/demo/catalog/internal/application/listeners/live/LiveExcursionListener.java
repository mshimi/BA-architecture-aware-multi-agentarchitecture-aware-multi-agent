package com.example.demo.catalog.internal.application.listeners.live;

import com.example.demo.catalog.CommercialsEvent;
import com.example.demo.catalog.ExcursionEvent;
import com.example.demo.catalog.SoldSeatsProvider;
import com.example.demo.catalog.internal.application.usecases.live.MakeExcursionLiveUseCase;
import com.example.demo.catalog.internal.application.usecases.live.RecalculateUseCase;
import com.example.demo.catalog.internal.application.usecases.live.TakeExcursionOfflineUseCase;
import com.example.demo.shared.domain.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Keeps the {@code live_excursions} projection in step with the catalog: anything that can change an excursion's
 * public visibility, card content or best price triggers a rebuild of that excursion's row.
 *
 * <ul>
 *   <li><strong>Excursion events</strong> — an {@link ExcursionEvent.ExcursionUnpublished unpublish} removes the
 *       row; every other excursion event recomputes it through {@link RecalculateUseCase} (previously these were
 *       routed to a no-op stub, so type/transfer changes never reached the live card — A4/A10; a recompute of a
 *       not-yet-live excursion is a harmless no-op that resolves to the remove path).</li>
 *   <li><strong>Commercials events</strong> — a price rule, schedule, stop-sale, offer or config write can move
 *       the best price, availability or the rate window, so the row is recomputed.</li>
 *   <li><strong>Sold-seat changes</strong> ({@link SoldSeatsProvider.Changed}, published by the
 *       {@code excursionseats} ledger) — a booking holding seats or a cancellation releasing them can flip a
 *       day sold-out (out of the sellable dates) or move the cheapest departure, so the row is recomputed.</li>
 * </ul>
 *
 * <p>Events carry only ids and the use cases re-read authoritative state, so delivery is idempotent and
 * reordering-safe. Reacts asynchronously in its own transaction after the source change commits.
 *
 * <p><strong>Failures are loud (A9):</strong> a failed {@link Result} is logged and rethrown, so Spring
 * Modulith's incomplete-publication retry gets another attempt — silently dropping it is how a published
 * excursion used to never go live with no trace.
 */
@Component
class LiveExcursionListener {

    private static final Logger log = LoggerFactory.getLogger(LiveExcursionListener.class);

    private final MakeExcursionLiveUseCase makeLive;
    private final TakeExcursionOfflineUseCase takeOffline;
    private final RecalculateUseCase recalculate;

    LiveExcursionListener(MakeExcursionLiveUseCase makeLive, TakeExcursionOfflineUseCase takeOffline,
            RecalculateUseCase recalculate) {
        this.makeLive = makeLive;
        this.takeOffline = takeOffline;
        this.recalculate = recalculate;
    }

    @ApplicationModuleListener
    void on(ExcursionEvent event) {
        switch (event) {
            case ExcursionEvent.ExcursionPublished published ->
                    require(makeLive.execute(new MakeExcursionLiveUseCase.Command(published.excursionId())),
                            "make-live", published);
            case ExcursionEvent.ExcursionUnpublished unpublished ->
                    require(takeOffline.execute(new TakeExcursionOfflineUseCase.Command(unpublished.excursionId())),
                            "take-offline", unpublished);
            default ->
                    require(recalculate.execute(new RecalculateUseCase.Command(event.excursionId())),
                            "recompute", event);
        }
    }

    @ApplicationModuleListener
    void on(CommercialsEvent event) {
        // A price / schedule / stop-sale / offer / config change can flip sellability or move the best price:
        // recompute the row — publish (mint / refresh) when sellable, unpublish (take off sale) when not.
        require(recalculate.execute(new RecalculateUseCase.Command(event.excursionId())), "recompute", event);
    }

    @ApplicationModuleListener
    void on(SoldSeatsProvider.Changed event) {
        // The seat ledger moved (a booking held seats, or a cancellation gave them back): the materialised card
        // bakes availability in — a sold-out day must leave the sellable dates and the from-price may shift.
        require(recalculate.execute(new RecalculateUseCase.Command(event.excursionId())), "recompute", event);
    }

    @ApplicationModuleListener
    void on(com.example.demo.catalog.ExcursionRatingSource.Changed event) {
        // The review aggregate moved (a submit, or a seeded batch made/swept): the card's social proof is
        // materialised, so the row recomputes to pick the new real figures up.
        require(recalculate.execute(new RecalculateUseCase.Command(event.excursionId())), "recompute", event);
    }

    /** Log-and-rethrow on failure so the event publication stays incomplete and is retried. */
    private void require(Result<?, ?> result, String action, Object event) {
        if (result instanceof Result.Failure<?, ?> failure) {
            log.error("Live projection {} failed for {} — rethrowing so the event retries: {}",
                    action, event, failure.error());
            throw new IllegalStateException(
                    "live projection " + action + " failed: " + failure.error());
        }
    }
}
