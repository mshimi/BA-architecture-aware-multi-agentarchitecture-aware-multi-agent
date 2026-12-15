package com.example.demo.getyourguide.internal.web.inbound;

import com.example.demo.getyourguide.internal.external.CertificationCalendarGateway;
import com.example.demo.getyourguide.internal.web.inbound.response.AddonLine;
import com.example.demo.getyourguide.internal.web.inbound.response.GygAddonType;
import com.example.demo.getyourguide.internal.web.inbound.response.GygTicketCategory;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The three hardcoded self-test products GetYourGuide's portal tests run against — the ONLY products this
 * module knows since the domain layer was removed (owner decision 2026-09-07: web + gateways only). Everything
 * about them is spelled here as plain data; the controllers answer straight from it. Their excursion ids are
 * the reserved sentinels the synthetic calendar ({@link CertificationCalendarGateway}) makes live when
 * {@code app.getyourguide.certification.enabled} is on.
 */
final class CertificationProducts {

    static final ZoneId PRODUCT_ZONE = ZoneId.of("Africa/Cairo");
    static final String CURRENCY = "EUR";
    static final String DESTINATION_CITY = "Hurghada";
    static final String DESTINATION_COUNTRY = "EGY";

    private CertificationProducts() {
    }

    /** One price-list line: the category, its retail price in minor units, and its (optional) age range. */
    record Line(GygTicketCategory category, long amountMinor, Integer ageFrom, Integer ageTo) {
    }

    /** Everything the endpoints need to know about one self-test product. */
    record Product(String id, UUID excursionId, String title, String description,
                   boolean perGroup, int minParticipants, int maxParticipants,
                   Integer groupSizeMin, Integer groupSizeMax, Integer maxGroupsPerBooking,
                   List<Line> prices, List<AddonLine> addons) {

        Optional<Line> line(GygTicketCategory category) {
            return prices.stream().filter(line -> line.category() == category).findFirst();
        }
    }

    static final Product INDIVIDUAL = new Product(
            "00000000-0000-4000-8000-000000000001:cert-individual",
            CertificationCalendarGateway.INDIVIDUAL_EXCURSION,
            "GetYourGuide certification test (individuals)",
            "Hardcoded self-test product with synthetic availability: departures 08:00 and 14:00 daily, "
                    + "10 seats each. Never sold to travellers.",
            false, 1, 10, null, null, null,
            List.of(new Line(GygTicketCategory.ADULT, 2000, null, null),
                    new Line(GygTicketCategory.CHILD, 1000, 3, 11)),
            List.of());

    static final Product GROUP_PRODUCT = new Product(
            "00000000-0000-4000-8000-000000000002:cert-group",
            CertificationCalendarGateway.GROUP_EXCURSION,
            "GetYourGuide certification test (groups)",
            "Hardcoded self-test product with synthetic availability: departures 08:00 and 14:00 daily, "
                    + "one group each. Never sold to travellers.",
            true, 1, 8, 1, 8, 1,
            List.of(new Line(GygTicketCategory.GROUP, 16000, null, null)),
            List.of());

    static final Product ADDONS_PRODUCT = new Product(
            "00000000-0000-4000-8000-000000000003:cert-addons",
            CertificationCalendarGateway.ADDONS_EXCURSION,
            "GetYourGuide certification test (add-ons)",
            "Hardcoded self-test product with synthetic availability and two fixed add-ons "
                    + "(lunch box, hotel pickup). Never sold to travellers.",
            false, 1, 10, null, null, null,
            List.of(new Line(GygTicketCategory.ADULT, 2000, null, null),
                    new Line(GygTicketCategory.CHILD, 1000, 3, 11)),
            List.of(new AddonLine(GygAddonType.FOOD, 500, CURRENCY, "Lunch box"),
                    new AddonLine(GygAddonType.TRANSPORT, 1000, CURRENCY, "Hotel pickup")));

    static List<Product> all() {
        return List.of(INDIVIDUAL, GROUP_PRODUCT, ADDONS_PRODUCT);
    }

    static Optional<Product> byId(String productId) {
        return all().stream().filter(product -> product.id().equals(productId)).findFirst();
    }
}
