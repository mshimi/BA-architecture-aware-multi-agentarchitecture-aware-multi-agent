package com.example.demo.cart.internal.cart.application;

import com.example.demo.cart.internal.cart.domain.TransferBookingFieldsConfig;
import com.example.demo.cart.internal.cart.domain.TransferBookingFieldsConfigRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read + replace the global {@link TransferBookingFieldsConfig} — the admin-managed general booking fields applied to
 * every transfer. Replacing writes a new active row (the newest row wins), so the change takes effect for transfers
 * added afterwards; already-frozen cart items and bookings keep their own snapshot.
 */
@UseCase
public class TransferBookingFieldsConfigUseCase {

    private final TransferBookingFieldsConfigRepository configs;

    TransferBookingFieldsConfigUseCase(TransferBookingFieldsConfigRepository configs) {
        this.configs = configs;
    }

    /** The currently active config (the newest stored row, or the built-in empty default). */
    @Transactional(readOnly = true)
    public TransferBookingFieldsConfig active() {
        return configs.findActiveOrDefault();
    }

    /** Replace the global set with {@code assignments} (order + required as given); returns the new active config. */
    @Transactional
    public TransferBookingFieldsConfig replace(List<TransferBookingFieldsConfig.Assignment> assignments) {
        return configs.save(TransferBookingFieldsConfig.of(assignments));
    }
}
