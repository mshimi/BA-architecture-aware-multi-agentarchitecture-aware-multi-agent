package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.external.MarkupGateway;
import com.example.demo.catalog.internal.queries.LiveExcursionQueries;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.catalog.internal.queries.views.LiveExcursionDetail;
import com.example.demo.catalog.internal.web.storefront.StorefrontMarkup;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The Google <em>Things to do</em> product feed ({@code GET /api/admin/feeds/things-to-do}; ROLE_ADMIN) —
 * the export for the Actions Center direct integration (option 3 of the carousel plan). One JSON document
 * in Google's product-feed shape: every LIVE excursion with localized title/description (all twelve
 * languages the content carries), public image URLs, the GENUINE rating only (markup policy — never a
 * fabricated number toward Google), the customer-facing marked-up from-price, duration, guide languages
 * and the refund schedule. The landing page is the bare English canonical.
 *
 * <p>Deliberately a download for now: during Actions Center onboarding the file is uploaded and validated
 * by Google's own schema; automated delivery (SFTP/portal push) comes once the partnership grants
 * credentials. Field names follow the published spec/sample; anything whose exact shape Google's schema
 * validator might dispute (meeting_point, related_locations place-ids, confirmation_type enums) is left
 * out of this first cut rather than guessed — see docs/features/things-to-do-feed.md.
 */
@RestController
@RequestMapping("/api/admin/feeds/things-to-do")
class ThingsToDoFeedController {

    private final LiveExcursionQueries queries;
    private final MarkupGateway markup;
    private final Clock clock;
    private final String frontendUrl;

    ThingsToDoFeedController(LiveExcursionQueries queries, MarkupGateway markup, Clock clock,
            @Value("${app.frontend.url:https://notjusttours.com}") String frontendUrl) {
        this.queries = queries;
        this.markup = markup;
        this.clock = clock;
        this.frontendUrl = (frontendUrl == null || frontendUrl.isBlank() ? "https://notjusttours.com" : frontendUrl)
                .replaceAll("/$", "");
    }

    @GetMapping
    Map<String, Object> feed() {
        List<Map<String, Object>> products = new ArrayList<>();
        for (var item : queries.sitemapExcursions()) {
            queries.getBySlug(item.slug()).map(this::product).ifPresent(products::add);
        }
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("shard_id", 0);
        metadata.put("total_shards_count", 1);
        metadata.put("processing_instruction", "PROCESS_AS_COMPLETE_SNAPSHOT");
        // The snapshot nonce orders uploads; wall-clock millis are exactly what it is for.
        metadata.put("nonce", clock.millis());
        Map<String, Object> feed = new LinkedHashMap<>();
        feed.put("feed_metadata", metadata);
        feed.put("products", products);
        return feed;
    }

    private Map<String, Object> product(LiveExcursionDetail detail) {
        ExcursionRow x = detail.excursion();
        Map<String, Object> product = new LinkedHashMap<>();
        product.put("id", x.slug());
        product.put("title", localized(x.title()));
        Translated<String> description = x.longDescription() != null ? x.longDescription() : x.shortDescription();
        if (description != null) {
            product.put("description", localized(description));
        }
        // Genuine figures only — the same rule as the storefront's JSON-LD: never a number that isn't real.
        if (detail.live().realReviewCount() > 0 && detail.live().realAverageRating() != null) {
            product.put("rating", Map.of(
                    "average_value", detail.live().realAverageRating(),
                    "rating_count", detail.live().realReviewCount()));
        }
        List<Map<String, Object>> media = new ArrayList<>();
        if (x.coverImageId() != null) {
            media.add(photo(x.coverImageId()));
        }
        for (UUID imageId : x.imageIds()) {
            if (media.size() >= 30) {
                break;
            }
            if (!imageId.equals(x.coverImageId())) {
                media.add(photo(imageId));
            }
        }
        if (!media.isEmpty()) {
            product.put("related_media", media);
        }
        product.put("options", List.of(option(detail)));
        return product;
    }

    private Map<String, Object> option(LiveExcursionDetail detail) {
        ExcursionRow x = detail.excursion();
        Map<String, Object> option = new LinkedHashMap<>();
        option.put("id", x.slug() + "-standard");
        option.put("title", localized(x.title()));
        option.put("landing_page", Map.of("url", frontendUrl + "/excursions/" + x.slug()));

        // The customer-facing from-price: the projection's effective price plus the platform markup, in the
        // excursion's cost currency — the same maths the storefront card shows.
        BigDecimal net = detail.live().fromPriceOfferAmount() != null
                ? detail.live().fromPriceOfferAmount() : detail.live().fromPriceAmount();
        var currency = detail.live().fromPriceCurrency() != null
                ? detail.live().fromPriceCurrency() : x.costCurrency();
        BigDecimal percent = markup.excursionMarkupPercent(x.id(), x.supplierId());
        BigDecimal price = StorefrontMarkup.apply(net, percent, currency);
        if (price != null && currency != null) {
            Map<String, Object> priceOption = new LinkedHashMap<>();
            priceOption.put("id", x.slug() + "-per-person");
            priceOption.put("title", "Per person");
            priceOption.put("price", Map.of(
                    "currency_code", currency.name(),
                    "units", price.longValue(),
                    "nanos", price.remainder(BigDecimal.ONE).movePointRight(9).intValue()));
            priceOption.put("fees_and_taxes_included", true);
            option.put("price_options", List.of(priceOption));
        }
        if (x.durationMinutes() != null) {
            option.put("duration_sec", x.durationMinutes() * 60L);
        }
        if (!x.guideLanguages().isEmpty()) {
            option.put("languages", x.guideLanguages().stream()
                    .map(language -> Map.of("code", language.code())).toList());
        }
        if (x.cancellation() != null && !x.cancellation().tiers().isEmpty()) {
            option.put("cancellation_policy", Map.of("refund_conditions", x.cancellation().tiers().stream()
                    .map(tier -> Map.of(
                            "min_duration_before_start_time_sec", tier.hoursBeforeDeparture() * 3600L,
                            "refund_percent", tier.refundPercent()))
                    .toList()));
        }
        return option;
    }

    /** A {@code Translated} → the spec's LocalizedTextSet ({@code localized_texts[]} of code + text). */
    private static Map<String, Object> localized(Translated<String> translated) {
        List<Map<String, Object>> texts = new ArrayList<>();
        for (Language language : Language.values()) {
            String text = translated == null ? null : translated.raw().get(language);
            if (text != null && !text.isBlank()) {
                texts.add(Map.of("language_code", language.code(), "text", text));
            }
        }
        return Map.of("localized_texts", texts);
    }

    /** A public, redirect-to-CDN image URL Google can fetch (the frontend proxies /api to the backend). */
    private Map<String, Object> photo(UUID mediaId) {
        return Map.of("url", frontendUrl + "/api/media/" + mediaId + "?variant=LARGE", "type", "MEDIA_TYPE_PHOTO");
    }
}
