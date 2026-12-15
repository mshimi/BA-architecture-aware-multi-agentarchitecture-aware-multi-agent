package com.example.demo.getyourguide.internal.domain.shared;

import com.example.demo.getyourguide.internal.domain.product.ExcursionMapping;
import com.example.demo.getyourguide.internal.domain.product.OptionConfiguration;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import java.util.UUID;

/** Immutable copy of the option configuration promised by a reservation. */
public record OptionSnapshot(
        UUID productId,
        UUID optionId,
        SupplierProductId supplierProductId,
        long configurationRevision,
        ExcursionMapping mapping,
        OptionConfiguration configuration) {
}

