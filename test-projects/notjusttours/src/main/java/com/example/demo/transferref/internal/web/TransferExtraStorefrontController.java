package com.example.demo.transferref.internal.web;

import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.transferref.TransferRefQueries;
import com.example.demo.transferref.TransferExtraView;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public API for transfer extras ({@code /api/public/transfer-extras}) — what the storefront search form offers
 * a traveller to declare they are bringing.
 *
 * <p>An extra here is a <em>thing that takes up room</em>, not a paid add-on: it has a size and a pax-weight,
 * and the search adds that weight to the passenger count when sizing the vehicle the journey needs. So choosing
 * one can change which options come back, and therefore the price — but it never adds a line item, and this
 * endpoint deliberately carries no price for the storefront to show.
 *
 * <p>Active extras only. The admin surface sees withdrawn ones too; a traveller must not be offered something
 * that cannot be assigned.
 *
 * <p>Returns translations as they are stored, one map per field, and lets the client pick the active language —
 * the same contract every other storefront view uses, and what lets one cached response serve all twelve.
 */
@RestController
@RequestMapping("/api/public/transfer-extras")
class TransferExtraStorefrontController {

    private final TransferRefQueries extras;

    TransferExtraStorefrontController(TransferRefQueries extras) {
        this.extras = extras;
    }

    /** Every active extra, bulkiest first. A small, stable reference set — no paging. */
    @GetMapping
    List<PublicExtra> list() {
        return extras.activeExtras().stream().map(PublicExtra::of).toList();
    }

    /**
     * One extra as the storefront sees it. A deliberately narrower shape than {@link TransferExtraView}: the
     * dimensions stay behind, because they exist to size vehicles and mean nothing to somebody choosing from a
     * list. {@code paxValue} comes through, since it is the honest explanation of why picking an extra can
     * change the vehicles offered.
     */
    record PublicExtra(UUID id, Translated<String> title, Translated<String> description, double paxValue) {

        static PublicExtra of(TransferExtraView view) {
            return new PublicExtra(view.id(), view.title(), view.description(), view.paxValue());
        }
    }
}
