package com.example.demo.transfers.internal.queries;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The storefront read API for live transfers. Serves a single leg of a journey: the bookable options from
 * {@code startArea} to {@code targetArea} that seat at least {@code pax} passengers and can be booked for the
 * requested {@code pickupAt} instant, cheapest-first. The pickup instant is checked (hour-precise) against each
 * option's release lead and horizon. An implementation lives under {@code internal/queries}.
 */
public interface TransferLiveQueries {

    List<TransferOptionView> search(UUID startArea, UUID targetArea, int pax, LocalDateTime pickupAt);
}
