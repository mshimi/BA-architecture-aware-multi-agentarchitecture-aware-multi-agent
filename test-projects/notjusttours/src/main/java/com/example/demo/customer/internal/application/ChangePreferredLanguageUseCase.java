package com.example.demo.customer.internal.application;

import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.customer.internal.external.LanguageGateway;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * A customer picks the language they want to be dealt with in.
 *
 * <p><strong>The language must be one the storefront currently offers.</strong> {@link Language} is a
 * compile-time enum of everything the platform can speak, but which of those are switched on for the web is
 * runtime state an admin owns. Accepting a switched-off language would leave the customer parked on one that
 * silently falls back to English in every email they receive — so an inactive language is refused outright and
 * the profile keeps whatever it had. Rejecting beats accepting-and-ignoring: the caller learns nothing changed.
 *
 * <p>The profile is created for every customer at registration, so a missing one means the id is not a
 * customer's — refused rather than provisioned here, which would let this endpoint mint profiles for arbitrary
 * ids.
 */
@UseCase
public class ChangePreferredLanguageUseCase {

    private final CustomerProfileRepository profiles;
    private final LanguageGateway languages;

    ChangePreferredLanguageUseCase(CustomerProfileRepository profiles, LanguageGateway languages) {
        this.profiles = profiles;
        this.languages = languages;
    }

    /**
     * @param customerId the profile to change — the authenticated customer, never a caller-supplied id.
     * @param language   the language to switch to; must be active for the web.
     * @throws IllegalArgumentException if the language is null, not offered on the web, or the customer has no
     *                                  profile. Mapped app-wide to {@code 400 INVALID_INPUT}.
     */
    @Transactional
    public void execute(UUID customerId, Language language) {
        if (!languages.activeForWeb(language)) {
            throw new IllegalArgumentException(
                    "language is not available on the storefront: " + (language == null ? "none given" : language));
        }
        CustomerProfile profile = profiles.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("No customer profile " + customerId));
        profile.preferLanguage(language);
        profiles.save(profile);
    }
}
