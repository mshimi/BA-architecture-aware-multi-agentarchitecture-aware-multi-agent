package com.example.demo.transferref.internal.web;

import com.example.demo.language.Language;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.web.ApiProblem;
import com.example.demo.transferref.TransferExtraUseCase;
import com.example.demo.transferref.TransferExtraView;
import com.example.demo.transferref.TransferRefQueries;
import com.example.demo.transferref.TransferRefSearch;
import com.example.demo.transferref.TransferReviewPointUseCase;
import com.example.demo.transferref.TransferReviewPointView;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transferref.VehicleUseCase;
import com.example.demo.transferref.VehicleView;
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
 * Excel round-trip for the three transfer-reference types
 * ({@code /api/admin/transfer-ref/{kind}/export|import}; ROLE_ADMIN) — the transferref twin of
 * {@code excursionref}'s Excel controller. Export writes every row with one column per {@link Language}
 * for each translatable field; import <em>upserts</em>: a row matching an existing id (review points: slug)
 * updates it, anything else is created. Each row imports independently — a row that violates a rule is
 * skipped and reported, the rest still land (partial success).
 *
 * <p>Update semantics per row follow the PATCH endpoints, including their grouped-field rules: a vehicle's
 * make/model must come together; an extra's four spec numbers must come together (F1's contract); blank
 * translated cells keep current values. A vehicle's category is create-only — a differing category on an
 * existing row is refused rather than silently ignored. Review-point routes are never touched by the sheet
 * (they are edited in the admin UI); imported review points start parked.
 */
@RestController
@RequestMapping("/api/admin/transfer-ref")
class TransferRefExcelController {

    private static final int PAGE_SIZE = 100; // the reader clamps here anyway

    private final TransferRefQueries queries;
    private final VehicleUseCase vehicles;
    private final TransferExtraUseCase extras;
    private final TransferReviewPointUseCase reviewPoints;

    TransferRefExcelController(TransferRefQueries queries, VehicleUseCase vehicles, TransferExtraUseCase extras,
                               TransferReviewPointUseCase reviewPoints) {
        this.queries = queries;
        this.vehicles = vehicles;
        this.extras = extras;
        this.reviewPoints = reviewPoints;
    }

    // ── export ────────────────────────────────────────────────────────────────────────────────────

    @GetMapping("/vehicles/export")
    ResponseEntity<byte[]> exportVehicles() {
        return download("vehicles.xlsx", () -> TransferRefExcel.exportVehicles(allVehicles()));
    }

    @GetMapping("/transfer-extras/export")
    ResponseEntity<byte[]> exportExtras() {
        return download("transfer-extras.xlsx", () -> TransferRefExcel.exportExtras(allExtras()));
    }

    @GetMapping("/review-points/export")
    ResponseEntity<byte[]> exportReviewPoints() {
        return download("transfer-review-points.xlsx", () -> TransferRefExcel.exportReviewPoints(allReviewPoints()));
    }

    private List<VehicleView.Admin> allVehicles() {
        return fetchAll(page -> queries.searchVehicles(
                new TransferRefSearch.Vehicle(null, null, null, null, false, page, PAGE_SIZE)));
    }

    private List<TransferExtraView> allExtras() {
        return fetchAll(page -> queries.searchExtras(
                new TransferRefSearch.TransferExtra(null, null, null, false, page, PAGE_SIZE)));
    }

    private List<TransferReviewPointView.Detail> allReviewPoints() {
        return fetchAll(page -> queries.searchTransferReviewPoints(
                new TransferRefSearch.TransferReviewPoint(null, null, null, false, page, PAGE_SIZE)));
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
                .contentType(MediaType.parseMediaType(TransferRefExcel.contentType()))
                .body(workbook);
    }

    private static <V> List<V> fetchAll(Function<Integer, Page<V>> pageFetcher) {
        List<V> all = new ArrayList<>();
        for (int page = 0; ; page++) {
            Page<V> result = pageFetcher.apply(page);
            all.addAll(result.items());
            if (result.items().isEmpty() || (long) (page + 1) * PAGE_SIZE >= result.total()) {
                return all;
            }
        }
    }

    // ── import ────────────────────────────────────────────────────────────────────────────────────

    @PostMapping(path = "/vehicles/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importVehicles(@RequestPart("file") MultipartFile file) {
        TransferRefExcel.Parsed<TransferRefExcel.VehicleRow> parsed = parse(file, TransferRefExcel::parseVehicles);
        Map<UUID, VehicleView.Admin> byId = allVehicles().stream()
                .collect(Collectors.toMap(VehicleView.Admin::id, Function.identity()));

        Report report = new Report(parsed.errors());
        for (TransferRefExcel.VehicleRow row : parsed.rows()) {
            report.apply(row.row(), row.id(), () -> {
                VehicleView.Admin existing = row.id() == null ? null : byId.get(UUID.fromString(row.id()));
                if (row.id() != null && existing == null) {
                    throw new IllegalArgumentException("no vehicle with id " + row.id());
                }
                if (existing != null) {
                    if (row.category() != null && category(row.category()) != existing.category()) {
                        throw new IllegalArgumentException("the category cannot be changed after creation");
                    }
                    // One PATCH-shaped call, one transaction; the handler rejects a half-supplied make/model pair.
                    vehicles.update(new VehicleUseCase.Update(existing.id(), row.make(), row.model(), row.active()));
                    return false;
                }
                if (row.make() == null || row.model() == null || row.category() == null) {
                    throw new IllegalArgumentException("make, model and category are required to create a vehicle");
                }
                UUID id = vehicles.create(new VehicleUseCase.Create(row.make(), row.model(),
                        category(row.category())));
                if (Boolean.TRUE.equals(row.active())) {
                    vehicles.update(new VehicleUseCase.Update(id, null, null, true));
                }
                return true;
            });
        }
        return report.response();
    }

    @PostMapping(path = "/transfer-extras/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importExtras(@RequestPart("file") MultipartFile file) {
        TransferRefExcel.Parsed<TransferRefExcel.ExtraRow> parsed = parse(file, TransferRefExcel::parseExtras);
        Map<UUID, TransferExtraView> byId = allExtras().stream()
                .collect(Collectors.toMap(TransferExtraView::id, Function.identity()));

        Report report = new Report(parsed.errors());
        for (TransferRefExcel.ExtraRow row : parsed.rows()) {
            report.apply(row.row(), row.id(), () -> {
                TransferExtraView existing = row.id() == null ? null : byId.get(UUID.fromString(row.id()));
                if (row.id() != null && existing == null) {
                    throw new IllegalArgumentException("no transfer extra with id " + row.id());
                }
                if (existing != null) {
                    // A sheet without description columns must not clear descriptions: fall back to
                    // the stored value, matching "blank cells keep current values".
                    Translated<String> title = row.title().isEmpty() ? null : new Translated<>(row.title());
                    Translated<String> description = row.description().isEmpty()
                            ? existing.description() : new Translated<>(row.description());
                    // One PATCH-shaped call, one transaction; the handler rejects a half-supplied spec group.
                    extras.update(new TransferExtraUseCase.Update(existing.id(), title,
                            title == null ? null : description,
                            row.length(), row.width(), row.height(), row.paxValue(), row.active()));
                    return false;
                }
                if (row.title().isEmpty()) {
                    throw new IllegalArgumentException("a title is required to create a transfer extra");
                }
                UUID id = extras.create(new TransferExtraUseCase.Create(
                        new Translated<>(row.title()),
                        row.description().isEmpty() ? null : new Translated<>(row.description()),
                        orZero(row.length()), orZero(row.width()), orZero(row.height()), orZero(row.paxValue())));
                if (Boolean.TRUE.equals(row.active())) {
                    extras.update(new TransferExtraUseCase.Update(id, null, null, null, null, null, null, true));
                }
                return true;
            });
        }
        return report.response();
    }

    @PostMapping(path = "/review-points/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importReviewPoints(@RequestPart("file") MultipartFile file, @AuthenticationPrincipal Jwt admin) {
        TransferRefExcel.Parsed<TransferRefExcel.ReviewPointRow> parsed =
                parse(file, TransferRefExcel::parseReviewPoints);
        Map<String, TransferReviewPointView.Detail> bySlug = allReviewPoints().stream()
                .collect(Collectors.toMap(TransferReviewPointView.Detail::slug, Function.identity()));

        Report report = new Report(parsed.errors());
        for (TransferRefExcel.ReviewPointRow row : parsed.rows()) {
            report.apply(row.row(), row.slug(), () -> {
                TransferReviewPointView.Detail existing = row.slug() == null ? null : bySlug.get(row.slug());
                if (existing != null) {
                    // One PATCH-shaped call, one transaction — routes stay untouched (null).
                    reviewPoints.update(new TransferReviewPointUseCase.Update(existing.id(),
                            row.label().isEmpty() ? null : new Translated<>(row.label()),
                            row.icon(), null, row.sortOrder(), row.active()));
                    return false;
                }
                UUID id = reviewPoints.create(new TransferReviewPointUseCase.Create(
                        new Translated<>(row.label()), row.icon(), List.of(),
                        row.sortOrder() == null ? 0 : row.sortOrder(), createdBy(admin)));
                if (Boolean.TRUE.equals(row.active())) {
                    reviewPoints.update(new TransferReviewPointUseCase.Update(id, null, null, null, null, true));
                }
                return true;
            });
        }
        return report.response();
    }

    // ── shared plumbing (mirrors ExcursionRefExcelController) ─────────────────────────────────────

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

        Report(List<TransferRefExcel.RowError> parseErrors) {
            for (TransferRefExcel.RowError error : parseErrors) {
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
        TransferRefExcel.Parsed<R> parse(java.io.InputStream in) throws IOException;
    }

    private static <R> TransferRefExcel.Parsed<R> parse(MultipartFile file, Parser<R> parser) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("No file uploaded");
        }
        try {
            return parser.parse(file.getInputStream());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static VehicleCategory category(String value) {
        try {
            return VehicleCategory.valueOf(value.strip().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_'));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("invalid category '" + value + "' (expected one of "
                    + Arrays.toString(VehicleCategory.values()) + ")");
        }
    }

    private static double orZero(Double value) {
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
