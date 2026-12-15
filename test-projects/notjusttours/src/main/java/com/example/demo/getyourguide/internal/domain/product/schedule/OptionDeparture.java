package com.example.demo.getyourguide.internal.domain.product.schedule;

import com.example.demo.getyourguide.internal.domain.product.pricing.CategoryRetailPrice;
import com.example.demo.getyourguide.internal.domain.shared.SelectedDeparture;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** Resolved read value for one dated option start, not an aggregate or an option identity. */
public record OptionDeparture(
        UUID optionId,
        long configurationRevision,
        SelectedDeparture occurrence,
        Duration cutoff,
        List<CategoryRetailPrice> retailPrices,
        int vacancies) {

    public OptionDeparture {
        retailPrices = List.copyOf(retailPrices);
    }
}

