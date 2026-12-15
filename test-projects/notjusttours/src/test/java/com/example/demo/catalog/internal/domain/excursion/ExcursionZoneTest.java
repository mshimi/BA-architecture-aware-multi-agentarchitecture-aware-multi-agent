package com.example.demo.catalog.internal.domain.excursion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The excursion's time zone: an <strong>override</strong> of its city's, resolved in the order
 * override → city → business.
 *
 * <p>Worth its own class because getting this wrong is silent. A resolution that quietly answers Cairo for a
 * product running in Spain does not fail anything — it just moves every lead-time and cancellation deadline
 * by the offset, in the customer's favour or ours depending on the sign, and nobody notices until someone
 * cancels for free three hours after they should not have been able to.
 */
class ExcursionZoneTest {

    private static Excursion newExcursion() {
        return Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Sunset Felucca Cruise")),
                        ExcursionType.SHARED,
                        TransferRequirement.OPTIONAL,
                        SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
    }

    @Test
    void withoutAnOverrideItRunsOnItsCitysZone() {
        Excursion excursion = newExcursion();

        assertThat(excursion.zoneOverride()).isNull();
        assertThat(excursion.effectiveZone(ZoneId.of("Europe/Madrid"))).isEqualTo(ZoneId.of("Europe/Madrid"));
    }

    @Test
    void anOverrideBeatsTheCitysZone() {
        Excursion excursion = newExcursion();

        excursion.setZoneOverride("Europe/Athens");

        assertThat(excursion.zoneOverride()).isEqualTo("Europe/Athens");
        // The city says Madrid; this excursion actually runs in Athens, and the override is what that is for.
        assertThat(excursion.effectiveZone(ZoneId.of("Europe/Madrid"))).isEqualTo(ZoneId.of("Europe/Athens"));
    }

    /**
     * The last resort — an excursion whose city no longer resolves. It answers with the business's own zone
     * rather than throwing, because the callers are pricing and cancellation paths on a sellable product: a
     * failed quote is worse than the answer every product had before zones existed.
     */
    @Test
    void withNeitherAnOverrideNorACityItFallsBackToTheBusinessZone() {
        assertThat(newExcursion().effectiveZone(null)).isEqualTo(BusinessTime.ZONE);
    }

    @Test
    void clearingTheOverrideReturnsItToItsCity() {
        Excursion excursion = newExcursion();
        excursion.setZoneOverride("Europe/Athens");

        excursion.setZoneOverride(null);

        assertThat(excursion.zoneOverride()).isNull();
        assertThat(excursion.effectiveZone(ZoneId.of("Europe/Madrid"))).isEqualTo(ZoneId.of("Europe/Madrid"));
    }

    /** Blank is not a zone — it is an empty form field, and it must clear rather than be stored and parsed later. */
    @Test
    void aBlankOverrideClearsRatherThanStoresGarbage() {
        Excursion excursion = newExcursion();
        excursion.setZoneOverride("Europe/Athens");

        excursion.setZoneOverride("   ");

        assertThat(excursion.zoneOverride()).isNull();
    }

    /**
     * A typo is rejected at the edit, not at some customer's cancellation months later — which is the whole
     * reason the value is validated on the way in rather than on the way out.
     */
    @Test
    void anUnknownZoneIsRejectedWhenItIsSetNotWhenItIsRead() {
        Excursion excursion = newExcursion();

        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> excursion.setZoneOverride("Europe/Atlantis"))
                .withMessageContaining("Europe/Atlantis");

        assertThat(excursion.zoneOverride()).isNull();
    }

    @Test
    void anOverrideIsNormalisedToItsCanonicalId() {
        Excursion excursion = newExcursion();

        excursion.setZoneOverride("  Europe/Madrid  ");

        assertThat(excursion.zoneOverride()).isEqualTo("Europe/Madrid");
    }
}
