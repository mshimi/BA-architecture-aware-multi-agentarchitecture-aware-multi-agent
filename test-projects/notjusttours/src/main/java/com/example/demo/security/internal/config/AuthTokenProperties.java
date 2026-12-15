package com.example.demo.security.internal.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The session's lifetimes, in one place ({@code app.auth.*}). Before this, the 1h access-token TTL was written
 * three times — the JWT's {@code exp}, the cookie's {@code Max-Age} and the dev-injection filter's cookie — kept
 * aligned by a "keep them in sync" comment. Drifting them fails silently and asymmetrically: a cookie outliving
 * its token means 401s mid-session, a token outliving its cookie means sessions shorter than intended (A6).
 *
 * @param tokenTtl       how long a minted access token is valid. Also the cookie's {@code Max-Age}.
 * @param sessionMax     the ceiling on renewal: {@code SlidingSessionFilter} re-mints a token that is more than
 *                       half-spent, but never past this long after the session began, so a session cannot be kept
 *                       alive forever without re-authenticating. {@code PT0S} disables renewal entirely and
 *                       restores the old hard stop at {@code tokenTtl}.
 * @param guestCookieTtl the guest cookie's {@code Max-Age}. The guest <em>token</em> deliberately has no
 *                       {@code exp} (losing it means losing the visitor's cart, and it carries only
 *                       {@code ROLE_GUEST}); 400 days is where browsers clamp cookie lifetimes anyway, and each
 *                       {@code POST /api/auth/guest} slides it forward.
 * @param csrfExemptGuestBootstrap the LEGACY escape hatch (T03, closed 2026-09-06): {@code true} restores the
 *                       blanket CSRF exemption on {@code POST /api/auth/guest}, under which a cross-site form
 *                       POST can force-overwrite a visitor's {@code access_token} cookie with a fresh guest one
 *                       (F5). {@code false} — the default — narrows the exemption to callers presenting the
 *                       frontend key ({@code X-Frontend-Key} = {@code app.frontend.revalidate-secret}): the
 *                       proxy's server-side first-visit mint, which cannot echo a cookie it was never given.
 *                       Browser re-mints carry the ordinary double-submit pair and need no exemption.
 *                       {@code /api/auth/logout} is protected either way.
 */
@ConfigurationProperties("app.auth")
public record AuthTokenProperties(
        @DefaultValue("1h") Duration tokenTtl,
        @DefaultValue("12h") Duration sessionMax,
        @DefaultValue("400d") Duration guestCookieTtl,
        @DefaultValue("false") boolean csrfExemptGuestBootstrap) {

    public AuthTokenProperties {
        if (tokenTtl == null || tokenTtl.isZero() || tokenTtl.isNegative()) {
            throw new IllegalArgumentException("app.auth.token-ttl must be a positive duration");
        }
        if (sessionMax == null || sessionMax.isNegative()) {
            throw new IllegalArgumentException("app.auth.session-max must not be negative");
        }
        if (guestCookieTtl == null || guestCookieTtl.isNegative()) {
            throw new IllegalArgumentException("app.auth.guest-cookie-ttl must not be negative");
        }
    }

    /** Whether sliding renewal is on at all — {@code app.auth.session-max=PT0S} turns it off. */
    public boolean renewalEnabled() {
        return !sessionMax.isZero();
    }
}
