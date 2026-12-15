package com.example.demo.security.internal.web;

import com.example.demo.security.GuestAuthenticated;
import com.example.demo.security.TokenService;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publishes {@link GuestAuthenticated} when a visitor who carried a guest token signs in, so the
 * {@code booking} module can merge their cart. The guest id is read from the <em>verified</em> guest token
 * (the incoming {@code access_token} cookie) — never a client-supplied raw id — so the pairing is trusted.
 *
 * <p>Runs in its own transaction: {@code @ApplicationModuleListener} delivers {@code AFTER_COMMIT}, so the
 * event must be published inside a transaction to be registered and delivered.
 */
@Component
class GuestSignInPublisher {

    private final TokenService tokenService;
    private final ApplicationEventPublisher events;

    GuestSignInPublisher(TokenService tokenService, ApplicationEventPublisher events) {
        this.tokenService = tokenService;
        this.events = events;
    }

    /** If {@code currentToken} is a valid guest token, announce that its guest just became {@code userId}. */
    @Transactional
    public void onSignIn(String currentToken, UUID userId) {
        tokenService.readGuestId(currentToken)
                .ifPresent(guestId -> events.publishEvent(new GuestAuthenticated(guestId, userId)));
    }
}
