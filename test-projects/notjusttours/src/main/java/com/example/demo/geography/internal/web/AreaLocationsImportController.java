package com.example.demo.geography.internal.web;

import com.example.demo.geography.ImportLocationsUseCase;
import com.example.demo.language.Language;
import com.example.demo.language.LanguageQueries;
import com.example.demo.language.LanguageQueryInput;
import com.example.demo.language.LanguageView;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.web.ApiProblem;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin API for bulk-importing locations into a single area from an Excel (.xlsx) spreadsheet
 * ({@code /api/admin/areas/{areaId}/locations}; restricted to {@code ROLE_ADMIN}). Kept separate from
 * {@link com.example.demo.geography.internal.web.LocationAdminController} because it is keyed by the parent
 * area and speaks multipart. The name is dynamic across every configured language (one column per language);
 * the slug is auto-generated from the English name. Rows that fail validation are skipped and reported —
 * the rest still import (partial success).
 */
@RestController
@RequestMapping("/api/admin/areas/{areaId}/locations")
class AreaLocationsImportController {

    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /**
     * Module-level upload cap (W8): the app-wide 100 MB multipart limit is sized for media, and
     * {@code XSSFWorkbook} DOM-loads the whole workbook — POI's zip-bomb ratio check only rejects >100:1
     * expansion, so a large crafted sheet could demand multi-GB heap. A location sheet is a few hundred KB.
     */
    static final long MAX_UPLOAD_BYTES = 5 * 1024 * 1024;

    private final ImportLocationsUseCase importLocations;
    private final LanguageQueries languages;

    AreaLocationsImportController(ImportLocationsUseCase importLocations, LanguageQueries languages) {
        this.importLocations = importLocations;
        this.languages = languages;
    }

    /** Import the uploaded workbook's rows into {@code areaId}; returns a per-row report. */
    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importFromExcel(@PathVariable UUID areaId,
                                   @RequestPart("file") MultipartFile file,
                                   @CurrentAdmin UserRole.AdminRole admin) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("No file uploaded");
        }
        if (file.getSize() > MAX_UPLOAD_BYTES) {
            throw new IllegalArgumentException(
                    "The uploaded file exceeds the " + (MAX_UPLOAD_BYTES / (1024 * 1024)) + " MB import limit");
        }

        LocationExcelParser.ParseResult parsed;
        try {
            parsed = LocationExcelParser.parse(file.getInputStream());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }

        ImportLocationsUseCase.Result result = importLocations.importLocations(
                new ImportLocationsUseCase.Command(areaId, parsed.rows(), Admins.createdBy(admin)));

        List<ImportLocationsUseCase.Outcome> outcomes = new ArrayList<>(parsed.errors());
        outcomes.addAll(result.outcomes());
        outcomes.sort(Comparator.comparingInt(ImportLocationsUseCase.Outcome::row));

        int skipped = result.skipped() + parsed.errors().size();
        return new ImportResponse(result.created(), skipped, result.created() + skipped, outcomes);
    }

    /** Download a ready-to-fill .xlsx template — a column per configured language plus the fixed columns. */
    @GetMapping("/import/template")
    ResponseEntity<byte[]> template(@PathVariable UUID areaId) {
        List<Language> configured = languages.getAllLanguages(LanguageQueryInput.builder().build()).stream()
                .map(LanguageView::code)
                .toList();
        byte[] workbook;
        try {
            workbook = LocationExcelParser.template(configured);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"locations-import-template.xlsx\"")
                .contentType(MediaType.parseMediaType(XLSX_CONTENT_TYPE))
                .body(workbook);
    }

    /** A workbook POI could not open: a bad request, not a server fault — and never the POI stack trace. */
    @ExceptionHandler(UncheckedIOException.class)
    ResponseEntity<ProblemDetail> onIoError(UncheckedIOException ex) {
        return ApiProblem.response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "Could not read the uploaded file");
    }

    /** The import report returned to the admin UI. */
    record ImportResponse(int created, int skipped, int total, List<ImportLocationsUseCase.Outcome> results) {
    }
}
