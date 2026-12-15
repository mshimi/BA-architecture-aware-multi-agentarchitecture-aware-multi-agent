package com.example.demo.cart.internal.cart.domain;
import com.example.demo.cart.internal.shared.OwnerType;

import java.util.UUID;

public interface CartRepository {

    public Cart save(Cart cart);

    public Cart getByUserIdAndType(UUID userId, OwnerType type);

    /**
     * As {@link #getByUserIdAndType}, but locking the owner's active item rows for the transaction so concurrent
     * mutations of one cart serialize. Used by the paths that enforce cart rules against what is already there
     * (duplicate detection, the element/kind limits) — those are check-then-act and two simultaneous adds would
     * otherwise both pass. Read-only paths use the unlocked variant.
     */
    public Cart getByUserIdAndTypeForUpdate(UUID userId, OwnerType type);
}
