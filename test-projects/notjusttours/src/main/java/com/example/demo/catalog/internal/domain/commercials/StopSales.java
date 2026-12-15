package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSale;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Gathers all of an excursion's stop-sales — active and retired — for the commercials aggregate. Like the other
 * commercial entities, a stop-sale is kept rather than deleted: lifting one flips it to inactive (which re-opens
 * the departures it shut) via {@link StopSale#deactivate()}, so its record survives. Callers go through
 * {@link ExcursionCommercials} rather than reading stop-sales directly.
 */
final class StopSales {

    private final List<StopSale> sales;

    StopSales(List<StopSale> sales) {
        this.sales = new ArrayList<>(sales);
    }

    void add(StopSale sale) {
        sales.add(sale);
    }

    Optional<StopSale> find(UUID stopSaleId) {
        return sales.stream().filter(s -> s.id().equals(stopSaleId)).findFirst();
    }

    /**
     * Whether any <em>active</em> stop-sale shuts the given departure. The status check is the point (D3):
     * lifting a stop-sale flips it INACTIVE but keeps the row — without the filter a lifted stop-sale kept
     * shutting the very departures the lift was meant to reopen.
     */
    boolean covers(LocalDate date, LocalTime slot) {
        return sales.stream().anyMatch(s -> s.isActive() && s.covers(date, slot));
    }

    List<StopSale> all() {
        return List.copyOf(sales);
    }
}
