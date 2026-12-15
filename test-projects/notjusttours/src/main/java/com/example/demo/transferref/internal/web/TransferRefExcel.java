package com.example.demo.transferref.internal.web;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.transferref.TransferExtraView;
import com.example.demo.transferref.TransferReviewPointView;
import com.example.demo.transferref.VehicleView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Reads and writes the transfer-reference spreadsheets (.xlsx) — one sheet per reference type, with one
 * column per {@link Language} for every translatable field, so a workbook always round-trips ALL
 * languages. The transferref twin of {@code excursionref}'s {@code ExcursionRefExcel} (the two modules
 * deliberately mirror each other; a shared reference-type toolkit is tracked as the Q1 consolidation).
 * Header matching is case- and punctuation-insensitive, parsing is tolerant (a structurally-broken cell
 * is reported per row, never fatal), and blank trailing rows are ignored.
 *
 * <p>Import rows are raw sheet values — matching against existing rows and the use-case calls happen in
 * {@link TransferRefExcelController}, which owns the upsert semantics.
 */
final class TransferRefExcel {

    private static final DataFormatter FORMATTER = new DataFormatter(Locale.ROOT);
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private TransferRefExcel() {
    }

    static String contentType() {
        return XLSX;
    }

    // ── raw import rows ───────────────────────────────────────────────────────────────────────────

    record VehicleRow(int row, String id, String make, String model, String category, Boolean active) {
    }

    record ExtraRow(int row, String id, Double length, Double width, Double height, Double paxValue,
                    Map<Language, String> title, Map<Language, String> description, Boolean active) {
    }

    record ReviewPointRow(int row, String slug, String icon, Map<Language, String> label, Boolean active,
                          Integer sortOrder) {
    }

    /** A structurally-unreadable cell (bad boolean / number): reported per row, never fatal. */
    record RowError(int row, String message) {
    }

    record Parsed<R>(List<R> rows, List<RowError> errors) {
    }

    // ── export ────────────────────────────────────────────────────────────────────────────────────

    static byte[] exportVehicles(List<VehicleView.Admin> items) throws IOException {
        return export("Vehicles", items, List.of(
                        col("Id", vehicle -> vehicle.id().toString()),
                        col("Make", VehicleView.Admin::make),
                        col("Model", VehicleView.Admin::model),
                        col("Category", vehicle -> vehicle.category().name()),
                        col("Active", VehicleView.Admin::active)),
                Map.of());
    }

    static byte[] exportExtras(List<TransferExtraView> items) throws IOException {
        Map<String, Function<TransferExtraView, Translated<String>>> translated = new LinkedHashMap<>();
        translated.put("Title", TransferExtraView::title);
        translated.put("Description", TransferExtraView::description);
        return export("Transfer extras", items, List.of(
                        col("Id", extra -> extra.id().toString()),
                        col("Length", TransferExtraView::length),
                        col("Width", TransferExtraView::width),
                        col("Height", TransferExtraView::height),
                        col("Pax value", TransferExtraView::paxValue),
                        col("Active", TransferExtraView::active)),
                translated);
    }

    static byte[] exportReviewPoints(List<TransferReviewPointView.Detail> items) throws IOException {
        return export("Review points", items, List.of(
                        col("Slug", TransferReviewPointView.Detail::slug),
                        col("Icon", TransferReviewPointView.Detail::iconKey),
                        col("Active", TransferReviewPointView.Detail::active),
                        col("Sort order", TransferReviewPointView.Detail::sortOrder)),
                Map.of("Label", TransferReviewPointView.Detail::label));
    }

    private record FixedCol<T>(String header, Function<T, Object> value) {
    }

    private static <T> FixedCol<T> col(String header, Function<T, Object> value) {
        return new FixedCol<>(header, value);
    }

    /** One sheet: the fixed columns, then one column per translated field × {@link Language}. */
    private static <T> byte[] export(String sheetName, List<T> items, List<FixedCol<T>> fixed,
                                     Map<String, Function<T, Translated<String>>> translated) throws IOException {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(sheetName);
            CellStyle headerStyle = boldStyle(workbook);

            Row header = sheet.createRow(0);
            int c = 0;
            for (FixedCol<T> column : fixed) {
                headerCell(header, c, column.header(), headerStyle);
                sheet.setColumnWidth(c, 256 * 18);
                c++;
            }
            for (String field : translated.keySet()) {
                for (Language language : Language.values()) {
                    headerCell(header, c, field + " (" + language.nameEnglish() + ")", headerStyle);
                    sheet.setColumnWidth(c, 256 * 24);
                    c++;
                }
            }

            int r = 1;
            for (T item : items) {
                Row row = sheet.createRow(r++);
                int cc = 0;
                for (FixedCol<T> column : fixed) {
                    write(row.createCell(cc++), column.value().apply(item));
                }
                for (Function<T, Translated<String>> field : translated.values()) {
                    Translated<String> value = field.apply(item);
                    Map<Language, String> raw = value == null ? Map.of() : value.raw();
                    for (Language language : Language.values()) {
                        String text = raw.get(language);
                        if (text != null) {
                            row.createCell(cc).setCellValue(text);
                        }
                        cc++;
                    }
                }
            }

            sheet.createFreezePane(0, 1);
            workbook.write(out);
            return out.toByteArray();
        }
    }

    private static void write(Cell cell, Object value) {
        switch (value) {
            case null -> { /* leave blank */ }
            case Boolean bool -> cell.setCellValue(bool);
            case Integer number -> cell.setCellValue(number);
            case Double number -> cell.setCellValue(number);
            default -> cell.setCellValue(String.valueOf(value));
        }
    }

    // ── import ────────────────────────────────────────────────────────────────────────────────────

    static Parsed<VehicleRow> parseVehicles(InputStream in) throws IOException {
        return parse(in, (row, columns, errors) -> new VehicleRow(rowNumber(row),
                text(row, columns.fixed().get("id")),
                text(row, columns.fixed().get("make")),
                text(row, columns.fixed().get("model")),
                text(row, columns.fixed().get("category")),
                bool(row, columns.fixed().get("active"), errors)));
    }

    static Parsed<ExtraRow> parseExtras(InputStream in) throws IOException {
        return parse(in, (row, columns, errors) -> new ExtraRow(rowNumber(row),
                text(row, columns.fixed().get("id")),
                decimal(row, columns.fixed().get("length"), errors),
                decimal(row, columns.fixed().get("width"), errors),
                decimal(row, columns.fixed().get("height"), errors),
                decimal(row, columns.fixed().get("pax value"), errors),
                translations(row, columns, "title"),
                translations(row, columns, "description"),
                bool(row, columns.fixed().get("active"), errors)));
    }

    static Parsed<ReviewPointRow> parseReviewPoints(InputStream in) throws IOException {
        return parse(in, (row, columns, errors) -> new ReviewPointRow(rowNumber(row),
                text(row, columns.fixed().get("slug")),
                text(row, columns.fixed().get("icon")),
                translations(row, columns, "label"),
                bool(row, columns.fixed().get("active"), errors),
                integer(row, columns.fixed().get("sort order"), errors)));
    }

    private interface RowReader<R> {
        R read(Row row, Columns columns, List<RowError> errors);
    }

    private static <R extends Record> Parsed<R> parse(InputStream in, RowReader<R> reader) throws IOException {
        try (Workbook workbook = new XSSFWorkbook(in)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new IllegalArgumentException("The spreadsheet has no sheets");
            }
            Sheet sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(sheet.getFirstRowNum());
            if (header == null) {
                throw new IllegalArgumentException("The spreadsheet has no header row");
            }
            Columns columns = mapColumns(header);

            List<R> rows = new ArrayList<>();
            List<RowError> errors = new ArrayList<>();
            for (int r = header.getRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null || isBlank(row)) {
                    continue;
                }
                int before = errors.size();
                R parsed = reader.read(row, columns, errors);
                if (errors.size() == before) {
                    rows.add(parsed); // structurally sound; semantic checks happen in the controller
                }
            }
            return new Parsed<>(rows, errors);
        } catch (org.apache.poi.ooxml.POIXMLException | org.apache.poi.util.RecordFormatException ex) {
            throw new IllegalArgumentException("Not a valid .xlsx spreadsheet", ex);
        }
    }

    // ── header mapping ────────────────────────────────────────────────────────────────────────────

    /**
     * {@code fixed}: normalized fixed-header → column. {@code translated}: field prefix → (Language → column),
     * matched as {@code "<field> (<English name>)"} or {@code "<field> <iso code>"}, normalized.
     */
    private record Columns(Map<String, Integer> fixed, Map<String, Map<Language, Integer>> translated) {
    }

    private static final Map<String, Language> LANGUAGE_SUFFIXES = buildLanguageSuffixes();

    private static Columns mapColumns(Row header) {
        Map<String, Integer> fixed = new HashMap<>();
        Map<String, Map<Language, Integer>> translated = new HashMap<>();
        for (int c = header.getFirstCellNum(); c < header.getLastCellNum(); c++) {
            String key = normalize(text(header, c));
            if (key.isEmpty()) {
                continue;
            }
            boolean matchedLanguage = false;
            for (Map.Entry<String, Language> suffix : LANGUAGE_SUFFIXES.entrySet()) {
                if (key.endsWith(" " + suffix.getKey())) {
                    String field = key.substring(0, key.length() - suffix.getKey().length() - 1).trim();
                    if (!field.isEmpty()) {
                        translated.computeIfAbsent(field, ignored -> new EnumMap<>(Language.class))
                                .putIfAbsent(suffix.getValue(), c);
                        matchedLanguage = true;
                        break;
                    }
                }
            }
            if (!matchedLanguage) {
                fixed.putIfAbsent(key, c);
            }
        }
        return new Columns(fixed, translated);
    }

    private static Map<String, Language> buildLanguageSuffixes() {
        Map<String, Language> map = new HashMap<>();
        for (Language language : Language.values()) {
            map.putIfAbsent(normalize(language.nameEnglish()), language);
            map.putIfAbsent(normalize(language.code()), language);
        }
        return map;
    }

    private static Map<Language, String> translations(Row row, Columns columns, String field) {
        Map<Language, Integer> perLanguage = columns.translated().get(field);
        if (perLanguage == null) {
            return Map.of();
        }
        Map<Language, String> values = new EnumMap<>(Language.class);
        perLanguage.forEach((language, column) -> {
            String value = text(row, column);
            if (value != null) {
                values.put(language, value);
            }
        });
        return values;
    }

    // ── cell reading ──────────────────────────────────────────────────────────────────────────────

    private static int rowNumber(Row row) {
        return row.getRowNum() + 1; // 1-based, matching what the admin sees in Excel
    }

    private static boolean isBlank(Row row) {
        for (int c = row.getFirstCellNum(); c >= 0 && c < row.getLastCellNum(); c++) {
            if (text(row, c) != null) {
                return false;
            }
        }
        return true;
    }

    private static String text(Row row, Integer column) {
        if (column == null) {
            return null;
        }
        Cell cell = row.getCell(column, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        if (cell == null) {
            return null;
        }
        String value = FORMATTER.formatCellValue(cell).strip();
        return value.isEmpty() ? null : value;
    }

    private static Boolean bool(Row row, Integer column, List<RowError> errors) {
        String value = text(row, column);
        if (value == null) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "yes", "y", "1", "x", "active" -> true;
            case "false", "no", "n", "0", "inactive" -> false;
            default -> {
                errors.add(new RowError(rowNumber(row), "unreadable active value '" + value + "'"));
                yield null;
            }
        };
    }

    private static Integer integer(Row row, Integer column, List<RowError> errors) {
        String value = text(row, column);
        if (value == null) {
            return null;
        }
        try {
            return (int) Math.round(Double.parseDouble(value.replace(',', '.')));
        } catch (NumberFormatException ex) {
            errors.add(new RowError(rowNumber(row), "unreadable sort order '" + value + "'"));
            return null;
        }
    }

    private static Double decimal(Row row, Integer column, List<RowError> errors) {
        String value = text(row, column);
        if (value == null) {
            return null;
        }
        try {
            return Double.parseDouble(value.replace(',', '.'));
        } catch (NumberFormatException ex) {
            errors.add(new RowError(rowNumber(row), "unreadable number '" + value + "'"));
            return null;
        }
    }

    private static String normalize(String raw) {
        return raw == null ? "" : raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static void headerCell(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private static CellStyle boldStyle(Workbook workbook) {
        Font font = workbook.createFont();
        font.setBold(true);
        CellStyle style = workbook.createCellStyle();
        style.setFont(font);
        return style;
    }
}
