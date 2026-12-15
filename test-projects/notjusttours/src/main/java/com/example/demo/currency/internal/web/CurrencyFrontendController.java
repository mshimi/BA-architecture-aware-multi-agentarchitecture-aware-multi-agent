package com.example.demo.currency.internal.web;

import com.example.demo.currency.CurrencyQueries;
import com.example.demo.currency.CurrencyQueryInput;
import com.example.demo.currency.CurrencyView;
import java.util.Comparator;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read API for the currencies a customer may be charged in — active AND sales-enabled, ordered by code, for the
 * currency switcher. Descriptive fields are derived from the {@code Currency} enum.
 *
 * <p><strong>Served at two paths, deliberately.</strong>
 *
 * <ul>
 *   <li>{@code /api/frontend/currencies} — the original, unchanged. Reachable only by the frontend SSR (via the
 *       shared frontend key) or an admin, per {@code FrontendApiRules}. The Next frontend caches it and revalidates
 *       on a webhook (see the currency cache-revalidation listener).</li>
 *   <li>{@code /api/public/currencies} — the same answer, open, for clients that cannot hold the shared key. The
 *       mobile app is the reason: Expo inlines {@code EXPO_PUBLIC_*} configuration into the app bundle in plain
 *       text, so shipping the frontend key to a phone would publish it.</li>
 * </ul>
 *
 * <p>One handler rather than two because the response is already a public projection: {@link PublicCurrency} carries
 * display fields only — code, symbol, placement, fraction digits — and no rate, margin or internal flag. Nothing
 * here is withheld from an anonymous caller, which is what makes the second path safe.
 */
@RestController
@RequestMapping({"/api/frontend/currencies", "/api/public/currencies"})
class CurrencyFrontendController {

    private final CurrencyQueries queries;

    CurrencyFrontendController(CurrencyQueries queries) {
        this.queries = queries;
    }

    @GetMapping
    List<PublicCurrency> salesCurrencies() {
        // active AND sales — the same definition of "sellable" the SelectedCurrency resolver applies.
        // Filtering on sales alone would list a deactivated-but-sales currency the resolver then
        // refuses, giving the customer a dead option that silently snaps back to the default.
        return queries.getAllCurrencies(CurrencyQueryInput.builder().active(true).sales(true).build()).stream()
                .sorted(Comparator.comparing(view -> view.code().code()))
                .map(CurrencyFrontendController::toPublic)
                .toList();
    }

    private static PublicCurrency toPublic(CurrencyView currency) {
        return new PublicCurrency(currency.code().code(), currency.symbol(),
                currency.symbolPosition().name(), currency.fractionDigits());
    }

    record PublicCurrency(String code, String symbol, String symbolPosition, int fractionDigits) {
    }
}
