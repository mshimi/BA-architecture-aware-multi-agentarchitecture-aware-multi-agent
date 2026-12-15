package com.example.demo.catalog.internal.domain.excursion.publication;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.content.ItineraryStep;
import com.example.demo.catalog.internal.domain.excursion.media.MediaItem;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Pure-domain checks for the publish-readiness checklist ({@link Excursion#readinessReport()}) — no Spring: the
 * aggregate is assembled through its builder / mutators and evaluated in memory.
 */
class PublishReadinessTest {

    private static final Translated<String> EN = new Translated<>(Map.of(Language.ENGLISH, "English text"));

    @Test
    void aBareExcursionListsEveryMissingRequirement() {
        // Only a title (required by the builder) and the builder's default cancellation policy are present; a fresh
        // excursion allows children by default, so a children policy is also required.
        Excursion excursion = base(TransferRequirement.OPTIONAL).build();

        ReadinessReport report = excursion.readinessReport();

        assertThat(report.ready()).isFalse();
        assertThat(report.missing()).containsExactlyInAnyOrder(
                PublishRequirement.SHORT_DESCRIPTION,
                PublishRequirement.LONG_DESCRIPTION,
                PublishRequirement.HIGHLIGHTS,
                PublishRequirement.ITINERARY,
                PublishRequirement.MEETING_POINT, // OPTIONAL ⇒ can book without transfer ⇒ meeting point required
                PublishRequirement.COVER_IMAGE,
                PublishRequirement.GALLERY_IMAGES,
                PublishRequirement.CATEGORY,
                PublishRequirement.CHILDREN_POLICY, // children allowed by default ⇒ a children policy is required
                PublishRequirement.TRANSFER_AREA); // OPTIONAL ⇒ transfer offered ⇒ an area is required
        // The title and the (builder-default) cancellation policy are already satisfied.
        assertThat(report.missing())
                .doesNotContain(PublishRequirement.TITLE, PublishRequirement.CANCELLATION_POLICY);
    }

    @Test
    void aFullyPopulatedExcursionIsReady() {
        Excursion excursion = base(TransferRequirement.OPTIONAL)
                .shortDescription(EN)
                .longDescription(EN)
                .highlights(List.of(EN))
                .itinerary(List.of(new ItineraryStep.Texts(EN, EN)))
                .meetingPoint(EN, "Main pier, gate 3")
                .coverImage(UUID.randomUUID())
                .galleryImages(gallery(PublishReadinessChecker.MIN_GALLERY_IMAGES))
                .categories(Set.of(UUID.randomUUID()))
                .childAdmission(new ChildAdmission(false, 18)) // adults only ⇒ no children policy required
                .areaTransfers(List.of(new ExcursionBuilder.AreaTransferInput(
                        UUID.randomUUID(), new BigDecimal("10.00"),
                        com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow.of(30, 45))))
                .build();

        ReadinessReport report = excursion.readinessReport();

        assertThat(report.ready()).isTrue();
        assertThat(report.missing()).isEmpty();
    }

    @Test
    void allowingChildrenRequiresAChildrenPolicy() {
        // Otherwise fully populated, children allowed (the builder default) but no children policy.
        Excursion excursion = base(TransferRequirement.UNAVAILABLE)
                .shortDescription(EN)
                .longDescription(EN)
                .highlights(List.of(EN))
                .itinerary(List.of(new ItineraryStep.Texts(EN, EN)))
                .meetingPoint(EN, "Main pier")
                .coverImage(UUID.randomUUID())
                .galleryImages(gallery(PublishReadinessChecker.MIN_GALLERY_IMAGES))
                .categories(Set.of(UUID.randomUUID()))
                .childAdmission(new ChildAdmission(true, null)) // children allowed, no policy
                .build();

        assertThat(excursion.readinessReport().missing()).containsExactly(PublishRequirement.CHILDREN_POLICY);
    }

    @Test
    void oneImageShortOfTheMinimumIsNotReady() {
        Excursion excursion = base(TransferRequirement.UNAVAILABLE) // no transfer area needed
                .shortDescription(EN)
                .longDescription(EN)
                .highlights(List.of(EN))
                .itinerary(List.of(new ItineraryStep.Texts(EN, EN)))
                .meetingPoint(EN, "Main pier") // UNAVAILABLE ⇒ can book without transfer ⇒ meeting point required
                .coverImage(UUID.randomUUID())
                .galleryImages(gallery(PublishReadinessChecker.MIN_GALLERY_IMAGES - 1))
                .categories(Set.of(UUID.randomUUID()))
                .childAdmission(new ChildAdmission(false, 18)) // adults only ⇒ no children policy required
                .build();

        ReadinessReport report = excursion.readinessReport();

        assertThat(report.missing()).containsExactly(PublishRequirement.GALLERY_IMAGES);
    }

    @Test
    void requiredTransferDoesNotDemandAMeetingPoint() {
        // REQUIRED ⇒ the guest is always picked up, so a meeting point is not required — but a transfer area is.
        Excursion excursion = base(TransferRequirement.REQUIRED)
                .shortDescription(EN)
                .longDescription(EN)
                .highlights(List.of(EN))
                .itinerary(List.of(new ItineraryStep.Texts(EN, EN)))
                .coverImage(UUID.randomUUID())
                .galleryImages(gallery(PublishReadinessChecker.MIN_GALLERY_IMAGES))
                .categories(Set.of(UUID.randomUUID()))
                .childAdmission(new ChildAdmission(false, 18)) // adults only ⇒ no children policy required
                .build();

        ReadinessReport report = excursion.readinessReport();

        assertThat(report.missing()).containsExactly(PublishRequirement.TRANSFER_AREA);
        assertThat(report.missing()).doesNotContain(PublishRequirement.MEETING_POINT);
    }

    private static ExcursionBuilder base(TransferRequirement transfer) {
        return Excursion.builder(
                new Translated<>(Map.of(Language.ENGLISH, "Reef Snorkeling")),
                ExcursionType.SHARED, transfer, SupplierInfo.of(UUID.randomUUID()), Currency.EUR);
    }

    private static List<MediaItem> gallery(int count) {
        return java.util.stream.IntStream.range(0, count)
                .mapToObj(i -> new MediaItem(UUID.randomUUID(), i))
                .toList();
    }
}
