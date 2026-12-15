package com.example.demo.favorites.internal.web;

import com.example.demo.favorites.internal.application.FavoriteExcursionUseCase;
import com.example.demo.favorites.internal.domain.LikerKind;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Excursion favourites ({@code /api/favorites}). A like is open to <strong>any</strong> storefront visitor:
 * it is not gated to a role — it falls through to the API chain's {@code authenticated()} rule, which every
 * visitor satisfies (a signed-out visitor still carries a guest token). The favourite is owned by the acting
 * principal — the token subject, which is a signed-in user's account id or a guest's guest id (both UUIDs) —
 * and records the visitor {@link LikerKind kind}. An excursion is addressed by its storefront {@code slug}
 * (stored directly, so no excursion lookup). Both endpoints are idempotent (liking twice / unliking what isn't
 * liked is a no-op) and return {@code 204 No Content}.
 *
 * <p>Identity comes from the framework {@link Jwt} (the token subject is the principal id; the
 * {@code authorities} claim carries the role) rather than the app's {@code @CurrentUser}/{@code UserRole},
 * which live in the {@code security} module — the module {@code favorites} already depends on for its cart-style
 * guest-merge, so this keeps the web edge free of an extra coupling.
 */
@RestController
@RequestMapping("/api/favorites")
class FavoriteExcursionController {

    private static final Logger log = LoggerFactory.getLogger(FavoriteExcursionController.class);

    private final FavoriteExcursionUseCase favorites;

    FavoriteExcursionController(FavoriteExcursionUseCase favorites) {
        this.favorites = favorites;
    }

    /**
     * Like the excursion at {@code slug} for the current visitor. Idempotent — including under a race.
     *
     * <p>Two simultaneous likes of the same slug (a double-click, or a like arriving while the guest merge runs)
     * both pass the use case's existence check; the {@code (user_id, excursion_id)} unique constraint then rejects
     * the loser. That is the constraint doing its job, not an error the caller can act on: the row exists and the
     * like event was published by the winner, so the loser gets the same 204 the plain already-liked path returns.
     */
    @PutMapping("/{slug}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void like(@AuthenticationPrincipal Jwt visitor, @PathVariable String slug) {
        try {
            favorites.like(principalId(visitor), kind(visitor), slug);
        } catch (DataIntegrityViolationException alreadyLikedConcurrently) {
            log.debug("Concurrent like of {} lost the insert race — already liked", slug);
        }
    }

    /** Unlike the excursion at {@code slug} for the current visitor. Idempotent. */
    @DeleteMapping("/{slug}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unlike(@AuthenticationPrincipal Jwt visitor, @PathVariable String slug) {
        favorites.unlike(principalId(visitor), slug);
    }

    /** The acting principal's id — the token subject (a user account id, or a guest id for a guest token). */
    private static UUID principalId(Jwt visitor) {
        return UUID.fromString(visitor.getSubject());
    }

    /** The visitor kind from the token's {@code authorities}; a guest (or anything else) resolves to {@code GUEST}. */
    private static LikerKind kind(Jwt visitor) {
        List<String> authorities = visitor.getClaimAsStringList("authorities");
        if (authorities != null) {
            if (authorities.contains("ROLE_ADMIN")) {
                return LikerKind.ADMIN;
            }
            if (authorities.contains("ROLE_SUPPLIER")) {
                return LikerKind.SUPPLIER;
            }
            if (authorities.contains("ROLE_CUSTOMER")) {
                return LikerKind.CUSTOMER;
            }
        }
        return LikerKind.GUEST;
    }
}
