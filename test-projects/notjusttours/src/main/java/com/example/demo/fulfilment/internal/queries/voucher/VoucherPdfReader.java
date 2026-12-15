package com.example.demo.fulfilment.internal.queries.voucher;

import com.example.demo.fulfilment.BookingVoucherDocuments;
import com.example.demo.fulfilment.internal.external.ContentGateway;
import com.example.demo.fulfilment.internal.external.CustomerGateway;
import com.example.demo.fulfilment.internal.queries.customer.BookingView;
import com.example.demo.fulfilment.internal.queries.customer.CustomerBookingReader;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.Queries;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serves {@link BookingVoucherDocuments}: read the booking, resolve the language, render, cache.
 *
 * <p><strong>The cache key is a fingerprint, not a clock.</strong> The document is a pure function of the booking
 * view, the language and the company's details, so the key mixes the view's own {@code hashCode} in — every leaf
 * of {@code BookingView} is a record or a value with real equality. A pickup time announced, an answer amended, a
 * ride cancelled: all change the view, so all change the key. There is therefore <em>no staleness window at
 * all</em>, which a time-to-live could not promise. The entry is only ever a saved render of state that still
 * holds.
 *
 * <p>({@code Enum.hashCode} is identity-based, so the fingerprint is stable within a JVM run but not across
 * restarts. That is exactly right for an in-process cache, which dies with the JVM anyway — but it must never be
 * persisted or handed out as a long-lived validator.)
 *
 * <p><strong>Renders are rationed.</strong> This runs on a single instance with one vCPU serving up to eighty
 * concurrent requests. One render is cheap; twenty at once is an OOM-kill and a cold start for everyone. Two
 * permits is the honest ceiling, and a caller that cannot get one within five seconds is refused rather than
 * queued behind a queue.
 */
@Queries("fulfilmentVoucherPdfReader")
public class VoucherPdfReader implements BookingVoucherDocuments {

    private static final Logger log = LoggerFactory.getLogger(VoucherPdfReader.class);

    /** Concurrent renders. Deliberately small — see the class note. */
    private static final int RENDER_PERMITS = 2;
    private static final Duration PERMIT_WAIT = Duration.ofSeconds(5);

    private final CustomerBookingReader bookings;
    private final VoucherModelMapper mapper;
    private final VoucherRenderer renderer;
    private final ContentGateway content;
    private final CustomerGateway customers;
    private final Clock clock;

    private final Semaphore permits = new Semaphore(RENDER_PERMITS);
    private final Cache<String, byte[]> rendered = Caffeine.newBuilder()
            // Weighted, not counted: these are ~40 KB documents and a plain maximumSize would be a heap budget
            // nobody wrote down.
            .maximumWeight(8L * 1024 * 1024)
            .weigher((String key, byte[] pdf) -> pdf.length)
            .expireAfterWrite(Duration.ofMinutes(30))
            .build();

    VoucherPdfReader(CustomerBookingReader bookings, VoucherModelMapper mapper, VoucherRenderer renderer,
            ContentGateway content, CustomerGateway customers, Clock clock) {
        this.bookings = bookings;
        this.mapper = mapper;
        this.renderer = renderer;
        this.content = content;
        this.customers = customers;
        this.clock = clock;
    }

    @Override
    public Optional<Rendered> render(String reference, UUID ownerId, Language language) {
        Optional<BookingView> found = bookings.find(reference, ownerId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        BookingView booking = found.get();
        Language resolved = language != null ? language
                : customers.preferredLanguage(ownerId).orElse(Language.ENGLISH);

        ContentGateway.CompanyDetails company = content.companyDetails();
        String key = reference + '|' + resolved.name() + '|'
                + Integer.toHexString(booking.hashCode()) + '|' + Integer.toHexString(company.hashCode());

        byte[] pdf = rendered.getIfPresent(key);
        if (pdf == null) {
            pdf = renderUnderPermit(booking, resolved, company);
            rendered.put(key, pdf);
        }
        return Optional.of(new Rendered(pdf, filename(booking)));
    }

    private byte[] renderUnderPermit(BookingView booking, Language language,
            ContentGateway.CompanyDetails company) {
        boolean acquired;
        try {
            acquired = permits.tryAcquire(PERMIT_WAIT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new VoucherOverloaded();
        }
        if (!acquired) {
            log.warn("voucher: no render permit within {}s for {} — refusing rather than queueing",
                    PERMIT_WAIT.toSeconds(), booking.reference());
            throw new VoucherOverloaded();
        }
        try {
            return renderer.render(mapper.toDocument(booking, language, company, clock.instant()));
        } finally {
            permits.release();
        }
    }

    /** A cancelled booking's file says so in its name, so a saved copy is not mistaken for a live pass. */
    private static String filename(BookingView booking) {
        String suffix = booking.status() == BookingView.Status.CANCELLED ? "-cancelled" : "";
        return "voucher-" + booking.reference() + suffix + ".pdf";
    }

    /** Too many renders at once. The web layer maps this to 503 with a Retry-After. */
    public static final class VoucherOverloaded extends RuntimeException {
        public VoucherOverloaded() {
            super("voucher: too many concurrent renders");
        }
    }
}
