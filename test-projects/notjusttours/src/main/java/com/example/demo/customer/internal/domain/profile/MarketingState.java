package com.example.demo.customer.internal.domain.profile;

/**
 * A marketing consent reduced to the one question a screen or a filter actually asks: <em>where does this
 * customer stand right now?</em>
 *
 * <p>{@link MarketingConsent} is a record of events — a moment, a source, possibly a withdrawal — and reading it
 * means combining two nullable timestamps. Every caller that wanted "is this person subscribed" was doing that
 * combination itself, and each did it slightly differently: {@code givenAt != null} is not the same answer as
 * {@code standing()}, and the difference is exactly the customer who unsubscribed.
 *
 * <p>Three states, not a boolean, because <strong>never opted in</strong> and <strong>unsubscribed</strong> are
 * different facts about a person. The first is somebody nobody has asked yet; the second is somebody who said no.
 * A "re-engage lapsed subscribers" list wants the second and must not touch the first, and a boolean cannot tell
 * them apart.
 */
public enum MarketingState {

    /** Nobody ever captured a consent. Not a refusal — an unasked question. */
    NEVER_GIVEN("Never opted in"),

    /** Consent was given and has not been taken back: marketing may be sent. */
    GRANTED("Subscribed"),

    /** Consent was given and then withdrawn. They said no, and the date is kept as proof. */
    WITHDRAWN("Unsubscribed");

    private final String displayName;

    MarketingState(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** Whether marketing may be sent right now — the same answer as {@link MarketingConsent#standing()}. */
    public boolean marketable() {
        return this == GRANTED;
    }

    /** Where this consent record stands. A null or empty record reads as {@link #NEVER_GIVEN}. */
    public static MarketingState of(MarketingConsent consent) {
        if (consent == null || consent.givenAt() == null) {
            return NEVER_GIVEN;
        }
        return consent.withdrawnAt() == null ? GRANTED : WITHDRAWN;
    }
}
