package com.example.demo.customer;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.language.Language;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Read API for the {@code customer} module. Exposes a customer's saved locale preferences (so the storefront can
 * seed a returning signed-in visitor's language / currency) and the persisted personal data used to pre-fill
 * booking fields at add-to-cart time. An implementation lives under {@code internal/queries}. (Liked excursions
 * live in the {@code favorites} module's {@code FavoriteQueries}.)
 */
public interface CustomerQueries {

    /** The customer's saved language / currency preferences, or empty if they have no profile yet. */
    Optional<LocalePreferences> localePreferences(UUID userId);

    /**
     * The customer's saved profile data usable to pre-fill booking fields (phone, nationality, birthdate), or empty
     * when they have no profile yet. Identity data (name / email) is not here — it lives on the {@code iam} account
     * and is read from the authenticated principal. Every field may be {@code null} (not provided).
     */
    Optional<PrefillProfile> prefillProfile(UUID userId);

    /**
     * What this customer agreed to receive — the permission check anything about to message them should make
     * first. Empty when they have no profile yet, which callers must read as <strong>send nothing but booking
     * updates</strong>: a missing profile is an unanswered question, not a yes.
     */
    Optional<CommunicationConsent> communicationConsent(UUID userId);

    /** A customer's persisted locale choice; either field may be {@code null} (not chosen). */
    record LocalePreferences(Language preferredLanguage, Currency preferredCurrency) {
    }

    /** A customer's persisted personal data for booking-field pre-fill; any field may be {@code null}. */
    record PrefillProfile(String phone, String nationality, LocalDate birthdate) {
    }

    /**
     * A customer's standing permission to be messaged: which categories they allow, and which channels beyond
     * email they opted into. Email needs no flag — every account has an address and transactional mail rides it.
     *
     * @param categories     the categories currently allowed; marketing ones only appear here when a
     *                       marketing consent is standing.
     * @param channels       the channels an automated send may use, <strong>in the customer's own order</strong>
     *                       — try the first, fall back to the next. Always contains {@code EMAIL} and never
     *                       {@code PHONE} (only a person can use that one).
     * @param whatsappNumber the number to message on WhatsApp (their phone unless they gave a separate one);
     *                       {@code null} when they have none, in which case WhatsApp cannot be acted on however
     *                       the customer ranked it.
     */
    record CommunicationConsent(Set<MessageCategory> categories, List<ContactChannel> channels,
            String whatsappNumber) {

        public CommunicationConsent {
            categories = categories == null ? Set.of() : Set.copyOf(categories);
            channels = channels == null ? List.of() : List.copyOf(channels);
        }

        /** Whether this message may be sent at all. */
        public boolean allows(MessageCategory category) {
            return categories.contains(category);
        }

        /** Whether it may go out on this channel — the category is allowed and the channel is in the list. */
        public boolean allowsOn(MessageCategory category, ContactChannel channel) {
            return allows(category) && channels.contains(channel);
        }

        /** Whether it may go out over WhatsApp specifically — allowed, ranked, and a number to send to. */
        public boolean allowsWhatsapp(MessageCategory category) {
            return whatsappNumber != null && allowsOn(category, ContactChannel.WHATSAPP);
        }

        /**
         * The first channel to try for this message, or empty when the category is not allowed at all. Callers
         * that do not care about ranking can use {@link #allows} instead.
         */
        public java.util.Optional<ContactChannel> firstChannelFor(MessageCategory category) {
            return allows(category) ? channels.stream().findFirst() : java.util.Optional.empty();
        }
    }
}
