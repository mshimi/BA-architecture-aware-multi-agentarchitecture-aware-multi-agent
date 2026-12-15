package com.example.demo.catalog.internal.application.usecases.live;

import com.example.demo.catalog.internal.application.live.LiveExcursionFactory;
import com.example.demo.catalog.internal.application.live.LiveFromPriceResolver;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionException;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recomputes an excursion's live projection from its current commercials — driven by a commercials change (a price
 * rule, schedule, stop-sale, offer or config write). Publishes it (mints a fresh LIVE row, or refreshes the price
 * of the existing one) when it is publicly sellable, or unpublishes it (takes the LIVE row off sale) when it is
 * not. Loads the commercials <strong>once</strong> and resolves off that single instance via
 * {@link LiveFromPriceResolver}.
 */
@UseCase
public class RecalculateUseCase extends LiveExcursionUseCase<RecalculateUseCase.Command, Void> {

    private final ExcursionCommercialsRepository commercials;
    private final LiveFromPriceResolver fromPriceResolver;
    private final LiveExcursionFactory liveExcursionFactory;

    public RecalculateUseCase(LiveExcursionRepository liveExcursions, ExcursionCommercialsRepository commercials,
            LiveFromPriceResolver fromPriceResolver, LiveExcursionFactory liveExcursionFactory) {
        super(liveExcursions);
        this.commercials = commercials;
        this.fromPriceResolver = fromPriceResolver;
        this.liveExcursionFactory = liveExcursionFactory;
    }

    /** Recompute the given excursion's live projection. */
    public record Command(UUID excursionId) {
    }

    @Override
    @Transactional
    public Result<Void, LiveExcursionException> execute(Command command) {
        UUID excursionId = command.excursionId();

        // ForEdit = a FRESH assembly, never the shared cache (A2): this listener races the cache eviction that
        // follows the same commit, so a cached read could rebuild the row from the pre-write aggregate — the
        // storefront card would keep the old price until the next event or the nightly sweep.
        ExcursionCommercials commercial = commercials.findByIdForEdit(excursionId).orElse(null);
        if (commercial == null) {
            takeOffSale(excursionId); // no commercials → not sellable
            return Result.success(null);
        }

        if (fromPriceResolver.resolve(commercial) instanceof LiveFromPriceResolver.Result.Sellable sellable) {
            publish(commercial, sellable);
        } else {
            takeOffSale(excursionId); // NotPublished or NoActivePrice → not sellable
        }
        return Result.success(null);
    }

    /**
     * Ensure the excursion is live at the resolved from-price and sellable dates: refresh the existing LIVE row, or
     * mint a new one.
     */
    private void publish(ExcursionCommercials commercial, LiveFromPriceResolver.Result.Sellable sellable) {
        Optional<LiveExcursion> live = findLive(commercial.excursionId());
        if (live.isPresent()) {
            live.get().refresh(sellable.fromPrice(), sellable.fromPriceBaseAmount(), sellable.sellableDates());
            // Card facts too (A4): a recompute triggered by a type / transfer change must move the row's
            // projected fields, not just its price — they used to stay frozen at mint time.
            live.get().refreshCard(commercial.type(), commercial.transferRequirement(),
                    commercial.confirmationMode());
            // And the social proof: a rating change recomputes through here, so the trust figures must
            // re-read their sources — they too used to stay frozen at mint time.
            live.get().refreshSocialProof(liveExcursionFactory.socialProofFor(commercial.excursionId()));
            save(live.get());
        } else {
            save(liveExcursionFactory.create(commercial, sellable.fromPrice(), sellable.fromPriceBaseAmount(),
                    sellable.sellableDates()));
        }
    }
}
