package com.example.demo.customer.internal.domain.profile;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.MessageCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What a customer agreed to receive, and how. A value object owned by {@link CustomerProfile}.
 *
 * <p>Two independent questions, answered separately because customers answer them separately:
 * <ul>
 *   <li><strong>Which messages</strong> — one switch per {@link MessageCategory}. "Remind me about my trip but
 *       stop advertising to me" is an ordinary request and needs no more than this.</li>
 *   <li><strong>On which channel</strong> — email is the baseline every customer has (no account exists without
 *       one) and is never switched off wholesale; SMS, WhatsApp and push are each opt-in on top. A message goes
 *       out only where the category <em>and</em> the channel are both allowed.</li>
 * </ul>
 *
 * <p><strong>{@link MessageCategory#BOOKING_UPDATES} cannot be switched off.</strong> "Your trip tomorrow is
 * cancelled" is not something a customer can unsubscribe from — it is the agency performing the contract they
 * paid for, and withholding it would be the failure. The constructor forces it on rather than trusting callers.
 *
 * <p><strong>Marketing categories cannot be on without a standing {@link MarketingConsent}.</strong> The
 * constructor switches them off when consent is missing or withdrawn, so the flags can never claim a permission
 * the consent record does not support — the flags are what a send path checks, and they must not be able to
 * disagree with the proof. Withdrawing consent therefore silences promotions in one move.
 */
@Embeddable
public record CommunicationPreferences(

        // ── which messages ───────────────────────────────────────────────────────────────────────────
        /** Always true — see the class note. Kept as a field so reads do not have to special-case it. */
        @Column(name = "comm_booking_updates")
        boolean bookingUpdates,

        @Column(name = "comm_trip_reminders")
        boolean tripReminders,

        /** The post-trip "how was it?" follow-up. */
        @Column(name = "comm_review_requests")
        boolean reviewRequests,

        /** Offers and discounts. Requires marketing consent. */
        @Column(name = "comm_promotions")
        boolean promotions,

        /** The destination round-up. Requires marketing consent. */
        @Column(name = "comm_newsletter")
        boolean newsletter,

        /** "You left something in your cart." Requires marketing consent. */
        @Column(name = "comm_abandoned_cart")
        boolean abandonedCart,

        // ── how to reach them, in their own order ────────────────────────────────────────────────────
        /**
         * The channels the customer allows, ranked. Membership is the opt-in ("you may use WhatsApp"); the
         * order is the preference ("use WhatsApp first"). One list answers both questions, so the two can
         * never contradict each other the way a separate preferred-channel field could.
         *
         * <p>{@code EMAIL} is always present — every account has an address and transactional mail rides it —
         * and the constructor puts it back if a caller drops it. Duplicates are collapsed, first position
         * winning, so re-ranking is idempotent.
         */
        @Convert(converter = ContactChannelsConverter.class)
        @Column(name = "comm_channels")
        List<ContactChannel> channels,

        // ── the proof behind the marketing switches ──────────────────────────────────────────────────
        @Embedded
        MarketingConsent marketingConsent) {

    public CommunicationPreferences {
        channels = ranked(channels);
        marketingConsent = marketingConsent == null ? MarketingConsent.none() : marketingConsent;
        bookingUpdates = true;
        boolean mayMarket = marketingConsent.standing();
        promotions = promotions && mayMarket;
        newsletter = newsletter && mayMarket;
        abandonedCart = abandonedCart && mayMarket;
    }

    /**
     * The posture for a new profile: everything about their own trips on, nothing selling to them, email only.
     * Marketing stays off until they say otherwise — an opt-out default would make every new account a consent
     * we cannot evidence.
     */
    public static CommunicationPreferences defaults() {
        return new CommunicationPreferences(true, true, true, false, false, false,
                List.of(ContactChannel.EMAIL), MarketingConsent.none());
    }

    /**
     * The stored list, normalised: duplicates collapsed with the first position winning, and {@code EMAIL}
     * guaranteed present. A caller that hands over an empty or null list gets email-only rather than a
     * customer nothing can reach.
     */
    private static List<ContactChannel> ranked(List<ContactChannel> requested) {
        LinkedHashSet<ContactChannel> ordered = new LinkedHashSet<>();
        if (requested != null) {
            requested.stream().filter(java.util.Objects::nonNull).forEach(ordered::add);
        }
        ordered.add(ContactChannel.EMAIL);
        return List.copyOf(ordered);
    }

    /**
     * The channel to try first — the head of the list. Never null: {@code EMAIL} is always in there, so there
     * is always something to fall back to.
     */
    public ContactChannel preferredChannel() {
        return channels.get(0);
    }

    /** Whether the customer allows this channel at all, wherever it sits in the ranking. */
    public boolean allowsChannel(ContactChannel channel) {
        return channels.contains(channel);
    }

    /**
     * The channels an automated send may actually use, in the customer's order — the ranking minus
     * {@link ContactChannel#PHONE}, which only a person can use. This is what a sender should walk.
     */
    public List<ContactChannel> dispatchableChannels() {
        return channels.stream().filter(ContactChannel::dispatchable).toList();
    }

    /**
     * Whether this category may be sent at all — the switch is on and, for a marketing category, the consent
     * behind it is standing.
     */
    public boolean allows(MessageCategory category) {
        return switch (category) {
            case BOOKING_UPDATES -> true;
            case TRIP_REMINDERS -> tripReminders;
            case REVIEW_REQUESTS -> reviewRequests;
            case PROMOTIONS -> promotions;
            case NEWSLETTER -> newsletter;
            case ABANDONED_CART -> abandonedCart;
        };
    }

    /**
     * Whether this category may be sent <em>on this channel</em> — both gates open.
     *
     * <p>{@link ContactChannel#PHONE} is never allowed here: a phone call is a person deciding to ring someone,
     * not a message this system dispatches. It stays meaningful as a {@code preferredChannel} — it tells an
     * agent how the customer would rather be reached — but nothing automated may act on it.
     */
    public boolean allowsOn(MessageCategory category, ContactChannel channel) {
        if (!allows(category)) {
            return false;
        }
        return channel.dispatchable() && channels.contains(channel);
    }

    /** Every category currently allowed — the shape a read surface or the notification module wants. */
    public Set<MessageCategory> allowedCategories() {
        EnumSet<MessageCategory> allowed = EnumSet.noneOf(MessageCategory.class);
        for (MessageCategory category : MessageCategory.values()) {
            if (allows(category)) {
                allowed.add(category);
            }
        }
        return allowed;
    }

    /**
     * These preferences with marketing consent recorded as given via {@code source}. The marketing switches are
     * <strong>not</strong> turned on by this: agreeing to be marketed to is permission, not a subscription to
     * everything at once. The customer (or the form that captured the consent) chooses the categories.
     */
    public CommunicationPreferences withMarketingConsent(ConsentSource source) {
        return new CommunicationPreferences(bookingUpdates, tripReminders, reviewRequests,
                promotions, newsletter, abandonedCart, channels, MarketingConsent.givenVia(source));
    }

    /**
     * These preferences with marketing consent withdrawn — which silences every marketing category through the
     * constructor's invariant, so an unsubscribe is one call and cannot half-apply.
     */
    public CommunicationPreferences withMarketingConsentWithdrawn() {
        return new CommunicationPreferences(bookingUpdates, tripReminders, reviewRequests,
                promotions, newsletter, abandonedCart, channels, marketingConsent.withdrawn());
    }
}
