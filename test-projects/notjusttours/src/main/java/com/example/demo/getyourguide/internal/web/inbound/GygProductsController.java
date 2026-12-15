package com.example.demo.getyourguide.internal.web.inbound;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.product.pricing.CategoryRetailPrice;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.web.inbound.response.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

/**
 * Standard supplier discovery over saved option-level identities; no certification product fallback.
 * Wording is capped at the contract's 512 characters, the destination comes from the source snapshot
 * captured at draft creation with a configured fallback, and GROUP options report groups per booking.
 */
@RestController
@RequestMapping({"${app.getyourguide.base-path:}/1", "${app.getyourguide.test.base-path:${app.getyourguide.base-path:}}/1"})
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class GygProductsController {
    /** GetYourGuide caps product titles and descriptions at 512 characters. */
    static final int MAX_TEXT = 512;
    private final GygProperties properties;
    private final DiscoverSupplierProductsUseCase discovery;
    private final QuerySupplierReferencePricesUseCase prices;
    private final ChannelEnvironment environment;
    private final DestinationLocation defaultDestination;

    GygProductsController(GygProperties properties, DiscoverSupplierProductsUseCase discovery, QuerySupplierReferencePricesUseCase prices,
            @Value("${app.getyourguide.availability.environment:PRODUCTION}") ChannelEnvironment environment,
            @Value("${app.getyourguide.destination.city:Hurghada}") String defaultCity,
            @Value("${app.getyourguide.destination.country:EGY}") String defaultCountry) {
        this.properties = properties; this.discovery = discovery; this.prices = prices; this.environment = environment;
        this.defaultDestination = new DestinationLocation(defaultCity, defaultCountry);
    }

    private ChannelEnvironment environment(HttpServletRequest request) {
        boolean test = !properties.test().basePath().equals(properties.basePath())
                && request.getRequestURI().substring(request.getContextPath().length()).startsWith(properties.test().basePath() + "/1/");
        return test ? ChannelEnvironment.SANDBOX : environment;
    }
    private static GygResponse failure(Failure f) {
        return GygResponse.error(switch (f.kind()) {
            case NOT_FOUND, NOT_READY, INELIGIBLE -> GygErrorCode.INVALID_PRODUCT;
            case INVALID_INPUT -> GygErrorCode.VALIDATION_FAILURE;
            default -> GygErrorCode.INTERNAL_SYSTEM_FAILURE;
        }, f.message());
    }
    private static String title(SupplierOptionView v) { return clip(DiscoverSavedSupplierProducts.title(v.productContent(), v.option().title())); }
    /** Cuts at the last word boundary before the cap; the wire contract rejects longer strings. */
    static String clip(String text) {
        if (text == null || text.length() <= MAX_TEXT) return text;
        int cut = text.lastIndexOf(' ', MAX_TEXT - 1);
        return text.substring(0, cut > MAX_TEXT / 2 ? cut : MAX_TEXT).strip();
    }
    private DestinationLocation destination(SupplierOptionView v) {
        var mapping = v.option().mapping();
        if (mapping == null || mapping.destination() == null) return defaultDestination;
        return new DestinationLocation(mapping.destination().city(), mapping.destination().country());
    }

    @GetMapping({"/suppliers/{supplierId}/products/", "/suppliers/{supplierId}/products"})
    GygResponse supplierProducts(@PathVariable String supplierId, HttpServletRequest request) {
        if (!properties.supplierId().equals(supplierId)) return GygResponse.error(GygErrorCode.INVALID_SUPPLIER, "Unknown supplier");
        List<SupplierProductLine> result = new ArrayList<>();
        Optional<String> cursor = Optional.empty();
        do {
            var page = discovery.list(new DiscoverSupplierProductsUseCase.ListQuery(environment(request), new PageRequest(250, cursor)));
            if (page.getSuccess().isEmpty()) return page.fold(x -> null, GygProductsController::failure);
            var data = page.getSuccess().orElseThrow();
            data.items().forEach(v -> result.add(new SupplierProductLine(v.option().supplierProductId().value(), title(v))));
            if (data.nextCursor().isPresent() && data.nextCursor().equals(cursor)) throw new IllegalStateException("Discovery cursor did not advance");
            cursor = data.nextCursor();
        } while (cursor.isPresent());
        return GygResponse.ok(new SupplierProductsResponse(properties.supplierId(), properties.supplierName(), result));
    }

    @GetMapping({"/products/{productId}", "/products/{productId}/"})
    GygResponse productDetails(@PathVariable String productId, HttpServletRequest request) {
        return discovery.get(new DiscoverSupplierProductsUseCase.GetQuery(environment(request), new SupplierProductId(productId))).fold(v -> {
            var policy = v.option().configuration().orElseThrow().ticketing();
            // Individual: participants per booking. GROUP: the contract wants the number of groups per booking here.
            var limits = policy instanceof TicketingPolicy.Individual i ? i.participantsPerBooking() : ((TicketingPolicy.Group) policy).groupsPerBooking();
            var description = DiscoverSavedSupplierProducts.text(v.option().description());
            if (description.isBlank()) description = DiscoverSavedSupplierProducts.text(v.productContent().description());
            return GygResponse.ok(new ProductDetailsResponse(properties.supplierId(), title(v), description.isBlank() ? null : clip(description),
                    destination(v), new ProductConfiguration(new ParticipantsConfigurationView(limits.minimum(), limits.maximum()))));
        }, GygProductsController::failure);
    }

    @GetMapping({"/products/{productId}/pricing-categories/", "/products/{productId}/pricing-categories"})
    GygResponse pricingCategories(@PathVariable String productId, HttpServletRequest request) {
        var env = environment(request);
        var id = new SupplierProductId(productId);
        return discovery.get(new DiscoverSupplierProductsUseCase.GetQuery(env, id)).fold(v -> prices.execute(new QuerySupplierReferencePricesUseCase.Query(env, id)).fold(retail -> {
            var policy = v.option().configuration().orElseThrow().ticketing();
            var byCategory = new EnumMap<TicketCategory, CategoryRetailPrice>(TicketCategory.class);
            retail.forEach(p -> byCategory.put(p.category(), p));
            List<PricingCategoryLine> result = new ArrayList<>();
            if (policy instanceof TicketingPolicy.Individual i) for (var c : i.categories()) result.add(line(c.category(), c.ticketsPerBooking(), null, c.ages(), upperAge(i, c), byCategory.get(c.category())));
            else { var g = (TicketingPolicy.Group) policy; result.add(line(TicketCategory.GROUP, g.groupsPerBooking(), g.participantsPerGroup(), null, null, byCategory.get(TicketCategory.GROUP))); }
            return GygResponse.ok(new PricingCategoriesResponse(result));
        }, GygProductsController::failure), GygProductsController::failure);
    }

    private static Integer upperAge(TicketingPolicy.Individual policy, CategoryDefinition category) {
        if (category.ages() == null) return null;
        // CatalogTicketingMapper uses 120 to close the adult band internally; the source has no adult age maximum.
        // GYG represents an open-ended age range with null. Preserve explicitly configured finite bounds.
        if (policy.fromCatalog() && category.category() == TicketCategory.ADULT
                && category.sourceFare() == SourceFare.ADULT && category.ages().to() == 120) return null;
        return category.ages().to();
    }

    private static PricingCategoryLine line(TicketCategory category, QuantityRange tickets, QuantityRange group, AgeRange ages, Integer ageTo, CategoryRetailPrice price) {
        if (price == null) return new PricingCategoryLine(GygTicketCategory.valueOf(category.name()),tickets.minimum(),tickets.maximum(),
                group==null?null:group.minimum(),group==null?null:group.maximum(),ages==null?null:ages.from(),ageTo,
                GygBookingCategory.STANDARD,List.of());
        var money = price.unitPrice();
        long minor = money.amount().movePointRight(money.currency().fractionDigits()).longValueExact();
        if (minor < 0) throw new IllegalStateException("Negative prepared price");
        return new PricingCategoryLine(GygTicketCategory.valueOf(category.name()), tickets.minimum(), tickets.maximum(),
                group == null ? null : group.minimum(), group == null ? null : group.maximum(), ages == null ? null : ages.from(), ageTo,
                minor == 0 ? GygBookingCategory.FREE_TICKET_REQUIRED : GygBookingCategory.STANDARD,
                minor == 0 ? List.of() : List.of(new PriceLine(GygPriceType.RETAIL_PRICE, minor, money.currency().name())));
    }

    @GetMapping({"/products/{productId}/addons/", "/products/{productId}/addons"})
    GygResponse addons(@PathVariable String productId, HttpServletRequest request) {
        return discovery.get(new DiscoverSupplierProductsUseCase.GetQuery(environment(request), new SupplierProductId(productId)))
                .fold(v -> GygResponse.ok(AddonsResponse.NONE), GygProductsController::failure);
    }
}
