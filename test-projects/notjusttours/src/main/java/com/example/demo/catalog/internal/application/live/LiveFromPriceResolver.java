package com.example.demo.catalog.internal.application.live;

import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.Quoting;
import com.example.demo.catalog.internal.domain.commercials.RateCalendar;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.external.CurrencyGateway;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.time.BusinessTime;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Resolves an excursion's live rate from its (already-loaded) commercials — the storefront predicate the live
 * projection needs: is it <em>publicly sellable</em> (published AND priced), and if so at what "from …" price?
 *
 * <p>Takes an {@link ExcursionCommercials} and does everything on that single instance — the published gate
 * ({@link ExcursionCommercials#isPublished()}) and the cheapest {@link FromPrice} (over its own {@link Quoting}
 * rate calendar) — so a caller loads the commercials <strong>once</strong> and reuses it, with no repository
 * round-trips of its own. Reused by {@code MakeExcursionLiveUseCase} and (later) the recompute service.
 */
@Component
public class LiveFromPriceResolver {

    /** The currency the {@code fromPriceBaseAmount} sort key is normalised to, so prices compare across currencies. */
    private static final Currency SORT_CURRENCY = Currency.EUR;

    /** The resolved live rate: sellable at a {@link FromPrice}, or not sellable (with the reason). */
    public sealed interface Result {

        /**
         * Published AND priced — live at this from-price, sellable on these ISO dates (over the horizon).
         * {@code fromPriceBaseAmount} is the effective from-price converted to the base currency (a cross-currency
         * PRICE sort key); {@code null} only when the from-price itself is null.
         */
        record Sellable(FromPrice fromPrice, BigDecimal fromPriceBaseAmount, List<String> sellableDates)
                implements Result {}

        /** The excursion is not published. */
        record NotPublished() implements Result {}

        /** Published, but nothing is priceable in its rate window. */
        record NoActivePrice() implements Result {}
    }

    /** How far ahead the projection materialises sellable dates — and looks for the cheapest rate. */
    private static final int HORIZON_DAYS = 90;

    private final CurrencyGateway currency;
    private final java.time.Clock clock;

    public LiveFromPriceResolver(CurrencyGateway currency, java.time.Clock clock) {
        this.currency = currency;
        this.clock = clock;
    }

    /** Resolve the live rate for the given commercials. */
    public Result resolve(ExcursionCommercials commercials) {
        if (!commercials.isPublished()) {
            return new Result.NotPublished();
        }
        // One rate calendar over a rolling horizon drives BOTH the sellable dates and the cheapest "from" price. The
        // calendar keeps only priceable + bookable days, so an empty calendar means nothing is currently sellable.
        LocalDate today = BusinessTime.today(clock);
        RateCalendar calendar = commercials.ratesForPeriod(today, today.plusDays(HORIZON_DAYS),
                today, clock.instant()); // ExcursionCommercials is a Quoting
        if (calendar.days().isEmpty()) {
            return new Result.NoActivePrice();
        }
        List<String> sellableDates = calendar.days().stream().map(day -> day.date().toString()).toList();
        FromPrice fromPrice = cheapestFromPrice(calendar);
        return new Result.Sellable(fromPrice, sortAmount(fromPrice), sellableDates);
    }

    /**
     * The from-price's effective amount (after-offer, else list) converted to {@link #SORT_CURRENCY} — a
     * cross-currency comparable sort key. {@code null} when there is no from-price.
     */
    private BigDecimal sortAmount(FromPrice fromPrice) {
        if (fromPrice == null) {
            return null;
        }
        BigDecimal effective = fromPrice.hasOffer() ? fromPrice.offerAmount() : fromPrice.amount();
        return currency.convert(effective, fromPrice.currency(), SORT_CURRENCY);
    }

    /**
     * The cheapest sellable departure (lowest after-offer per-person) rendered as the storefront "from …" price — the
     * list price, plus the discounted price + offer kind when an offer applies. {@code null} only when the (already
     * non-empty) calendar somehow has no departures.
     */
    private static FromPrice cheapestFromPrice(RateCalendar calendar) {
        return calendar.days().stream()
                .flatMap(day -> day.departures().stream())
                .filter(departure -> departure.status() == RateCalendar.DepartureStatus.AVAILABLE) // shut slots have no price
                .min(Comparator.comparing(RateCalendar.Departure::perPersonFinal))
                .map(cheapest -> cheapest.offerKind() == null
                        ? FromPrice.of(cheapest.perPersonBase().amount(), cheapest.perPersonBase().currency())
                        : FromPrice.withOffer(cheapest.perPersonBase().amount(), cheapest.perPersonFinal().amount(),
                                cheapest.offerKind(), cheapest.perPersonBase().currency()))
                .orElse(null);
    }
}
