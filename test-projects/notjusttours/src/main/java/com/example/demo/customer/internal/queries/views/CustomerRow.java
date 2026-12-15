package com.example.demo.customer.internal.queries.views;

import com.example.demo.customer.internal.domain.profile.CommunicationPreferences;
import com.example.demo.customer.internal.domain.profile.ContactDetails;
import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.TravelPreferences;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.money.Currency;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A read row of a customer profile, projected straight from the {@code customer_profiles} table by the jOOQ read
 * repository — the whole row, so a read surface can render a customer without loading the aggregate.
 *
 * <p><strong>The embeddables are rebuilt, not flattened.</strong> The scalar columns arrive as scalars, but the
 * three value objects ({@link ContactDetails}, {@link CommunicationPreferences}, {@link TravelPreferences}) are
 * reconstructed from their columns rather than being carried as loose fields. That is the point of this row: the
 * questions an admin view asks — <em>is this customer reachable on WhatsApp, may this category be sent, which
 * channels would it go out on</em> — are already answered by methods on those value objects, and a row of loose
 * columns would force every mapper to re-implement them in a slightly different way.
 *
 * <p>Rebuilding also <strong>re-applies their invariants</strong>, which is a feature on a read path over rows
 * written across time: {@link CommunicationPreferences} forces booking updates on and silences any marketing
 * category whose consent is not standing, so a legacy row that predates those rules is normalised on the way out
 * instead of being rendered as a permission the agency would never actually act on.
 *
 * <p>The optimistic lock stays internal. Profile update time is separate from activity time.
 * {@code email}, {@code firstName} and {@code lastName} are the {@code customer}-module copies seeded
 * from registration — {@code iam} remains the source of truth for the account behind them.
 */
public record CustomerRow(

        /** The {@code iam} user id — a profile is 1:1 with an account, so this is both keys. */
        UUID userId,

        String email,
        String firstName,
        String lastName,

        /** How the account was created, or null on a profile that predates the field being recorded. */
        SignupSource signupSource,

        /** The phone and WhatsApp numbers. Never null — an empty profile reads as {@link ContactDetails#empty()}. */
        ContactDetails contact,

        /** What they agreed to receive and on which channels, with the class invariants re-applied. */
        CommunicationPreferences communications,

        /** The declared proficiencies and the free-text notes a supplier needs. */
        TravelPreferences travel,

        /** ISO 3166-1 alpha-2, or null. */
        String nationality,

        LocalDate birthdate,
        Language preferredLanguage,
        Currency preferredCurrency,

        /** When they were last seen, or null on a profile that never recorded any activity. */
        Instant lastActiveAt,

        /** When the profile was created — "customer since". */
        Instant createdAt,
        Instant updatedAt) {

    /**
     * "Ada Lovelace", or just "Ada" when there is no surname; null when no name was ever recorded.
     *
     * <p>Mirrors {@link CustomerProfile#displayName()} on purpose. The rule is one line and belongs wherever a
     * name is rendered — the alternative is a mapper joining names itself, which is how two surfaces end up
     * showing the same customer differently.
     */
    public String displayName() {
        if (firstName == null) {
            return lastName;
        }
        return lastName == null ? firstName : firstName + " " + lastName;
    }
}
