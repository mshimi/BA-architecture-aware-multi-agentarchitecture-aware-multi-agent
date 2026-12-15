package com.example.demo.favorites.internal.application;

import com.example.demo.security.GuestAuthenticated;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Merges a guest's liked excursions into their customer account when they sign in. Reacts to the
 * {@code security} module's {@link GuestAuthenticated} — runs asynchronously in its own transaction after the
 * sign-in commits, so the modules stay decoupled. Mirrors {@code booking}'s {@code CartMergeListener}.
 *
 * <p>Idempotent: {@link MergeGuestFavoritesUseCase} no-ops once the guest has no likes, so an event redelivery
 * is harmless.
 */
@Component
class FavoriteMergeListener {

    private final MergeGuestFavoritesUseCase mergeGuestFavorites;

    FavoriteMergeListener(MergeGuestFavoritesUseCase mergeGuestFavorites) {
        this.mergeGuestFavorites = mergeGuestFavorites;
    }

    @ApplicationModuleListener
    void on(GuestAuthenticated event) {
        mergeGuestFavorites.execute(new MergeGuestFavoritesUseCase.Command(event.guestId(), event.userId()));
    }
}
