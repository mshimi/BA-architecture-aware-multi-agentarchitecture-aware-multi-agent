package com.example.demo.customer.internal.domain.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;

/**
 * The record of a customer's permission to be marketed to: when they gave it, through which action, and — if
 * they have since changed their mind — when they took it back.
 *
 * <p><strong>Why this is not just a boolean.</strong> A flag says a customer is marketable <em>now</em>; it
 * cannot answer "on what basis were you emailing them last March?". When a customer complains or a regulator
 * asks, the timestamp and the {@link ConsentSource} are the answer, and neither can be reconstructed after the
 * fact. Withdrawal is kept rather than erased for the same reason — proving somebody was unsubscribed on time
 * needs the date they unsubscribed, not the absence of a row.
 *
 * <p>Immutable, like every value object here: {@link #givenAt} never moves once set for a consent that is still
 * standing, and re-consenting after a withdrawal starts a fresh record.
 */
@Embeddable
public record MarketingConsent(

        @Column(name = "marketing_consent_at")
        Instant givenAt,

        @Enumerated(EnumType.STRING)
        @Column(name = "marketing_consent_source")
        ConsentSource source,

        @Column(name = "marketing_consent_withdrawn_at")
        Instant withdrawnAt) {

    public MarketingConsent {
        if (givenAt == null && source != null) {
            throw new IllegalArgumentException("a consent source without a moment is not a consent record");
        }
        if (withdrawnAt != null && givenAt == null) {
            throw new IllegalArgumentException("cannot withdraw a consent that was never given");
        }
        if (withdrawnAt != null && withdrawnAt.isBefore(givenAt)) {
            throw new IllegalArgumentException("consent cannot be withdrawn before it was given");
        }
    }

    /** Nobody has ever agreed to anything — the posture every new profile starts in. */
    public static MarketingConsent none() {
        return new MarketingConsent(null, null, null);
    }

    /** The customer agreed, just now, through {@code source}. Replaces any earlier withdrawn record. */
    public static MarketingConsent givenVia(ConsentSource source) {
        if (source == null) {
            throw new IllegalArgumentException("a consent must record how it was given");
        }
        return new MarketingConsent(Instant.now(), source, null);
    }

    /** The customer took it back, just now. A record that was never given is returned unchanged. */
    public MarketingConsent withdrawn() {
        if (givenAt == null || withdrawnAt != null) {
            return this;
        }
        return new MarketingConsent(givenAt, source, Instant.now());
    }

    /** Whether marketing may be sent right now: consent was given and has not been taken back. */
    public boolean standing() {
        return givenAt != null && withdrawnAt == null;
    }

    /**
     * Whether this permission rests on real evidence of the customer's choice. A standing consent imported from
     * legacy data is honoured but flagged, so it can be re-confirmed rather than trusted forever.
     */
    public boolean verified() {
        return standing() && source != null && source.verified();
    }
}
