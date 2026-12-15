package com.example.demo.cart.internal.cart.web;

import com.example.demo.cart.ExcursionBreakdown;
import com.example.demo.cart.MarkedUpPrice;
import com.example.demo.cart.internal.cart.application.PreviewExcursionQuoteUseCase;
import com.example.demo.cart.internal.external.CurrencyGateway;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.web.SelectedCurrency;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The public party-quote preview — the exact gross figures adding this selection to the cart would charge,
 * computed by the cart's own pricing path ({@link PreviewExcursionQuoteUseCase}). The storefront booking
 * widget renders THIS in its summary instead of client-side arithmetic, closing the widget-vs-cart rounding
 * drift (audit A5/B4). Under {@code /api/public/**} (permit-all): a guest configuring a party needs a price
 * before any session exists, and the response carries only customer-facing gross amounts — the supplier NET
 * side of the breakdown never leaves the module.
 *
 * <p>422 (NotPriceable, via {@link CartExceptionAdvice}) whenever the equivalent add-to-cart would refuse —
 * unpriceable departure, party the product does not admit, unknown or unserved pickup.
 */
@RestController
@RequestMapping("/api/public/excursion-quote")
class ExcursionQuotePreviewController {

    private final PreviewExcursionQuoteUseCase preview;
    private final CurrencyGateway currencyGateway;

    ExcursionQuotePreviewController(PreviewExcursionQuoteUseCase preview, CurrencyGateway currencyGateway) {
        this.preview = preview;
        this.currencyGateway = currencyGateway;
    }

    @GetMapping
    QuotePreviewView quote(
            @RequestParam String slug,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam String timeSlot,
            @RequestParam(defaultValue = "1") int adults,
            @RequestParam(required = false) List<Integer> children,
            @RequestParam(required = false) UUID pickupPlaceId,
            @SelectedCurrency Currency currency) {
        PreviewExcursionQuoteUseCase.Preview result = preview.execute(new PreviewExcursionQuoteUseCase.Command(
                slug, date, timeSlot, adults, children, pickupPlaceId));
        return QuotePreviewView.of(result, currency, currencyGateway);
    }

    /**
     * The sales-side (customer gross) view of the priced breakdown: one line per traveller (or one GROUP line
     * for a private tour), the offer saving, the transfer surcharge, and the grand total — every figure exactly
     * what the cart would charge, <strong>converted to the visitor's display currency</strong> the same way
     * {@link com.example.demo.cart.internal.cart.web.views.CartView} converts (per-amount, display-grade
     * {@link CurrencyGateway#convert}). Without that
     * conversion the widget's summary swapped correct converted estimates for base-currency figures under the
     * display currency's label — wrong by the full FX factor whenever the two differ. Cost/NET fields are
     * deliberately absent.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record QuotePreviewView(
            String currency,
            List<Line> pax,
            BigDecimal excursionGross,
            BigDecimal offerSaving,
            BigDecimal excursionFinal,
            BigDecimal transferTotal,
            BigDecimal grandTotal) {

        /** One traveller's gross line — {@code age} only for a CHILD line. */
        record Line(String type, Integer age, BigDecimal gross) {
        }

        static QuotePreviewView of(PreviewExcursionQuoteUseCase.Preview result, Currency display,
                CurrencyGateway fx) {
            ExcursionBreakdown b = result.breakdown();
            Currency from = b.currency();
            List<Line> pax = b.pax().stream()
                    .map(line -> new Line(line.type().name(), line.age(),
                            fx.convert(line.price().sales().amount(), from, display)))
                    .toList();
            MarkedUpPrice transfer = b.transfer();
            return new QuotePreviewView(
                    display.name(),
                    pax,
                    fx.convert(b.excursion().sales().amount(), from, display),
                    b.offer() == null ? null : fx.convert(b.offer().sales().amount(), from, display),
                    fx.convert(b.excursionFinal().amount(), from, display),
                    transfer == null ? null : fx.convert(transfer.sales().amount(), from, display),
                    fx.convert(b.grandTotal().amount(), from, display));
        }
    }
}
