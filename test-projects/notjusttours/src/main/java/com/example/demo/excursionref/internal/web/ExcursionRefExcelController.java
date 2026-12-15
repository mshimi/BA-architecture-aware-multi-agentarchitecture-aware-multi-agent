package com.example.demo.excursionref.internal.web;

import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.excursionref.BookingFieldUseCase;
import com.example.demo.excursionref.BookingFieldView;
import com.example.demo.excursionref.CategoryUseCase;
import com.example.demo.excursionref.CategoryView;
import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.ExcursionRefSearch;
import com.example.demo.excursionref.InfoItemUseCase;
import com.example.demo.excursionref.InfoItemView;
import com.example.demo.excursionref.InfoType;
import com.example.demo.excursionref.PrefillSource;
import com.example.demo.excursionref.ReviewPointUseCase;
import com.example.demo.excursionref.ReviewPointView;
import com.example.demo.excursionref.TagUseCase;
import com.example.demo.excursionref.TagView;
import com.example.demo.excursionref.internal.application.ExcursionRefPatches;
import com.example.demo.language.Language;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.web.ApiProblem;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Excel round-trip for the five reference types ({@code /api/admin/excursion-ref/{kind}/export|import};
 * ROLE_ADMIN). Export writes every row with one column per {@link Language} for each translatable field;
 * import <em>upserts</em>: a row matching an existing slug / code (info items: id) updates it, anything else
 * is created. Each row imports independently — a row that violates a rule is skipped and reported, the rest
 * still land (partial success, mirroring the geography location import).
 *
 * <p>Update semantics per row follow the PATCH endpoints: a group is only touched when its columns carry a
 * value — blank name/label cells keep the current translations, a blank active/sort-order cell keeps the
 * current state, and booking-field placeholder/help/prefill/options ride along only when present.
 */
@RestController
@RequestMapping("/api/admin/excursion-ref")
class ExcursionRefExcelController {

    private static final int PAGE_SIZE = 100; // the reader clamps here anyway

    private final ExcursionRefQueries queries;
    private final CategoryUseCase categories;
    private final TagUseCase tags;
    private final InfoItemUseCase infoItems;
    private final ReviewPointUseCase reviewPoints;
    private final BookingFieldUseCase bookingFields;
    private final ExcursionRefPatches patches;

    ExcursionRefExcelController(ExcursionRefQueries queries, CategoryUseCase categories, TagUseCase tags,
                                InfoItemUseCase infoItems, ReviewPointUseCase reviewPoints,
                                BookingFieldUseCase bookingFields, ExcursionRefPatches patches) {
        this.queries = queries;
        this.categories = categories;
        this.tags = tags;
        this.infoItems = infoItems;
        this.reviewPoints = reviewPoints;
        this.bookingFields = bookingFields;
        this.patches = patches;
    }

    // ── export ────────────────────────────────────────────────────────────────────────────────────

    @GetMapping("/categories/export")
    ResponseEntity<byte[]> exportCategories() {
        return download("categories.xlsx", () -> ExcursionRefExcel.exportCategories(fetchAll(
                page -> queries.searchCategories(new ExcursionRefSearch.Category(null, null, null, false, page, PAGE_SIZE), true),
                CategoryView.Detail.class)));
    }

    @GetMapping("/tags/export")
    ResponseEntity<byte[]> exportTags() {
        return download("tags.xlsx", () -> ExcursionRefExcel.exportTags(fetchAll(
                page -> queries.searchTags(new ExcursionRefSearch.Tag(null, null, null, false, page, PAGE_SIZE), true),
                TagView.Detail.class)));
    }

    @GetMapping("/info-items/export")
    ResponseEntity<byte[]> exportInfoItems() {
        return download("info-items.xlsx", () -> ExcursionRefExcel.exportInfoItems(fetchAll(
                page -> queries.searchInfoItems(new ExcursionRefSearch.InfoItem(null, null, null, null, false, page, PAGE_SIZE), true),
                InfoItemView.Detail.class)));
    }

    @GetMapping("/review-points/export")
    ResponseEntity<byte[]> exportReviewPoints() {
        return download("review-points.xlsx", () -> ExcursionRefExcel.exportReviewPoints(fetchAll(
                page -> queries.searchReviewPoints(new ExcursionRefSearch.ReviewPoint(null, null, null, false, page, PAGE_SIZE), true),
                ReviewPointView.Detail.class)));
    }

    @GetMapping("/booking-fields/export")
    ResponseEntity<byte[]> exportBookingFields() {
        return download("booking-fields.xlsx", () -> ExcursionRefExcel.exportBookingFields(fetchAll(
                page -> queries.searchBookingFields(new ExcursionRefSearch.BookingField(null, null, null, null, false, page, PAGE_SIZE), true),
                BookingFieldView.Detail.class)));
    }

    private interface WorkbookSource {
        byte[] build() throws IOException;
    }

    private ResponseEntity<byte[]> download(String filename, WorkbookSource source) {
        byte[] workbook;
        try {
            workbook = source.build();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(ExcursionRefExcel.contentType()))
                .body(workbook);
    }

    private <V, D extends V> List<D> fetchAll(Function<Integer, Page<V>> pageFetcher, Class<D> detail) {
        List<D> all = new ArrayList<>();
        for (int page = 0; ; page++) {
            Page<V> result = pageFetcher.apply(page);
            result.items().forEach(item -> all.add(detail.cast(item)));
            if (result.items().isEmpty() || (long) (page + 1) * PAGE_SIZE >= result.total()) {
                return all;
            }
        }
    }

    // ── import ────────────────────────────────────────────────────────────────────────────────────

    @PostMapping(path = "/categories/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importCategories(@RequestPart("file") MultipartFile file, @AuthenticationPrincipal Jwt admin) {
        ExcursionRefExcel.Parsed<ExcursionRefExcel.CategoryRow> parsed = parse(file, ExcursionRefExcel::parseCategories);
        Map<String, CategoryView.Detail> bySlug = fetchAll(
                page -> queries.searchCategories(new ExcursionRefSearch.Category(null, null, null, false, page, PAGE_SIZE), true),
                CategoryView.Detail.class).stream()
                .collect(Collectors.toMap(CategoryView.Detail::slug, Function.identity()));

        Report report = new Report(parsed.errors());
        for (ExcursionRefExcel.CategoryRow row : parsed.rows()) {
            report.apply(row.row(), row.slug(), () -> {
                CategoryView.Detail existing = row.slug() == null ? null : bySlug.get(row.slug());
                if (existing != null) {
                    // One atomic PATCH-shaped call per row (W5).
                    patches.patchCategory(existing.id(),
                            row.name().isEmpty() ? null : new Translated<>(row.name()),
                            row.active(), row.sortOrder());
                    return false;
                }
                UUID id = categories.create(new CategoryUseCase.Create(
                        new Translated<>(row.name()), row.sortOrder(), null, createdBy(admin))); // blank cell = append at end
                if (Boolean.TRUE.equals(row.active())) {
                    categories.changeState(new CategoryUseCase.ChangeState(id, true));
                }
                return true;
            });
        }
        return report.response();
    }

    @PostMapping(path = "/tags/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importTags(@RequestPart("file") MultipartFile file, @AuthenticationPrincipal Jwt admin) {
        ExcursionRefExcel.Parsed<ExcursionRefExcel.TagRow> parsed = parse(file, ExcursionRefExcel::parseTags);
        Map<String, TagView.Detail> bySlug = fetchAll(
                page -> queries.searchTags(new ExcursionRefSearch.Tag(null, null, null, false, page, PAGE_SIZE), true),
                TagView.Detail.class).stream()
                .collect(Collectors.toMap(TagView.Detail::slug, Function.identity()));

        Report report = new Report(parsed.errors());
        for (ExcursionRefExcel.TagRow row : parsed.rows()) {
            report.apply(row.row(), row.slug(), () -> {
                TagView.Detail existing = row.slug() == null ? null : bySlug.get(row.slug());
                if (existing != null) {
                    // One atomic PATCH-shaped call per row (W5).
                    patches.patchTag(existing.id(),
                            row.name().isEmpty() ? null : new Translated<>(row.name()),
                            row.active());
                    return false;
                }
                if (row.name().isEmpty()) {
                    throw new IllegalArgumentException("a name is required to create a tag");
                }
                UUID id = tags.create(new TagUseCase.Create(new Translated<>(row.name()), createdBy(admin)));
                if (Boolean.TRUE.equals(row.active())) {
                    tags.changeState(new TagUseCase.ChangeState(id, true));
                }
                return true;
            });
        }
        return report.response();
    }

    @PostMapping(path = "/info-items/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importInfoItems(@RequestPart("file") MultipartFile file, @AuthenticationPrincipal Jwt admin) {
        ExcursionRefExcel.Parsed<ExcursionRefExcel.InfoItemRow> parsed = parse(file, ExcursionRefExcel::parseInfoItems);

        Report report = new Report(parsed.errors());
        for (ExcursionRefExcel.InfoItemRow row : parsed.rows()) {
            report.apply(row.row(), row.id(), () -> {
                UUID id = row.id() == null ? null : UUID.fromString(row.id());
                if (id != null) {
                    // Unknown ids surface as InfoItemNotFound → the row is reported, not fatal.
                    // One atomic PATCH-shaped call per row (W5).
                    patches.patchInfoItem(id,
                            row.text().isEmpty() ? null : new Translated<>(row.text()),
                            row.type() == null ? null : infoType(row.type()),
                            row.active(), row.sortOrder());
                    return false;
                }
                if (row.type() == null) {
                    throw new IllegalArgumentException("a type is required to create an info item");
                }
                UUID created = infoItems.create(new InfoItemUseCase.Create(
                        new Translated<>(row.text()), infoType(row.type()), row.sortOrder(), createdBy(admin)));
                if (Boolean.TRUE.equals(row.active())) {
                    infoItems.changeState(new InfoItemUseCase.ChangeState(created, true));
                }
                return true;
            });
        }
        return report.response();
    }

    @PostMapping(path = "/review-points/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importReviewPoints(@RequestPart("file") MultipartFile file, @AuthenticationPrincipal Jwt admin) {
        ExcursionRefExcel.Parsed<ExcursionRefExcel.ReviewPointRow> parsed = parse(file, ExcursionRefExcel::parseReviewPoints);
        Map<String, ReviewPointView.Detail> bySlug = fetchAll(
                page -> queries.searchReviewPoints(new ExcursionRefSearch.ReviewPoint(null, null, null, false, page, PAGE_SIZE), true),
                ReviewPointView.Detail.class).stream()
                .collect(Collectors.toMap(ReviewPointView.Detail::slug, Function.identity()));

        Report report = new Report(parsed.errors());
        for (ExcursionRefExcel.ReviewPointRow row : parsed.rows()) {
            report.apply(row.row(), row.slug(), () -> {
                ReviewPointView.Detail existing = row.slug() == null ? null : bySlug.get(row.slug());
                if (existing != null) {
                    // One atomic PATCH-shaped call per row (W5).
                    patches.patchReviewPoint(existing.id(),
                            row.label().isEmpty() ? null : new Translated<>(row.label()),
                            row.icon(), row.active(), row.sortOrder());
                    return false;
                }
                UUID id = reviewPoints.create(new ReviewPointUseCase.Create(
                        new Translated<>(row.label()), row.icon(), row.sortOrder(), createdBy(admin)));
                if (Boolean.TRUE.equals(row.active())) {
                    reviewPoints.changeState(new ReviewPointUseCase.ChangeState(id, true));
                }
                return true;
            });
        }
        return report.response();
    }

    @PostMapping(path = "/booking-fields/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importBookingFields(@RequestPart("file") MultipartFile file, @AuthenticationPrincipal Jwt admin) {
        ExcursionRefExcel.Parsed<ExcursionRefExcel.BookingFieldRow> parsed = parse(file, ExcursionRefExcel::parseBookingFields);
        Map<String, BookingFieldView.Detail> byCode = fetchAll(
                page -> queries.searchBookingFields(new ExcursionRefSearch.BookingField(null, null, null, null, false, page, PAGE_SIZE), true),
                BookingFieldView.Detail.class).stream()
                .collect(Collectors.toMap(BookingFieldView.Detail::code, Function.identity()));

        Report report = new Report(parsed.errors());
        for (ExcursionRefExcel.BookingFieldRow row : parsed.rows()) {
            report.apply(row.row(), row.code(), () -> {
                BookingFieldView.Detail existing = row.code() == null ? null : byCode.get(row.code());
                List<String> options = splitOptions(row.options());
                if (existing != null) {
                    // One atomic PATCH-shaped call per row (W5); options-only rows keep the stored type.
                    BookingFieldType type = row.type() != null ? fieldType(row.type())
                            : options != null ? existing.type() : null;
                    patches.patchBookingField(existing.id(),
                            row.label().isEmpty() ? null : new Translated<>(row.label()),
                            translatedOrNull(row.placeholder()), translatedOrNull(row.help()),
                            prefill(row.prefill()), type, options, row.active(), row.sortOrder());
                    return false;
                }
                if (row.type() == null) {
                    throw new IllegalArgumentException("a type is required to create a booking field");
                }
                UUID id = bookingFields.create(new BookingFieldUseCase.Create(
                        new Translated<>(row.label()), translatedOrNull(row.placeholder()), translatedOrNull(row.help()),
                        fieldType(row.type()), options, prefill(row.prefill()), orZero(row.sortOrder()), createdBy(admin)));
                if (Boolean.TRUE.equals(row.active())) {
                    bookingFields.changeState(new BookingFieldUseCase.ChangeState(id, true));
                }
                return true;
            });
        }
        return report.response();
    }

    // ── shared plumbing ───────────────────────────────────────────────────────────────────────────

    private interface Upsert {
        /** Applies the row; {@code true} = created, {@code false} = updated. Throws to skip. */
        boolean apply();
    }

    /** Collects outcomes; every row applies independently so one bad row never sinks the batch. */
    private static final class Report {
        private final List<Outcome> outcomes = new ArrayList<>();
        private int created;
        private int updated;
        private int skipped;

        Report(List<ExcursionRefExcel.RowError> parseErrors) {
            for (ExcursionRefExcel.RowError error : parseErrors) {
                outcomes.add(new Outcome(error.row(), "SKIPPED", null, error.message()));
                skipped++;
            }
        }

        void apply(int row, String key, Upsert upsert) {
            try {
                if (upsert.apply()) {
                    created++;
                    outcomes.add(new Outcome(row, "CREATED", key, null));
                } else {
                    updated++;
                    outcomes.add(new Outcome(row, "UPDATED", key, null));
                }
            } catch (RuntimeException ex) {
                skipped++;
                outcomes.add(new Outcome(row, "SKIPPED", key, reason(ex)));
            }
        }

        private static String reason(RuntimeException ex) {
            String message = ex.getMessage();
            return message == null || message.isBlank() ? ex.getClass().getSimpleName() : message;
        }

        ImportResponse response() {
            outcomes.sort(Comparator.comparingInt(Outcome::row));
            return new ImportResponse(created, updated, skipped, created + updated + skipped, outcomes);
        }
    }

    private interface Parser<R> {
        ExcursionRefExcel.Parsed<R> parse(java.io.InputStream in) throws IOException;
    }

    private static <R> ExcursionRefExcel.Parsed<R> parse(MultipartFile file, Parser<R> parser) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("No file uploaded");
        }
        try {
            return parser.parse(file.getInputStream());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static Translated<String> translatedOrNull(Map<Language, String> values) {
        return values.isEmpty() ? null : new Translated<>(values);
    }

    private static List<String> splitOptions(String options) {
        if (options == null) {
            return null; // absent — keep the current list (PATCH semantics)
        }
        return Arrays.stream(options.split("\\||\\r?\\n"))
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    private static InfoType infoType(String value) {
        return parseEnum(InfoType.class, value, "type");
    }

    private static BookingFieldType fieldType(String value) {
        return parseEnum(BookingFieldType.class, value, "type");
    }

    private static PrefillSource prefill(String value) {
        return value == null ? null : parseEnum(PrefillSource.class, value, "prefill");
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, String what) {
        try {
            return Enum.valueOf(type, value.strip().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_'));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("invalid " + what + " '" + value + "' (expected one of "
                    + Arrays.toString(type.getEnumConstants()) + ")");
        }
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }

    private static String createdBy(Jwt admin) {
        String email = admin.getClaimAsString("email");
        return email != null ? email : admin.getSubject();
    }

    /** A workbook POI could not open: a bad request, not a server fault — and never the POI stack trace. */
    @ExceptionHandler(UncheckedIOException.class)
    ResponseEntity<ProblemDetail> onIoError(UncheckedIOException ex) {
        return ApiProblem.response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "Could not read the uploaded file");
    }

    /** The fate of one spreadsheet row: CREATED / UPDATED / SKIPPED (+reason). */
    record Outcome(int row, String status, String key, String reason) {
    }

    /** The import report returned to the admin UI. */
    record ImportResponse(int created, int updated, int skipped, int total, List<Outcome> results) {
    }
}
