package com.example.demo.catalog.internal.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.catalog.internal.domain.excursion.classification.InfoKind;
import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.excursionref.BookingFieldView;
import com.example.demo.excursionref.CategoryView;
import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.InfoItemView;
import com.example.demo.excursionref.InfoType;
import com.example.demo.excursionref.PrefillSource;
import com.example.demo.excursionref.ReviewPointView;
import com.example.demo.excursionref.TagView;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Pure mapping tests for {@link ExcursionRefGateway}: excursionref's view records → catalog-owned {@code …Info}
 * records with the gateway-owned {@link ExcursionRefGateway.FieldType}/{@link ExcursionRefGateway.Prefill} enums
 * (the translation that keeps {@code excursionref.BookingFieldType} from leaking into catalog view DTOs).
 * {@link ExcursionRefQueries} is mocked (no Spring context).
 */
class ExcursionRefGatewayTest {

    private final ExcursionRefQueries references = mock(ExcursionRefQueries.class);
    private final ExcursionRefGateway gateway = new ExcursionRefGateway(references);

    private static Translated<String> t(String english) {
        return new Translated<>(Map.of(Language.ENGLISH, english));
    }

    @Test
    void categoriesTagsInfoItemsReviewPointsAreMapped() {
        UUID catId = UUID.randomUUID();
        UUID tagId = UUID.randomUUID();
        UUID infoId = UUID.randomUUID();
        UUID rpId = UUID.randomUUID();
        Translated<String> catName = t("Diving");
        Translated<String> tagName = t("Family");
        Translated<String> infoText = t("Bring a towel");
        Translated<String> rpLabel = t("Guide");
        when(references.categories()).thenReturn(List.of(new CategoryView.Summary(catId, "diving", catName, 3)));
        when(references.tags()).thenReturn(List.of(new TagView.Summary(tagId, "family", tagName)));
        when(references.infoItems()).thenReturn(List.of(
                new InfoItemView.Summary(infoId, InfoType.WHAT_TO_BRING, infoText, 1)));
        when(references.reviewPoints()).thenReturn(List.of(
                new ReviewPointView.Summary(rpId, "guide", "star", rpLabel, 2)));

        assertThat(gateway.categories()).containsExactly(new ExcursionRefGateway.CategoryInfo(catId, "diving", catName, 3));
        assertThat(gateway.tags()).containsExactly(new ExcursionRefGateway.TagInfo(tagId, "family", tagName));
        assertThat(gateway.infoItems()).containsExactly(new ExcursionRefGateway.InfoItemInfo(
                infoId, InfoKind.WHAT_TO_BRING, infoText, 1));
        assertThat(gateway.reviewPoints())
                .containsExactly(new ExcursionRefGateway.ReviewPointInfo(rpId, "guide", rpLabel, 2));
    }

    @Test
    void bookingFieldSummaryTranslatesTheFieldType() {
        UUID id = UUID.randomUUID();
        Translated<String> label = t("Passport");
        when(references.bookingFields()).thenReturn(List.of(
                new BookingFieldView.Summary(id, "passport", BookingFieldType.SELECT, label)));

        assertThat(gateway.bookingFields()).containsExactly(new ExcursionRefGateway.BookingFieldInfo(
                id, "passport", ExcursionRefGateway.FieldType.SELECT, label));
    }

    @Test
    void bookingFieldDetailTranslatesTypeAndPrefill() {
        UUID id = UUID.randomUUID();
        Translated<String> label = t("Passport");
        Translated<String> placeholder = t("e.g. AB123");
        Translated<String> helpText = t("Your passport number");
        when(references.bookingField(id)).thenReturn(Optional.of(new BookingFieldView.Detail(
                id, "passport", BookingFieldType.TEL, List.of("A", "B"), true, 3, label, placeholder, helpText,
                PrefillSource.CUSTOMER_NATIONALITY)));

        assertThat(gateway.bookingField(id)).contains(new ExcursionRefGateway.BookingFieldDetailInfo(
                "passport", ExcursionRefGateway.FieldType.TEL, label, placeholder, helpText, List.of("A", "B"),
                ExcursionRefGateway.Prefill.CUSTOMER_NATIONALITY));
    }

    @Test
    void bookingFieldDetailMapsNullPrefillToNone() {
        UUID id = UUID.randomUUID();
        Translated<String> label = t("Notes");
        when(references.bookingField(id)).thenReturn(Optional.of(new BookingFieldView.Detail(
                id, "notes", BookingFieldType.TEXT, null, true, 0, label, null, null, null)));

        assertThat(gateway.bookingField(id))
                .map(ExcursionRefGateway.BookingFieldDetailInfo::prefill)
                .contains(ExcursionRefGateway.Prefill.NONE);
    }

    @Test
    void activeChecksReadTheActiveFlag() {
        UUID catId = UUID.randomUUID();
        when(references.category(catId)).thenReturn(Optional.of(
                new CategoryView.Detail(catId, "diving", false, 0, null, t("Diving"))));

        assertThat(gateway.categoryActive(catId)).contains(false);
    }

    @Test
    void unknownBookingFieldIsEmpty() {
        UUID id = UUID.randomUUID();
        when(references.bookingField(id)).thenReturn(Optional.empty());

        assertThat(gateway.bookingField(id)).isEmpty();
    }
}
