package com.example.demo.transfers.internal.web.storefront;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.web.SelectedCurrency;
import com.example.demo.transfers.internal.application.quote.TransferQuote;
import com.example.demo.transfers.internal.application.quote.TransferQuoteService;
import com.example.demo.transfers.internal.web.storefront.inputs.TransferSearchInputs.SearchRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public storefront API for transfers ({@code /api/public/transfers}; unauthenticated — under the
 * {@code /api/public/**} permit-all rule). One endpoint for now: search the available transfers for a journey.
 *
 * <p>A journey is one or two trips — one for a one-way, two for a round trip. The controller stays thin: it
 * validates the request and delegates the search + pricing to {@link TransferQuoteService} (its second layer).
 */
@RestController
@RequestMapping("/api/public/transfers")
class TransferStorefrontController {

    private final TransferQuoteService quotes;

    TransferStorefrontController(TransferQuoteService quotes) {
        this.quotes = quotes;
    }

    /** Quote the requested journey — per leg, the start / target hotel and its bookable transfer options. */
    @PostMapping("/search")
    ResponseEntity<TransferQuote> search(@Valid @RequestBody SearchRequest request,
            @SelectedCurrency Currency currency) {
        return ResponseEntity.ok(
                quotes.getAllAvailableTrips(request.pax(), request.extras(), request.trips(), currency));
    }
}
