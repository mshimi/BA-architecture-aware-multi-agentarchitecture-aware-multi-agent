package com.example.demo.content.internal.infrastructure;

import com.example.demo.content.ContentEvent;
import com.example.demo.content.FaqEvent;
import com.example.demo.content.internal.queries.FaqQueries;
import com.example.demo.content.internal.queries.PageContentQueries;
import com.example.demo.shared.infrastructure.CanonicalDigest;
import com.example.demo.shared.web.ResourceVersionSource;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The current version of everything the CMS serves — reported as {@code X-Content-Version} on every API response so a
 * client can render what it already has and refetch only when this moves.
 *
 * <p>Held in a field and recalculated only when content changes, because the read this versions is the most
 * expensive one in the module: {@link PageContentQueries#allPages()} walks every registered page. Computing a version
 * per request would make the hot path worse rather than letting clients skip it.
 *
 * <p><strong>Pages and FAQs share one version.</strong> A FAQ edit therefore also invalidates cached pages. That is
 * the right trade here — pages embed FAQs by reference through their FAQ section, both are cached by the same
 * clients, and {@code /api/public/pages} answers with every page at once, so a client refetches the whole set either
 * way. A separate FAQ header would add a third thing to compare and save nothing.
 */
@Component
class ContentVersionHolder implements ResourceVersionSource {

    /** Owned here rather than in a shared constants class, as the codebase does for its other custom headers. */
    static final String HEADER = "X-Content-Version";

    private static final Logger log = LoggerFactory.getLogger(ContentVersionHolder.class);

    private final PageContentQueries pages;
    private final FaqQueries faqs;

    /** Guards {@link #recompute()} so two overlapping changes cannot publish an older result last. */
    private final Object lock = new Object();

    private volatile String version;

    ContentVersionHolder(PageContentQueries pages, FaqQueries faqs) {
        this.pages = pages;
        this.faqs = faqs;
    }

    @Override
    public String headerName() {
        return HEADER;
    }

    @Override
    public String version() {
        return version;
    }

    /**
     * Seeds the version once the application is up.
     *
     * <p>Deliberately {@code ApplicationReadyEvent} and not {@code ApplicationRunner}, which is what the rest of this
     * package uses: {@code FaqSeeder} is an {@code ApplicationRunner} and fills an empty {@code faqs} table
     * <em>without</em> publishing a {@link FaqEvent}. Running as a peer would race it and could fingerprint a
     * database that is about to gain six FAQs, leaving a wrong version until the next unrelated content change.
     * Ready fires after every runner has finished.
     */
    @EventListener(ApplicationReadyEvent.class)
    void onReady() {
        recompute();
    }

    /** Any page save, image change or reset. {@code ResetPageContentUseCase} publishes this by hand after a delete. */
    @ApplicationModuleListener
    void on(ContentEvent event) {
        recompute();
    }

    /** FAQ added, deleted or activated — the FAQ table has no timestamp, so this event is the only signal there is. */
    @ApplicationModuleListener
    void on(FaqEvent event) {
        recompute();
    }

    /**
     * Reads the current content and fingerprints it.
     *
     * <p>The database read happens <em>inside</em> the lock, not before it. Two admin saves landing together then
     * serialize, and whichever recompute runs last necessarily reads the newer state — the ordering that makes the
     * published value correct. Reading first and locking only to assign would let a slow reader overwrite a fresher
     * result with a staler one.
     *
     * <p>Package-private rather than private so the module's test can drive it on the calling thread. Going in through
     * {@link #on(ContentEvent)} would not do: that method carries {@code @ApplicationModuleListener}, so the proxy
     * turns the call async and gives it a new transaction, which cannot see a test's uncommitted content.
     */
    void recompute() {
        synchronized (lock) {
            try {
                // An array of [pages, faqs]: the exact material behind /api/public/pages and the frontend FAQ list.
                // Key order needs no normalizing here — CanonicalDigest sorts object properties at every level.
                String recomputed = CanonicalDigest.of(List.of(pages.allPages(), faqs.activeFaqs()));
                if (!recomputed.equals(version)) {
                    log.info("Content version {} -> {}", version, recomputed);
                    version = recomputed;
                }
            } catch (RuntimeException e) {
                // Keep the previous value rather than clearing it: a stale version still lets clients serve from
                // cache, whereas dropping to null makes every client refetch on every request until this recovers.
                log.error("Could not recompute the content version; keeping {}", version, e);
            }
        }
    }
}
