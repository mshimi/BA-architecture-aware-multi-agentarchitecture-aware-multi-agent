package com.example.demo.currency.internal.infrastructure;

import com.example.demo.currency.CurrencyEvent;
import com.example.demo.currency.CurrencyQueries;
import com.example.demo.currency.CurrencyQueryInput;
import com.example.demo.currency.CurrencyView;
import com.example.demo.shared.infrastructure.CanonicalDigest;
import com.example.demo.shared.web.ResourceVersionSource;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The current version of the sales-currency list — reported as {@code X-Currency-Version} on every API response so a
 * client can cache the currency switcher's contents and refetch only when they actually change.
 *
 * <p><strong>Exchange rates do not move this.</strong> The public payload carries display fields only — code, symbol,
 * placement, fraction digits — so the nightly rate work leaves the fingerprint untouched even though it does publish
 * a {@link CurrencyEvent}. That falls out of fingerprinting what is served instead of reacting to the fact that
 * something changed: a recompute that finds identical bytes is a no-op, and clients are not woken for a change they
 * cannot see.
 */
@Component
class CurrencyVersionHolder implements ResourceVersionSource {

    static final String HEADER = "X-Currency-Version";

    private static final Logger log = LoggerFactory.getLogger(CurrencyVersionHolder.class);

    private final CurrencyQueries queries;
    private final Object lock = new Object();

    private volatile String version;

    CurrencyVersionHolder(CurrencyQueries queries) {
        this.queries = queries;
    }

    @Override
    public String headerName() {
        return HEADER;
    }

    @Override
    public String version() {
        return version;
    }

    @EventListener(ApplicationReadyEvent.class)
    void onReady() {
        recompute();
    }

    /** Register, activation, sales toggle, base change, rate update — the last two normally leave the value alone. */
    @ApplicationModuleListener
    void on(CurrencyEvent event) {
        recompute();
    }

    private void recompute() {
        synchronized (lock) {
            try {
                String recomputed = CanonicalDigest.of(payload());
                if (!recomputed.equals(version)) {
                    log.info("Currency version {} -> {}", version, recomputed);
                    version = recomputed;
                }
            } catch (RuntimeException e) {
                log.error("Could not recompute the currency version; keeping {}", version, e);
            }
        }
    }

    /**
     * Exactly the fields {@code CurrencyFrontendController.PublicCurrency} serves, in its order, from the same query
     * with the same {@code active AND sales} filter and the same sort — so this version moves when the response
     * moves, and not otherwise. Adding a field there means adding it here.
     */
    private List<List<Object>> payload() {
        return queries.getAllCurrencies(CurrencyQueryInput.builder().active(true).sales(true).build()).stream()
                .sorted(Comparator.comparing(view -> view.code().code()))
                .map(CurrencyVersionHolder::fields)
                .toList();
    }

    private static List<Object> fields(CurrencyView currency) {
        return Arrays.asList(currency.code().code(), currency.symbol(), currency.symbolPosition().name(),
                currency.fractionDigits());
    }
}
