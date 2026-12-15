package com.example.demo.cart.internal.cart.application;

import com.example.demo.cart.internal.cart.application.MergeGuestCartUseCase;
import com.example.demo.security.GuestAuthenticated;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Merges a guest's cart into their customer account when they sign in. Reacts to the {@code security}
 * module's {@link GuestAuthenticated} — runs asynchronously in its own transaction after the sign-in
 * commits, so the modules stay decoupled. Mirrors {@code customer}'s {@code CustomerRegistrationListener}.
 *
 * <p>Idempotent: {@link MergeGuestCartUseCase} no-ops once the guest cart is gone, so an event redelivery is
 * harmless.
 */
@Component
class CartMergeListener {

    private final MergeGuestCartUseCase mergeGuestCart;

    CartMergeListener(MergeGuestCartUseCase mergeGuestCart) {
        this.mergeGuestCart = mergeGuestCart;
    }

    @ApplicationModuleListener
    void on(GuestAuthenticated event) {
        mergeGuestCart.execute(new MergeGuestCartUseCase.Command(event.guestId(), event.userId()));
    }
}
