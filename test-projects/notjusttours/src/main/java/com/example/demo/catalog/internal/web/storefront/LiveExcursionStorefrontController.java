package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.catalog.internal.application.usecases.commercial.quoting.QuotingException;
import com.example.demo.catalog.internal.application.usecases.commercial.quoting.RatesForPeriodUseCase;
import com.example.demo.catalog.internal.domain.commercials.RateCalendar;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.queries.LiveExcursionQueries;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSearch;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSort;
import com.example.demo.catalog.internal.queries.inputs.LocationContext;
import com.example.demo.catalog.internal.queries.views.LiveExcursionDetail;
import com.example.demo.catalog.internal.external.CurrencyGateway;
import com.example.demo.catalog.internal.external.FavoritesGateway;
import com.example.demo.catalog.internal.external.MarkupGateway;
import com.example.demo.catalog.internal.web.AccommodationContextResolver;
import com.example.demo.catalog.internal.web.LiveExcursionRequestParams;
import com.example.demo.security.CurrentVisitorId;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.web.Accommodation;
import com.example.demo.shared.web.AccommodationSelection;
import com.example.demo.shared.web.SelectedCurrency;
import com.example.demo.shared.domain.time.BusinessTime;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Public storefront read API for the live-excursions projection ({@code /api/public/live-excursions};
 * unauthenticated — under the {@code /api/public/**} permit-all rule). Runs the catalog-only
 * {@link LiveExcursionQueries} and renders <strong>storefront-owned</strong> view types
 * ({@link StorefrontLiveExcursionView} / {@link StorefrontCalendarView}) via {@link StorefrontExcursionMapper} —
 * separate from the admin views so the public API and the admin portal evolve independently (light supplier
 * block, no audit — nothing internal leaks to the public).
 *
 * <p>The listing rails are <strong>relevance-ranked to the visitor's accommodation</strong> (the {@code ACC}
 * cookie, resolved to a {@link LocationContext} by {@link AccommodationContextResolver}): excursions with a
 * transfer from their hotel area lead, then their city, then nearby — falling back to the plain order when there is
 * no cookie.
 */
@RestController
@RequestMapping("/api/public/live-excursions")
class LiveExcursionStorefrontController {

    private static final int TOP_SELLERS_LIMIT = 12;
    private static final int LISTING_SIZE = 20;
    private static final int SIMILAR_LIMIT = 8;
    private static final int WISHLIST_SIZE = 12;

    /** How many of the visitor's most recent likes the wishlist considers — the bound on the {@code IN} list. */
    private static final int MAX_WISHLIST = 200;

    /** The hard cap on a public calendar request: a caller may ask for at most this many months per call. */
    private static final int MAX_CALENDAR_MONTHS = 3;

    private final LiveExcursionQueries queries;
    private final StorefrontExcursionMapper mapper;
    private final AccommodationContextResolver accommodationContext;
    private final RatesForPeriodUseCase ratesForPeriod;
    private final CurrencyGateway currencyGateway;
    private final MarkupGateway markup;
    private final FavoritesGateway favorites;

    private final java.time.Clock clock;

    LiveExcursionStorefrontController(LiveExcursionQueries queries, StorefrontExcursionMapper mapper,
            AccommodationContextResolver accommodationContext, RatesForPeriodUseCase ratesForPeriod,
            CurrencyGateway currencyGateway, MarkupGateway markup, FavoritesGateway favorites,
            java.time.Clock clock) {
        this.queries = queries;
        this.mapper = mapper;
        this.accommodationContext = accommodationContext;
        this.ratesForPeriod = ratesForPeriod;
        this.currencyGateway = currencyGateway;
        this.markup = markup;
        this.favorites = favorites;
        this.clock = clock;
    }

    /**
     * The storefront listing of live excursion cards — filtered ({@code dur} length bucket, {@code date}
     * availability, plus reserved {@code type}/{@code category}/{@code minPrice}/{@code maxPrice}), ordered by
     * {@code sort}, paged by {@code page}, and always relevance-ranked to the visitor's accommodation (the ACC
     * cookie). {@code date} keeps only excursions sellable (scheduled + priced) that day.
     */
    @GetMapping
    Page<StorefrontLiveExcursionView> list(@CurrentVisitorId UUID visitorId,
            @Accommodation AccommodationSelection accommodation, @SelectedCurrency Currency currency,
            @RequestParam(required = false) UUID city,
            @RequestParam(required = false) ExcursionType type,
            @RequestParam(required = false) Set<UUID> category,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String dur,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) List<String> sort,
            @RequestParam(defaultValue = "0") int page) {
        LocationContext context = accommodationContext.resolve(accommodation);
        LiveExcursionSearch search = LiveExcursionRequestParams.search(null, null, null, null, category, null, null,
                city, type, null, minPrice, maxPrice, null, null, dur, date);
        var details = queries.getPaginated(
                search, LiveExcursionRequestParams.sort(sort), context, PageRequest.of(page, LISTING_SIZE));
        return mapper.liveCards(details, currency, likedSlugs(visitorId));
    }

    /**
     * The top-seller cards — most-booked first, but <strong>relevance-ranked to the visitor's accommodation</strong>
     * (a transfer from their hotel area, then their city, then nearby lead; booking count / rating break ties).
     * Without an {@code ACC} cookie it is a plain top-sellers rail.
     */
    @GetMapping("/top-sellers")
    List<StorefrontLiveExcursionView> topSellers(@CurrentVisitorId UUID visitorId,
            @Accommodation AccommodationSelection accommodation, @SelectedCurrency Currency currency) {
        LocationContext context = accommodationContext.resolve(accommodation);
        LiveExcursionSort sort = LiveExcursionSort.builder().bookingCount().rating().build();
        var details = queries.getPaginated(
                LiveExcursionSearch.empty(), sort, context, PageRequest.of(0, TOP_SELLERS_LIMIT));
        return mapper.liveCards(details, currency, likedSlugs(visitorId)).items();
    }

    /**
     * The visitor's wishlist — the excursions they have liked, as the same cards the listing and top-seller rails
     * render, <strong>most-recently-liked first</strong> and paged.
     *
     * <p><strong>Only the live ones come back.</strong> A like is a slug, and an excursion that has since been
     * unpublished has no live row to render — it is dropped here rather than shown as a dead card. The like
     * itself survives in the {@code favorites} module, so an excursion that goes live again reappears on this
     * page by itself. {@code total} therefore counts LIVE favourites, not liked rows: the number on screen and
     * the cards under it always agree.
     *
     * <p><strong>Open to guests.</strong> A signed-out visitor's likes are real (they merge onto the account at
     * sign-in), so this is not gated — {@link CurrentVisitorId} resolves a guest token as readily as a user's.
     * No token at all means nobody to have a wishlist, and answers an empty page.
     *
     * <p>Ordering is the visitor's own liking order, so accommodation ranking has nothing to say here and the
     * context-free query overload is used. The most recent {@value #MAX_WISHLIST} likes are considered: the
     * aggregate is unbounded by design and one {@code IN} list should not be.
     */
    @GetMapping("/favorites")
    Page<StorefrontLiveExcursionView> favorites(@CurrentVisitorId UUID visitorId,
            @SelectedCurrency Currency currency, @RequestParam(defaultValue = "0") int page) {
        if (visitorId == null) {
            return emptyPage(page);
        }
        List<String> liked = favorites.likedExcursionSlugsInOrder(visitorId);
        if (liked.isEmpty()) {
            return emptyPage(page);
        }
        List<String> considered = liked.size() <= MAX_WISHLIST ? liked : liked.subList(0, MAX_WISHLIST);

        // One query for the whole set, then ordered here: the wishlist's order lives in the favourites module,
        // not in any column this projection could sort by.
        var live = queries.getPaginated(LiveExcursionSearch.builder().slugs(Set.copyOf(considered)).build(),
                LiveExcursionSort.empty(), PageRequest.of(0, considered.size()));
        Map<String, Integer> likedAt = IntStream.range(0, considered.size()).boxed()
                .collect(Collectors.toMap(considered::get, i -> i));
        List<LiveExcursionDetail> byLikedOrder = live.getContent().stream()
                .sorted(Comparator.comparingInt(detail -> likedAt.get(detail.excursion().slug())))
                .toList();

        int from = Math.min(page * WISHLIST_SIZE, byLikedOrder.size());
        int to = Math.min(from + WISHLIST_SIZE, byLikedOrder.size());
        var slice = new PageImpl<>(byLikedOrder.subList(from, to), PageRequest.of(page, WISHLIST_SIZE),
                byLikedOrder.size());
        return mapper.liveCards(slice, currency, Set.copyOf(considered));
    }

    /** No visitor, or nothing liked — an empty page of the size this endpoint pages by. */
    private static Page<StorefrontLiveExcursionView> emptyPage(int page) {
        return new Page<>(List.of(), Math.max(page, 0), WISHLIST_SIZE, 0);
    }

    /** The full live detail by (canonical) slug — the public storefront view plus the live block; 404 when not live. */
    @GetMapping("/{slug}")
    ResponseEntity<StorefrontLiveExcursionView> details(@CurrentVisitorId UUID visitorId, @PathVariable String slug,
            @SelectedCurrency Currency currency) {
        return queries.getBySlug(slug)
                .map(detail -> mapper.liveDetail(detail, currency, likedSlugs(visitorId)))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * The public rate calendar for the live excursion at {@code slug} — the NET rate card over {@code [from, to]},
     * always the fixed live customer view (best offer applied, only bookable + published departures, as of today).
     * Unlike the admin rates endpoint it is addressed by <strong>slug</strong>, exposes <strong>no pricing knobs</strong>
     * (a public caller can't preview list prices, unreleased departures or unpublished excursions), and is
     * <strong>capped at {@value #MAX_CALENDAR_MONTHS} months</strong> per request so nobody can scan huge ranges.
     * {@code from} defaults to today and {@code to} to one month on, so a bare call returns the coming month.
     *
     * <p>404 when the slug is not live; 400 when the range is inverted or longer than the cap.
     */
    @GetMapping("/{slug}/calendar")
    StorefrontCalendarView calendar(@PathVariable String slug,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @SelectedCurrency Currency currency) {
        var detail = queries.getBySlug(slug)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No live excursion for slug " + slug));
        UUID excursionId = detail.excursion().id();

        LocalDate start = from != null ? from : BusinessTime.today(clock);
        LocalDate end = to != null ? to : start.plusMonths(1);
        if (end.isBefore(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "'to' must not be before 'from'");
        }
        if (end.isAfter(start.plusMonths(MAX_CALENDAR_MONTHS))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "the calendar range must not exceed " + MAX_CALENDAR_MONTHS + " months");
        }

        // The platform markup for this excursion (retail = NET marked up, then converted to the display currency).
        BigDecimal markupPercent = markup.excursionMarkupPercent(excursionId, detail.excursion().supplierId());

        // Fixed customer rules — the storefront never exposes the admin knobs. Rendered as the storefront-owned
        // calendar view (decoupled from the admin RateCalendarView), marked up, then converted to the display currency.
        RateCalendar calendar = orThrow(ratesForPeriod.execute(
                RatesForPeriodUseCase.Command.of(excursionId, start, end)));
        return StorefrontCalendarView.of(calendar).markUp(markupPercent).convertTo(currency, currencyGateway);
    }

    /**
     * Cards similar to the live excursion at {@code slug} — other live excursions that <strong>share a category</strong>
     * (or, when it has none, are in the <strong>same city</strong>), excluding the excursion itself, relevance-ranked
     * to the visitor's {@code accommodation} with booking count breaking ties. Empty when the slug is not live.
     */
    @GetMapping("/{slug}/similar")
    List<StorefrontLiveExcursionView> similar(@CurrentVisitorId UUID visitorId, @PathVariable String slug,
            @Accommodation AccommodationSelection accommodation, @SelectedCurrency Currency currency) {
        var source = queries.getBySlug(slug).orElse(null);
        if (source == null) {
            return List.of();
        }
        UUID sourceId = source.excursion().id();

        LiveExcursionSearch.LiveExcursionSearchBuilder search = LiveExcursionSearch.builder();
        Set<UUID> categories = source.excursion().categoryIds();
        if (categories != null && !categories.isEmpty()) {
            search.categoryIds(categories);            // shares a category (any-of)
        } else if (source.excursion().cityId() != null) {
            search.cityId(source.excursion().cityId()); // fall back to the same city
        } else {
            return List.of();
        }

        LocationContext context = accommodationContext.resolve(accommodation);
        // Fetch one extra so removing the excursion itself still fills the rail.
        var page = queries.getPaginated(search.build(), LiveExcursionSort.builder().bookingCount().build(),
                context, PageRequest.of(0, SIMILAR_LIMIT + 1));
        return mapper.liveCards(page, currency, likedSlugs(visitorId)).items().stream()
                .filter(card -> !card.excursion().id().equals(sourceId))
                .limit(SIMILAR_LIMIT)
                .toList();
    }

    /**
     * The excursion slugs the current visitor has liked (empty when {@code visitorId} is null — no token at all),
     * as a {@link Set} for O(1) membership while the mapper flags each card. The visitor is a guest or a signed-in
     * user; the read is cached per visitor in the {@code favorites} module, so this is a single cache hit per request.
     */
    private Set<String> likedSlugs(UUID visitorId) {
        return visitorId == null ? Set.of() : favorites.likedExcursionSlugs(visitorId);
    }

    /** The success value, or re-throw the {@link QuotingException} for {@code QuotingExceptionAdvice} to map. */
    private static <S> S orThrow(Result<S, QuotingException> result) {
        return result.fold(value -> value, failure -> {
            throw failure;
        });
    }
}
