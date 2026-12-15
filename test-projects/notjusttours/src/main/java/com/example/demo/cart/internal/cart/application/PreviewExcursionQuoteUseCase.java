package com.example.demo.cart.internal.cart.application;

import com.example.demo.cart.ExcursionBreakdown;
import com.example.demo.cart.internal.cart.domain.CartException;
import com.example.demo.cart.internal.external.CatalogGateway;
import com.example.demo.cart.internal.external.GeographyGateway;
import com.example.demo.cart.internal.external.MarkupGateway;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Price an excursion selection <em>exactly as adding it to the cart would</em> — same catalog quote, same
 * markup resolution, same {@link ExcursionBreakdown} rounding — without touching any cart. The storefront
 * booking widget shows this instead of its own client-side arithmetic, so the summary total and the cart
 * total can never disagree by a rounding cent again (audit A5/B4: widget €63.75 vs cart €63.76).
 *
 * <p>Deliberately a strict subset of {@link AddCartItemUseCase#buildExcursionItem}: quote → markup →
 * {@code ExcursionBreakdown.priced}. Anything that path would refuse (unknown pickup, unavailable transfer,
 * unpriceable departure, inadmissible party) this refuses identically, so the widget also learns the truth
 * <em>before</em> the add is attempted.
 */
@Service
public class PreviewExcursionQuoteUseCase {

    /** One priced preview — the gross (sales-side) figures only; supplier NET never leaves the module. */
    public record Preview(String currency, ExcursionBreakdown breakdown) {
    }

    public record Command(String excursionSlug, LocalDate date, String timeSlot, int adults,
            List<Integer> children, UUID pickupPlaceId) {

        public Command {
            children = children == null ? List.of() : List.copyOf(children);
        }
    }

    private final CatalogGateway catalog;
    private final MarkupGateway markup;
    private final GeographyGateway geography;

    PreviewExcursionQuoteUseCase(CatalogGateway catalog, MarkupGateway markup, GeographyGateway geography) {
        this.catalog = catalog;
        this.markup = markup;
        this.geography = geography;
    }

    public Preview execute(Command command) {
        UUID areaId = null;
        if (command.pickupPlaceId() != null) {
            areaId = geography.pickup(command.pickupPlaceId())
                    .orElseThrow(() -> new CartException.NotPriceable(
                            "unknown pickup place: " + command.pickupPlaceId()))
                    .areaId();
        }

        // quotePrice, not quote: the preview only reads money figures, so the catalog skips the booking-field /
        // amendment enrichment — this endpoint re-fires on every widget change and is latency-sensitive.
        CatalogGateway.Quote quote = catalog.quotePrice(command.excursionSlug(), command.date(), command.timeSlot(),
                command.adults(), command.children(), areaId).fold(
                        success -> success,
                        failure -> {
                            throw new CartException.NotPriceable(failure.name());
                        });

        BigDecimal percentage = markup.forExcursion(quote.excursionId(), quote.supplierId()).percentage();

        List<ExcursionBreakdown.PaxNet> pax = new ArrayList<>();
        if (quote.adultNet() != null) {
            for (int adult = 0; adult < command.adults(); adult++) {
                pax.add(new ExcursionBreakdown.PaxNet(ExcursionBreakdown.PaxType.ADULT, null, quote.adultNet()));
            }
            for (CatalogGateway.Quote.ChildNet child : quote.childNets()) {
                pax.add(new ExcursionBreakdown.PaxNet(ExcursionBreakdown.PaxType.CHILD, child.age(), child.net()));
            }
        } else {
            pax.add(new ExcursionBreakdown.PaxNet(ExcursionBreakdown.PaxType.GROUP, null, quote.net()));
        }

        CatalogGateway.Quote.Transfer transfer = quote.transfer();
        if (areaId != null && (transfer == null || !transfer.available())) {
            throw new CartException.NotPriceable("the requested pickup is not available for this excursion");
        }
        boolean hasTransfer = transfer != null && transfer.available();

        ExcursionBreakdown breakdown = ExcursionBreakdown.priced(pax, quote.offerSaving(),
                hasTransfer ? transfer.total() : null, percentage);
        return new Preview(breakdown.currency().name(), breakdown);
    }
}
