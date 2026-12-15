package com.example.demo.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.iam.IamEvent;
import com.example.demo.iam.Role;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import com.example.demo.shared.inputs.Email;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.Scenario;

/**
 * Verifies the {@code customer} module auto-provisions a {@link CustomerProfile} on registration (seeded
 * with the signup locale carried on {@link IamEvent.UserRegistered}) and keeps the preferred language /
 * currency in sync when an authenticated visitor changes them ({@link LocalePreferenceChanged}).
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
class CustomerRegistrationListenerTest {

    @Autowired CustomerProfileRepository profiles;
    @Autowired JdbcTemplate jdbc;

    @Test
    void createsProfileSeededWithSignupLocale(Scenario scenario) {
        UUID userId = UUID.randomUUID();
        Email email = new Email(userId + "@example.invalid");
        seedCustomer(userId, email, SignupSource.EMAIL);

        scenario.publish(new IamEvent.UserRegistered(userId, email, Role.CUSTOMER, true,
                        Language.GERMAN, "EUR"))
                .andWaitForStateChange(() -> profiles.findById(userId).orElse(null))
                .andVerify(profile -> {
                    assertThat(profile.userId()).isEqualTo(userId);
                    assertThat(profile.preferredLanguage()).isEqualTo(Language.GERMAN);
                    assertThat(profile.preferredCurrency()).isEqualTo(Currency.EUR);
                });
    }

    /**
     * The sign-in address moved in iam (the verified email-change flow) — the profile's copy follows via
     * {@code followAccountEmail}, bypassing nothing: the social-only guard on {@code changeEmail} protects
     * changes made HERE, and this change was made in iam.
     */
    @Test
    void theProfilesEmailCopyFollowsAnAccountEmailChange(Scenario scenario) {
        UUID userId = UUID.randomUUID();
        CustomerProfile profile = CustomerProfile.createFor(userId);
        profile.recordAccountDetails("old@example.com", "Ada", "Lovelace", SignupSource.EMAIL);
        profiles.save(profile);

        scenario.publish(new IamEvent.UserEmailChanged(userId, "old@example.com", "new@example.com"))
                .andWaitForStateChange(() -> profiles.findById(userId)
                        .filter(p -> "new@example.com".equals(p.email())).orElse(null))
                .andVerify(moved -> assertThat(moved.email()).isEqualTo("new@example.com"));
    }

    /**
     * Identity is copied from the event; IAM is consulted only to guard provisioning.
     */
    @Test
    void createsProfileSeededWithTheAccountsEmailNameAndSignupSource(Scenario scenario) {
        UUID userId = UUID.randomUUID();
        Email email = new Email(userId + "@example.invalid");
        seedCustomer(userId, email, SignupSource.EMAIL);

        scenario.publish(new IamEvent.UserRegistered(userId, email, "Ada", "Lovelace",
                        Role.CUSTOMER, true, Language.ENGLISH, "GBP", SignupSource.EMAIL))
                .andWaitForStateChange(() -> profiles.findById(userId).orElse(null))
                .andVerify(profile -> {
                    assertThat(profile.email()).isEqualTo(email.value());
                    assertThat(profile.firstName()).isEqualTo("Ada");
                    assertThat(profile.lastName()).isEqualTo("Lovelace");
                    assertThat(profile.displayName()).isEqualTo("Ada Lovelace");
                    assertThat(profile.signupSource()).isEqualTo(SignupSource.EMAIL);
                });
    }

    /**
     * A social signup is recorded as such — it is what tells a read surface that "reset your password" means
     * nothing for this customer, and the first thing support asks about a sign-in problem.
     */
    @Test
    void aSocialSignupRecordsWhichProviderItCameFrom(Scenario scenario) {
        UUID userId = UUID.randomUUID();
        Email email = new Email(userId + "@example.invalid");
        seedCustomer(userId, email, SignupSource.GOOGLE);

        scenario.publish(new IamEvent.UserRegistered(userId, email, "Greta", null,
                        Role.CUSTOMER, false, null, null, SignupSource.GOOGLE))
                .andWaitForStateChange(() -> profiles.findById(userId).orElse(null))
                .andVerify(profile -> {
                    assertThat(profile.signupSource()).isEqualTo(SignupSource.GOOGLE);
                    // a provider that hands back one name is normal — the surname stays null, not blank
                    assertThat(profile.lastName()).isNull();
                    assertThat(profile.displayName()).isEqualTo("Greta");
                });
    }

    /** Suppliers and admins get no customer profile at all, whatever the event carries. */
    @Test
    void aNonCustomerAccountGetsNoProfile(Scenario scenario) {
        UUID userId = UUID.randomUUID();

        scenario.publish(new IamEvent.UserRegistered(userId, new Email("boss@example.com"), "Boss", "Person",
                        Role.ADMIN, false, null, null, SignupSource.EMAIL))
                .andWaitForStateChange(() -> Boolean.TRUE)
                .andVerify(ignored -> assertThat(profiles.findById(userId)).isEmpty());
    }

    private void seedCustomer(UUID userId, Email email, SignupSource source) {
        jdbc.update("""
                insert into users
                    (id, email, first_name, failed_logins, role, signup_source, state, version)
                values (?, ?, 'Registration test', 0, 'CUSTOMER', ?, ?, 0)
                """, userId, email.value(), source.name(),
                source == SignupSource.EMAIL ? "PENDING_VERIFICATION" : "ACTIVE");
    }

    @Test
    void syncsLocaleWhenAnAuthenticatedUserChangesIt(Scenario scenario) {
        UUID userId = UUID.randomUUID();
        profiles.save(CustomerProfile.createFor(userId)); // an existing customer

        scenario.publish(new LocalePreferenceChanged(userId, Language.FRENCH, Currency.GBP))
                // return null while it has not happened yet — andWaitForStateChange polls until non-null.
                // Throwing here (requireNonNull) turned "the listener has not run yet" into a hard failure,
                // which only passed when the async handler happened to win the race against the first poll.
                .andWaitForStateChange(() -> profiles.findById(userId)
                        .map(CustomerProfile::preferredLanguage)
                        .filter(language -> language == Language.FRENCH)
                        .orElse(null))
                .andVerify(ignored -> {
                    CustomerProfile profile = profiles.findById(userId).orElseThrow();
                    assertThat(profile.preferredLanguage()).isEqualTo(Language.FRENCH);
                    assertThat(profile.preferredCurrency()).isEqualTo(Currency.GBP);
                });
    }
}
