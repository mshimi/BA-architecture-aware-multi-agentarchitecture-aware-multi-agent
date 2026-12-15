package com.example.demo.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.iam.SignupSource;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.Collection;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * {@link CustomerEvent.NameChanged} and {@link CustomerEvent.EmailChanged}.
 *
 * <p>The rule worth pinning is that both fire on a <strong>real</strong> change only. A settings form that
 * resubmits unchanged values is not a rename, and consumers of these events do expensive, visible things —
 * reissuing a voucher, writing to a supplier's manifest, emailing "we have changed your address". Firing on
 * every save would make them untrustworthy and they would end up being ignored.
 *
 * <p>Pure domain: no Spring, no database. Events are read straight off the aggregate root.
 */
class CustomerProfileEventsTest {

    private static CustomerProfile profile(SignupSource source) {
        CustomerProfile profile = CustomerProfile.createFor(UUID.randomUUID());
        profile.recordAccountDetails("ada@example.com", "Ada", "Lovelace", source);
        return profile;
    }

    @SuppressWarnings("unchecked")
    private static Collection<Object> events(CustomerProfile profile) {
        try {
            Method m = AbstractAggregateRoot.class.getDeclaredMethod("domainEvents");
            m.setAccessible(true);
            return (Collection<Object>) m.invoke(profile);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static <T> long countOf(CustomerProfile profile, Class<T> type) {
        return events(profile).stream().filter(type::isInstance).count();
    }

    private static <T> T lastOf(CustomerProfile profile, Class<T> type) {
        return events(profile).stream().filter(type::isInstance).map(type::cast)
                .reduce((first, second) -> second).orElseThrow();
    }

    // ── NameChanged ─────────────────────────────────────────────────────────────────────────────────

    @Test
    void renamingRaisesNameChangedCarryingBothTheOldAndNewName() {
        CustomerProfile profile = profile(SignupSource.EMAIL);

        profile.updateIdentity("Mahmoud", "Ahmed", "EG", LocalDate.of(1990, 4, 2));

        CustomerEvent.NameChanged event = lastOf(profile, CustomerEvent.NameChanged.class);
        assertThat(event.previousFirstName()).isEqualTo("Ada");
        assertThat(event.previousLastName()).isEqualTo("Lovelace");
        assertThat(event.firstName()).isEqualTo("Mahmoud");
        assertThat(event.lastName()).isEqualTo("Ahmed");
        assertThat(event.displayName()).isEqualTo("Mahmoud Ahmed");
    }

    @Test
    void changingOnlyTheSurnameStillCounts() {
        CustomerProfile profile = profile(SignupSource.EMAIL);

        profile.updateIdentity("Ada", "Byron", null, null);

        assertThat(countOf(profile, CustomerEvent.NameChanged.class)).isEqualTo(1);
    }

    @Test
    void resubmittingTheSameNameRaisesNothing() {
        CustomerProfile profile = profile(SignupSource.EMAIL);

        // the rest of the block changes, but the name does not
        profile.updateIdentity("Ada", "Lovelace", "GB", LocalDate.of(1815, 12, 10));

        assertThat(countOf(profile, CustomerEvent.NameChanged.class)).isZero();
        assertThat(profile.nationality()).isEqualTo("GB"); // the edit still applied
    }

    @Test
    void aNameIsNeverHalfGiven() {
        CustomerProfile profile = profile(SignupSource.EMAIL);

        assertThatThrownBy(() -> profile.updateIdentity("Ada", "  ", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> profile.updateIdentity(null, "Lovelace", null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ── EmailChanged ────────────────────────────────────────────────────────────────────────────────

    @Test
    void aSocialAccountChangingItsAddressRaisesEmailChanged() {
        CustomerProfile profile = profile(SignupSource.GOOGLE);

        profile.changeEmail("new@example.com");

        CustomerEvent.EmailChanged event = lastOf(profile, CustomerEvent.EmailChanged.class);
        assertThat(event.previousEmail()).isEqualTo("ada@example.com");
        assertThat(event.email()).isEqualTo("new@example.com");
        assertThat(profile.email()).isEqualTo("new@example.com");
    }

    @Test
    void anEmailAccountIsRefusedAndNothingChanges() {
        CustomerProfile profile = profile(SignupSource.EMAIL);

        assertThatThrownBy(() -> profile.changeEmail("new@example.com"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(profile.email()).isEqualTo("ada@example.com");
        assertThat(countOf(profile, CustomerEvent.EmailChanged.class)).isZero();
        assertThat(profile.canChangeEmail()).isFalse();
    }

    @Test
    void resubmittingTheSameAddressRaisesNothing() {
        CustomerProfile profile = profile(SignupSource.GOOGLE);

        profile.changeEmail("ada@example.com");

        assertThat(countOf(profile, CustomerEvent.EmailChanged.class)).isZero();
    }

    /**
     * An account whose signup method was never recorded is refused too — we cannot prove it is not a password
     * account. The capability flag and the aggregate must agree, or a client ignoring the flag would get
     * further than one obeying it.
     */
    @Test
    void anUnknownSignupSourceCannotChangeItsAddressEither() {
        CustomerProfile profile = profile(null);

        assertThat(profile.canChangeEmail()).isFalse();
        assertThatThrownBy(() -> profile.changeEmail("new@example.com"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(profile.email()).isEqualTo("ada@example.com");
    }
}
