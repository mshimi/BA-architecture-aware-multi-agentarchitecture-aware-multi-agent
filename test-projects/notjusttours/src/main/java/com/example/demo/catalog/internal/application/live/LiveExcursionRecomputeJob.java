package com.example.demo.catalog.internal.application.live;

import com.example.demo.catalog.internal.application.usecases.live.RecalculateUseCase;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.catalog.internal.queries.inputs.ExcursionSearch;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.markup.MarkupEvent;
import com.example.demo.shared.cron.CronJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The full-catalog sweep that recomputes the live (storefront) projection for every published excursion —
 * run daily as a safety net, and on every markup change.
 *
 * <p>The event-driven {@link com.example.demo.catalog.internal.application.listeners.live.LiveExcursionListener
 * LiveExcursionListener} keeps a row in step with catalog <em>changes</em>; the daily run catches the
 * <em>time-based</em> transitions those events can't emit — a departure crossing its release window, an offer
 * opening or expiring, or the cheapest rate falling in or out of the rolling rate window as the calendar
 * advances. Each excursion is recomputed through the very same {@link RecalculateUseCase} the listener uses, so
 * it publishes / refreshes the from-price / takes off sale idempotently; a failure on one excursion is logged
 * and the sweep continues.
 *
 * <p><strong>A markup change sweeps immediately</strong> (A8 — the resweep both javadocs promised and nothing
 * performed): every stored from-price is a sales figure, net dressed in the active markup, so a new or
 * deactivated markup row silently repriced the whole shop and the stored figures lied until the next 01:00.
 * The markup set changes rarely and affects everything, which is exactly the full-sweep case.
 *
 * <p>Only published excursions are swept — an unpublished one is taken off sale by its unpublish event, so it
 * has no LIVE row to keep fresh. The daily run is at <strong>01:00 Cairo time</strong>, triggered by the
 * {@code live-excursion-recompute} Cloud Scheduler cron.
 */
@Component
class LiveExcursionRecomputeJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(LiveExcursionRecomputeJob.class);

    /** Read the published excursions a page at a time so a large catalog never loads wholesale. */
    private static final int PAGE_SIZE = 200;

    private final ExcursionQueries excursions;
    private final RecalculateUseCase recalculate;

    LiveExcursionRecomputeJob(ExcursionQueries excursions, RecalculateUseCase recalculate) {
        this.excursions = excursions;
        this.recalculate = recalculate;
    }

    @Override
    public String name() {
        return "live-excursion-recompute";
    }

    /** Recompute the live projection for every published excursion — the daily 01:00 sweep. */
    @Override
    public void run() {
        recompute();
    }

    /**
     * The active markup set changed — every published from-price is stale at once, so sweep now rather
     * than at 01:00. Async in its own transaction ({@code @ApplicationModuleListener}), retried by the
     * event registry if the instance dies mid-sweep; the sweep is idempotent, so a retry just re-prices.
     */
    @ApplicationModuleListener
    void on(MarkupEvent.Changed event) {
        log.info("markup {} changed — resweeping the live projection", event.markupId());
        recompute();
    }

    private void recompute() {
        ExcursionSearch published = ExcursionSearch.builder().status(ExcursionStatus.PUBLISHED).build();
        int swept = 0;
        int failed = 0;
        int pageNumber = 0;
        Page<ExcursionRow> page;
        do {
            page = excursions.getPaginated(published, PageRequest.of(pageNumber, PAGE_SIZE));
            for (ExcursionRow row : page) {
                try {
                    recalculate.execute(new RecalculateUseCase.Command(row.id()));
                    swept++;
                } catch (RuntimeException e) {
                    failed++;
                    log.warn("live recompute failed for excursion {}", row.id(), e);
                }
            }
            pageNumber++;
        } while (page.hasNext());
        log.info("daily live-excursion recompute finished: {} recomputed, {} failed", swept, failed);
    }
}
