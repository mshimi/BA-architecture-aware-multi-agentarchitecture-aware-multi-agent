package com.example.demo.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

/** {@link Party#minus} peels off a contained subset (used to split a booking) and rejects non-subsets. */
class PartyTest {

    @Test
    void peelsOffASubset() {
        Party remaining = Party.of(3, List.of(5, 8, 8)).minus(Party.of(1, List.of(8)));

        assertThat(remaining.adults()).isEqualTo(2);
        assertThat(remaining.children()).containsExactly(5, 8);
        assertThat(remaining.pax()).isEqualTo(4);
    }

    @Test
    void rejectsMoreAdultsThanPresent() {
        assertThatThrownBy(() -> Party.of(1, List.of()).minus(Party.of(2, List.of())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsAChildAgeNotInTheParty() {
        assertThatThrownBy(() -> Party.of(2, List.of(5)).minus(Party.of(0, List.of(9))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
