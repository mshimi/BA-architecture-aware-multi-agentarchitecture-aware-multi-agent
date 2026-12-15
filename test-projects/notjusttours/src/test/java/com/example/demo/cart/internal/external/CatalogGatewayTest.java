package com.example.demo.cart.internal.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.cart.BookingFields;
import com.example.demo.cart.BookingFieldAmendment;
import com.example.demo.cart.CancellationSnapshot;
import com.example.demo.catalog.BookingPricing;
import com.example.demo.catalog.ExcursionCardQueries;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Pure mapping tests for {@link CatalogGateway}: catalog's rich {@code BookingPricing.Quote} / {@code ExcursionCard}
 * → booking-owned {@code Quote} / {@code CardInfo}, with catalog enums translated to booking's own value types. The
 * collaborators {@link BookingPricing} / {@link ExcursionCardQueries} are mocked (no Spring context).
 */
class CatalogGatewayTest {

    private final BookingPricing pricing = mock(BookingPricing.class);
    private final ExcursionCardQueries cards = mock(ExcursionCardQueries.class);
    private final CatalogGateway gateway = new CatalogGateway(pricing, cards);

    private static Translated<String> t(String english) {
        return new Translated<>(Map.of(Language.ENGLISH, english));
    }

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    @Test
    void liveCardMapsFieldsAndSharedKind() {
        UUID excursionId = UUID.randomUUID();
        UUID coverId = UUID.randomUUID();
        UUID cityId = UUID.randomUUID();
        UUID supplierId = UUID.randomUUID();
        Translated<String> title = t("Desert Safari");
        Translated<String> meetDesc = t("Lobby");
        when(cards.liveCard(excursionId)).thenReturn(Optional.of(new ExcursionCardQueries.ExcursionCard(
                excursionId, "desert-safari", title, ExcursionCardQueries.ExcursionType.SHARED, coverId, cityId,
                supplierId, meetDesc, "Sheikh Zayed Rd")));

        Optional<CatalogGateway.CardInfo> info = gateway.liveCard(excursionId);

        assertThat(info).contains(new CatalogGateway.CardInfo(excursionId, "desert-safari", title,
                CatalogGateway.ExcursionKind.SHARED, coverId, cityId, supplierId, meetDesc, "Sheikh Zayed Rd"));
    }

    @Test
    void liveCardMapsPrivateKind() {
        UUID excursionId = UUID.randomUUID();
        when(cards.liveCard(excursionId)).thenReturn(Optional.of(new ExcursionCardQueries.ExcursionCard(
                excursionId, "vip-tour", t("VIP Tour"), ExcursionCardQueries.ExcursionType.PRIVATE, null, null, null,
                null, null)));

        assertThat(gateway.liveCard(excursionId))
                .map(CatalogGateway.CardInfo::type)
                .contains(CatalogGateway.ExcursionKind.PRIVATE);
    }

    @Test
    void unknownLiveCardIsEmpty() {
        UUID excursionId = UUID.randomUUID();
        when(cards.liveCard(excursionId)).thenReturn(Optional.empty());

        assertThat(gateway.liveCard(excursionId)).isEmpty();
    }

    @Test
    void quoteMapsWholeGraphToBookingOwnedTypes() {
        UUID excursionId = UUID.randomUUID();
        UUID supplierId = UUID.randomUUID();
        UUID scheduleId = UUID.randomUUID();
        UUID priceRuleId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        UUID childrenPolicyId = UUID.randomUUID();
        UUID cancellationId = UUID.randomUUID();
        UUID areaId = UUID.randomUUID();
        UUID fieldId = UUID.randomUUID();

        var cancellation = new BookingPricing.Quote.Cancellation(cancellationId, "Standard",
                List.of(new BookingPricing.Quote.Cancellation.Tier(48, 100),
                        new BookingPricing.Quote.Cancellation.Tier(24, 50)));
        var transfer = new BookingPricing.Quote.Transfer(areaId, true, eur("10.00"), eur("20.00"), 30, 60);
        // Translated has no value equals(); the gateway passes the same instances through, so reuse them below.
        Translated<String> label = t("Passport");
        Translated<String> placeholder = t("e.g. AB123");
        Translated<String> helpText = t("Your passport number");
        var field = new BookingPricing.Quote.BookingField(fieldId, "passport",
                BookingPricing.Quote.FieldType.SELECT, label, placeholder, helpText,
                List.of("A", "B"), true, BookingPricing.Quote.Scope.PER_PARTICIPANT, 3,
                BookingPricing.Quote.PrefillSource.CUSTOMER_NATIONALITY);
        var portQuote = new BookingPricing.Quote(excursionId, supplierId, Currency.EUR, scheduleId, priceRuleId,
                offerId, childrenPolicyId, cancellation, eur("100.00"),
                List.of(new BookingPricing.Quote.ChildNet(7, eur("50.00"))), eur("150.00"), eur("15.00"), transfer,
                List.of(field),
                "Africa/Cairo",
                new BookingPricing.Quote.BookingFieldAmendment(BookingPricing.Quote.AmendmentPolicy.DENIED, 72),
                false);
        when(pricing.quote(new BookingPricing.Request("desert-safari", LocalDate.of(2026, 8, 1), "09:00", 2,
                List.of(7), areaId))).thenReturn(Result.success(portQuote));

        Result<CatalogGateway.Quote, CatalogGateway.QuoteFailure> result = gateway.quote("desert-safari",
                LocalDate.of(2026, 8, 1), "09:00", 2, List.of(7), areaId);

        assertThat(result.isSuccess()).isTrue();
        CatalogGateway.Quote q = result.getSuccess().orElseThrow();
        assertThat(q.excursionId()).isEqualTo(excursionId);
        assertThat(q.supplierId()).isEqualTo(supplierId);
        assertThat(q.currency()).isEqualTo(Currency.EUR);
        assertThat(q.scheduleId()).isEqualTo(scheduleId);
        assertThat(q.priceRuleId()).isEqualTo(priceRuleId);
        assertThat(q.offerId()).isEqualTo(offerId);
        assertThat(q.childrenPolicyId()).isEqualTo(childrenPolicyId);
        assertThat(q.adultNet()).isEqualTo(eur("100.00"));
        assertThat(q.net()).isEqualTo(eur("150.00"));
        assertThat(q.offerSaving()).isEqualTo(eur("15.00"));
        assertThat(q.childNets()).containsExactly(new CatalogGateway.Quote.ChildNet(7, eur("50.00")));
        // the amendment rule is re-typed to the cart's own copy, so no catalog type leaks past the gateway
        assertThat(q.bookingFieldAmendment())
                .isEqualTo(new BookingFieldAmendment(BookingFieldAmendment.Policy.DENIED, 72));

        assertThat(q.cancellation()).isEqualTo(new CancellationSnapshot(cancellationId, "Standard",
                List.of(new CancellationSnapshot.Tier(48, 100), new CancellationSnapshot.Tier(24, 50))));

        assertThat(q.transfer()).isEqualTo(new CatalogGateway.Quote.Transfer(areaId, true, eur("10.00"),
                eur("20.00"), 30, 60));

        assertThat(q.bookingFields()).containsExactly(new CatalogGateway.Quote.FieldDef(fieldId, "passport",
                BookingFields.FieldType.SELECT, label, placeholder, helpText,
                List.of("A", "B"), true, BookingFields.Scope.PER_PARTICIPANT, 3,
                CatalogGateway.Quote.Prefill.CUSTOMER_NATIONALITY));
    }

    @Test
    void quoteFailureIsTranslated() {
        when(pricing.quote(new BookingPricing.Request("gone", LocalDate.of(2026, 8, 1), "09:00", 1, List.of(), null)))
                .thenReturn(Result.failure(BookingPricing.Failure.NOT_PUBLISHED));

        Result<CatalogGateway.Quote, CatalogGateway.QuoteFailure> result = gateway.quote("gone",
                LocalDate.of(2026, 8, 1), "09:00", 1, List.of(), null);

        assertThat(result.isSuccess()).isFalse();
        CatalogGateway.QuoteFailure failure = result.fold(success -> null, f -> f);
        assertThat(failure).isEqualTo(CatalogGateway.QuoteFailure.NOT_PUBLISHED);
    }
}
