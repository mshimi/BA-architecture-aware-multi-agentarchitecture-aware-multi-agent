package com.example.demo.catalog.internal.domain.commercials;

import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.commercials;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.dailySchedule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.defaults;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.excursion;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.percentageOffer;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.perPersonRule;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import com.example.demo.catalog.internal.application.live.LiveFromPriceResolver;
import com.example.demo.catalog.internal.application.live.LiveFromPriceResolver.Result;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.external.CurrencyGateway;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link LiveFromPriceResolver} — the sellable-state + storefront "from" price it resolves from a
 * loaded {@link ExcursionCommercials}. Pure in-memory (no Spring); built with {@link CommercialsQuotingFixtures}.
 */
class LiveFromPriceResolverTest {

    // Identity currency gateway — the fixtures are single-currency (EUR), so the base-currency sort key equals the
    // native amount; these tests assert the native from-price, not the sort key.
    private final LiveFromPriceResolver resolver = new LiveFromPriceResolver(identityGateway(), java.time.Clock.systemUTC());

    private static CurrencyGateway identityGateway() {
        CurrencyGateway gateway = mock(CurrencyGateway.class);
        lenient().when(gateway.convert(any(), any(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        return gateway;
    }

    /** A rule valid from today + a daily schedule guarantees priced, bookable departures inside the month window. */
    private static final LocalDate FROM_TODAY = LocalDate.now();

    @Test
    void sellableWithoutOfferYieldsAListFromPrice() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM_TODAY)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults());

        Result result = resolver.resolve(com);

        assertThat(result).isInstanceOf(Result.Sellable.class);
        FromPrice fromPrice = ((Result.Sellable) result).fromPrice();
        assertThat(fromPrice.amount()).isEqualByComparingTo("50.00");
        assertThat(fromPrice.hasOffer()).isFalse();
    }

    @Test
    void sellableWithAnOfferYieldsListPlusDiscountedFromPrice() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM_TODAY)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(percentageOffer(10, FROM_TODAY.plusDays(15))), defaults());

        Result result = resolver.resolve(com);

        assertThat(result).isInstanceOf(Result.Sellable.class);
        FromPrice fromPrice = ((Result.Sellable) result).fromPrice();
        assertThat(fromPrice.amount()).isEqualByComparingTo("50.00");      // list
        assertThat(fromPrice.offerAmount()).isEqualByComparingTo("45.00"); // after the 10% offer
        assertThat(fromPrice.offerKind()).isEqualTo(OfferKind.PERCENTAGE_DISCOUNT);
    }

    @Test
    void publishedButUnpricedIsNoActivePrice() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(), List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults()); // no price rule

        assertThat(resolver.resolve(com)).isInstanceOf(Result.NoActivePrice.class);
    }

    @Test
    void unpublishedExcursionIsNotPublished() {
        // Even with a valid schedule + rule, an unpublished excursion is not sellable.
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED, false),
                List.of(perPersonRule("50.00", FROM_TODAY)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults());

        assertThat(resolver.resolve(com)).isInstanceOf(Result.NotPublished.class);
    }

    @Test
    void findsPricesLaterInTheHorizonWindow() {
        // Priced only from the start of the month-after-next (~2 months out) — still inside the resolver's single
        // rolling 90-day horizon window, so it is found and sellable.
        LocalDate laterStart = YearMonth.now().plusMonths(2).atDay(1);
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", laterStart)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults());

        Result result = resolver.resolve(com);

        assertThat(result).isInstanceOf(Result.Sellable.class);
        assertThat(((Result.Sellable) result).fromPrice().amount()).isEqualByComparingTo("50.00");
    }
}
