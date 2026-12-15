package com.example.demo.security.internal.web;

import java.util.List;

/**
 * The session payload returned to the client after login / signup / OAuth and from {@code GET /api/me} —
 * everything the frontend needs to render the user and pick a portal, in one response (the JWT itself
 * rides along as an {@code HttpOnly} cookie, never in this body).
 *
 * @param role            one of {@code GUEST}, {@code CUSTOMER}, {@code SUPPLIER}, {@code ADMIN}
 * @param user            identity for a signed-in user; {@code null} for a guest
 * @param permissions     granted permission codes (admins/suppliers); empty otherwise
 * @param preferences     saved locale preferences; {@code null} for a guest or a user with no profile yet
 * @param guestId         the guest id for a {@code GUEST}; {@code null} otherwise
 * @param newlyRegistered {@code true} only on a fresh registration (lets the client branch to onboarding)
 * @param verificationRequired {@code true} when the account exists but must confirm its email before it can
 *                             sign in — <strong>no session cookie was set</strong>, so the client should send
 *                             the user to a "check your inbox" screen rather than into the app
 */
public record SessionResponse(
        String role,
        UserInfo user,
        List<String> permissions,
        Preferences preferences,
        String guestId,
        boolean newlyRegistered,
        boolean verificationRequired) {

    /** The everyday case: a real session was established. */
    public SessionResponse(String role, UserInfo user, List<String> permissions, Preferences preferences,
            String guestId, boolean newlyRegistered) {
        this(role, user, permissions, preferences, guestId, newlyRegistered, false);
    }

    public record UserInfo(String id, String displayName, String email) {
    }

    public record Preferences(String language, String currency) {
    }
}
