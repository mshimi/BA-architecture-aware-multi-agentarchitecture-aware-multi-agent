package com.example.demo.catalog.internal.domain.excursion.classification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import org.junit.jupiter.api.Test;

/**
 * The booking-field amendment rule: the platform default every excursion starts from, and the deadline logic a
 * caller asks it about.
 */
class BookingFieldAmendmentTest {

    @Test
    void theDefaultIsAllowedUpToADayBeforeTheStart() {
        BookingFieldAmendment defaults = BookingFieldAmendment.defaults();

        assertThat(defaults.policy()).isEqualTo(BookingFieldAmendment.Policy.ALLOWED);
        assertThat(defaults.hoursBeforeStart()).isEqualTo(24);
        assertThat(defaults.allowed()).isTrue();
    }

    @Test
    void anAmendmentIsInTimeUntilTheCutOff() {
        BookingFieldAmendment rule = BookingFieldAmendment.defaults();

        assertThat(rule.allowsAmendmentWith(48)).isTrue();   // two days out
        assertThat(rule.allowsAmendmentWith(24)).isTrue();   // exactly on the cut-off
        assertThat(rule.allowsAmendmentWith(23)).isFalse();  // inside it
    }

    @Test
    void aTripAlreadyUnderWayIsNeverAmendable() {
        BookingFieldAmendment noNotice = new BookingFieldAmendment(BookingFieldAmendment.Policy.ALLOWED, 0);

        // Even a zero-hour cut-off stops at departure: 0 and negative hours are both "too late".
        assertThat(noNotice.allowsAmendmentWith(1)).isTrue();
        assertThat(noNotice.allowsAmendmentWith(0)).isFalse();
        assertThat(noNotice.allowsAmendmentWith(-3)).isFalse();
    }

    @Test
    void aDeniedPolicyRefusesHoweverEarlyItIs() {
        BookingFieldAmendment denied = new BookingFieldAmendment(BookingFieldAmendment.Policy.DENIED, 24);

        assertThat(denied.allowed()).isFalse();
        assertThat(denied.allowsAmendmentWith(1000)).isFalse();
    }

    @Test
    void theRuleRejectsNonsense() {
        assertThatThrownBy(() -> new BookingFieldAmendment(BookingFieldAmendment.Policy.ALLOWED, -1))
                .isInstanceOf(ExcursionException.InvalidContent.class);
        assertThatThrownBy(() -> new BookingFieldAmendment(null, 24))
                .isInstanceOf(NullPointerException.class);
    }
}
