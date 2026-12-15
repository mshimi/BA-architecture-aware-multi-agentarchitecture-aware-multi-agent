package com.example.demo.iam.internal.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.Test;

/**
 * The named transitions pin their documented source state — a legal <em>edge</em> to the same target is not
 * enough. This is what keeps an email-verification link from lifting a suspension (both
 * {@code SUSPENDED → ACTIVE} and {@code PENDING_VERIFICATION → ACTIVE} are legal edges, but only the
 * latter is {@code verifyEmail}'s).
 */
class UserStateTest {

    @Test
    void namedTransitionsWalkTheirDocumentedEdge() {
        assertThat(UserState.PENDING_VERIFICATION.verifyEmail()).isEqualTo(UserState.ACTIVE);
        assertThat(UserState.DEACTIVATED.reactivate()).isEqualTo(UserState.ACTIVE);
        assertThat(UserState.SUSPENDED.reinstate()).isEqualTo(UserState.ACTIVE);
    }

    @Test
    void verifyEmailRefusesEveryOtherSourceEvenWhereTheEdgeIsLegal() {
        // SUSPENDED → ACTIVE is a legal edge (reinstate) — verifyEmail must still refuse it.
        assertThatIllegalStateException().isThrownBy(UserState.SUSPENDED::verifyEmail);
        assertThatIllegalStateException().isThrownBy(UserState.DEACTIVATED::verifyEmail);
        assertThatIllegalStateException().isThrownBy(UserState.ACTIVE::verifyEmail);
        assertThatIllegalStateException().isThrownBy(UserState.DELETED::verifyEmail);
    }

    @Test
    void reactivateOnlyLiftsADeactivation() {
        assertThatIllegalStateException().isThrownBy(UserState.SUSPENDED::reactivate);
        assertThatIllegalStateException().isThrownBy(UserState.PENDING_VERIFICATION::reactivate);
    }

    @Test
    void reinstateOnlyLiftsASuspension() {
        assertThatIllegalStateException().isThrownBy(UserState.DEACTIVATED::reinstate);
        assertThatIllegalStateException().isThrownBy(UserState.PENDING_VERIFICATION::reinstate);
    }

    @Test
    void multiSourceTransitionsStillWorkFromEachDocumentedSource() {
        assertThat(UserState.PENDING_VERIFICATION.suspend()).isEqualTo(UserState.SUSPENDED);
        assertThat(UserState.ACTIVE.suspend()).isEqualTo(UserState.SUSPENDED);
        assertThat(UserState.DEACTIVATED.suspend()).isEqualTo(UserState.SUSPENDED);
        assertThat(UserState.SUSPENDED.delete()).isEqualTo(UserState.DELETED);
    }
}
