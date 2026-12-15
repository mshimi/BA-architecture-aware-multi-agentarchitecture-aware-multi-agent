package com.example.demo.catalog.internal.application.usecases.live;

import com.example.demo.catalog.internal.application.live.LiveExcursionFactory;
import com.example.demo.catalog.internal.application.live.LiveFromPriceResolver;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionException;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes an excursion live — creates a new {@code live_excursions} row from the excursion's current state, marked
 * {@link com.example.demo.catalog.internal.domain.live.State#LIVE}, so it appears in the storefront. A row is
 * never re-lived once removed; going live always mints a fresh row.
 *
 * <p>Loads the commercials <strong>once</strong> and resolves everything from that single instance: the published
 * gate + storefront "from" price via {@link LiveFromPriceResolver}, and the row itself via
 * {@link LiveExcursionFactory}. Not published → {@link LiveExcursionException.ExcursionNotPublished}; published but
 * unpriced → a live row with no from-price (a later recompute fills it once a price becomes active).
 */
@UseCase
public class MakeExcursionLiveUseCase extends LiveExcursionUseCase<MakeExcursionLiveUseCase.Command, LiveExcursion> {

    private final ExcursionCommercialsRepository commercials;
    private final LiveFromPriceResolver fromPriceResolver;
    private final LiveExcursionFactory liveExcursionFactory;

    public MakeExcursionLiveUseCase(LiveExcursionRepository liveExcursions, ExcursionCommercialsRepository commercials,
            LiveFromPriceResolver fromPriceResolver, LiveExcursionFactory liveExcursionFactory) {
        super(liveExcursions);
        this.commercials = commercials;
        this.fromPriceResolver = fromPriceResolver;
        this.liveExcursionFactory = liveExcursionFactory;
    }

    /** Make the given excursion live. */
    public record Command(UUID excursionId) {
    }

    @Override
    @Transactional
    public Result<LiveExcursion, LiveExcursionException> execute(Command command) {
        UUID excursionId = command.excursionId();

        // Idempotent: at most one LIVE row per excursion — if it is already live, do not mint a second. The check
        // is the fast path; the partial unique index `(excursion_id) WHERE state = 'LIVE'` is what actually holds,
        // because two async listeners (a publish racing a commercials recompute) can both reach it seeing nothing.
        Optional<LiveExcursion> alreadyLive = findLive(excursionId);
        if (alreadyLive.isPresent()) {
            return Result.success(alreadyLive.get());
        }

        // Load the commercials once and resolve the live rate (published gate + from-price) off that one instance.
        // ForEdit = a FRESH assembly, never the shared cache (A2): on ExcursionPublished this races the cache
        // eviction from the same commit — a cached read could see the still-unpublished aggregate, fail as
        // NotPublished, and the excursion would never go live.
        ExcursionCommercials commercial = commercials.findByIdForEdit(excursionId).orElse(null);
        if (commercial == null) {
            return Result.failure(new LiveExcursionException.ExcursionNotFound(excursionId));
        }
        LiveFromPriceResolver.Result rate = fromPriceResolver.resolve(commercial);
        if (rate instanceof LiveFromPriceResolver.Result.NotPublished) {
            return Result.failure(new LiveExcursionException.ExcursionNotPublished(excursionId));
        }
        // Sellable → its from-price + sellable dates; published-but-unpriced (NoActivePrice) → live with neither.
        FromPrice fromPrice = null;
        BigDecimal fromPriceBaseAmount = null;
        List<String> sellableDates = List.of();
        if (rate instanceof LiveFromPriceResolver.Result.Sellable sellable) {
            fromPrice = sellable.fromPrice();
            fromPriceBaseAmount = sellable.fromPriceBaseAmount();
            sellableDates = sellable.sellableDates();
        }

        return Result.success(save(liveExcursionFactory.create(commercial, fromPrice, fromPriceBaseAmount, sellableDates)));
    }
}
