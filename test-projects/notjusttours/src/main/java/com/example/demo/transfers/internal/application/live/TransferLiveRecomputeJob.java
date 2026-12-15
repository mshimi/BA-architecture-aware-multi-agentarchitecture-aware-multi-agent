package com.example.demo.transfers.internal.application.live;

import com.example.demo.shared.cron.CronJob;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Daily safety-net sweep that reconciles the {@code transfer_lives} projection with the authoritative transfers
 * state. The event-driven listeners keep rows in step with <em>changes</em>; this job catches drift — an event
 * that was never delivered, or a live row whose source quietly became unsellable.
 *
 * <p>It recomputes the union of <strong>every active trip</strong> (so sellable trips are live and fresh) and
 * <strong>every trip that currently has a live row</strong> (so a row whose source is no longer sellable is taken
 * off sale). Each trip goes through the same idempotent {@link TransferLiveRecompute#recompute}; a failure on one
 * is logged and the sweep continues. Runs at <strong>01:30 Cairo time</strong> (offset from the excursion
 * sweep), triggered by the {@code transfer-live-recompute} Cloud Scheduler cron.
 */
@Component
class TransferLiveRecomputeJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(TransferLiveRecomputeJob.class);

    private static final String REASON = "daily-sweep";

    private final TripLiveSourceRepository trips;
    private final TransferLiveSweepRepository liveRows;
    private final TransferLiveRecompute recompute;

    TransferLiveRecomputeJob(TripLiveSourceRepository trips, TransferLiveSweepRepository liveRows,
            TransferLiveRecompute recompute) {
        this.trips = trips;
        this.liveRows = liveRows;
        this.recompute = recompute;
    }

    @Override
    public String name() {
        return "transfer-live-recompute";
    }

    @Override
    public void run() {
        Set<UUID> tripIds = new LinkedHashSet<>(trips.allActiveTripIds());
        tripIds.addAll(liveRows.liveTripIds());

        int swept = 0;
        int failed = 0;
        for (UUID tripId : tripIds) {
            try {
                recompute.recompute(tripId, REASON);
                swept++;
            } catch (RuntimeException e) {
                failed++;
                log.warn("live-transfer recompute failed for trip {}", tripId, e);
            }
        }
        log.info("daily live-transfer recompute finished: {} recomputed, {} failed", swept, failed);
    }
}
