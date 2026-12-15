package com.example.demo.geography.internal.web;

import com.example.demo.geography.ImportLocationsUseCase;
import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Reads and writes the location-import spreadsheet (.xlsx). The name is <em>dynamic across all languages</em>:
 * a header is matched (case- and punctuation-insensitively) against every {@link Language} — by ISO code
 * ({@code en}), English name ({@code English}), or common labellings ({@code Name (English)}) — so a column
 * for any language is accepted. The fixed columns are {@code type} (required), {@code latitude},
 * {@code longitude}, {@code address} and {@code phone}. Parsing is tolerant: a structurally-invalid row
 * (missing/invalid type, malformed coordinates) becomes a reported {@code SKIPPED} outcome rather than
 * aborting the import; domain rules (English name required, unique slug) are applied later by the use case.
 */
final class LocationExcelParser {

    private static final DataFormatter FORMATTER = new DataFormatter(Locale.ROOT);
    private static final Map<String, Language> LANGUAGE_HEADERS = buildLanguageHeaders();

    /** Matches the import use case's per-call row ceiling (A5/W8). */
    static final int MAX_DATA_ROWS = 1_000;

    private LocationExcelParser() {
    }

    /** The parse result: the structurally-valid rows to import, and per-row parse errors already reported. */
    record ParseResult(List<ImportLocationsUseCase.Row> rows, List<ImportLocationsUseCase.Outcome> errors) {
    }

    /** Parse the first sheet of an uploaded .xlsx workbook. */
    static ParseResult parse(InputStream in) throws IOException {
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
            if (columns.languageColumns.isEmpty()) {
                throw new IllegalArgumentException(
                        "No language name columns found — add at least a 'Name (English)' column");
            }
            if (columns.typeColumn == null) {
                throw new IllegalArgumentException("No 'Type' column found");
            }

            List<ImportLocationsUseCase.Row> rows = new ArrayList<>();
            List<ImportLocationsUseCase.Outcome> errors = new ArrayList<>();
            int lastRow = sheet.getLastRowNum();
            for (int r = header.getRowNum() + 1; r <= lastRow; r++) {
                if (rows.size() + errors.size() >= MAX_DATA_ROWS) {
                    // Stop rather than parse an unbounded sheet into memory (W8) — the import use case
                    // enforces the same ceiling, so a bigger sheet could never land anyway.
                    throw new IllegalArgumentException("The sheet has more than " + MAX_DATA_ROWS
                            + " data rows — split the import into smaller files");
                }
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                readRow(row, columns).ifPresent(result -> {
                    if (result.row != null) {
                        rows.add(result.row);
                    } else {
                        errors.add(result.error);
                    }
                });
            }
            return new ParseResult(rows, errors);
        } catch (org.apache.poi.ooxml.POIXMLException
                 | org.apache.poi.util.RecordFormatException ex) {
            throw new IllegalArgumentException("Not a valid .xlsx spreadsheet", ex);
        }
    }

    /** One row's fate: either a parsed {@code row}, or an {@code error} outcome — never both (both null ⇒ blank row). */
    private record RowResult(ImportLocationsUseCase.Row row, ImportLocationsUseCase.Outcome error) {
    }

    private static Optional<RowResult> readRow(Row row, Columns columns) {
        int rowNumber = row.getRowNum() + 1; // 1-based, matching what the admin sees in Excel

        Map<Language, String> names = new EnumMap<>(Language.class);
        columns.languageColumns.forEach((col, language) -> {
            String value = text(row, col);
            if (value != null) {
                names.put(language, value);
            }
        });

        String typeText = text(row, columns.typeColumn);
        String address = text(row, columns.addressColumn);
        String phone = text(row, columns.phoneColumn);

        Double latitude;
        Double longitude;
        try {
            latitude = number(row, columns.latitudeColumn);
        } catch (NumberFormatException ex) {
            return Optional.of(error(rowNumber, "invalid latitude '" + text(row, columns.latitudeColumn) + "'"));
        }
        try {
            longitude = number(row, columns.longitudeColumn);
        } catch (NumberFormatException ex) {
            return Optional.of(error(rowNumber, "invalid longitude '" + text(row, columns.longitudeColumn) + "'"));
        }

        // A completely blank row (trailing rows Excel keeps around) is silently ignored.
        if (names.isEmpty() && typeText == null && address == null && phone == null
                && latitude == null && longitude == null) {
            return Optional.empty();
        }

        if (typeText == null) {
            return Optional.of(error(rowNumber, "missing type"));
        }
        LocationType type;
        try {
            type = LocationType.valueOf(typeText.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return Optional.of(error(rowNumber, "invalid type '" + typeText + "' (expected one of "
                    + java.util.Arrays.stream(LocationType.values()).map(Enum::name)
                            .collect(java.util.stream.Collectors.joining(", ")) + ")"));
        }

        if ((latitude == null) != (longitude == null)) {
            return Optional.of(error(rowNumber, "latitude and longitude must be provided together"));
        }
        // isFinite first: NaN compares false to everything, so a literal "NaN" cell used to pass (D1).
        if (latitude != null && (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                || latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180)) {
            return Optional.of(error(rowNumber, "coordinates out of range (lat -90..90, lng -180..180)"));
        }

        Translated<String> name = new Translated<>(names);
        return Optional.of(new RowResult(
                new ImportLocationsUseCase.Row(rowNumber, name, type, latitude, longitude, address, phone), null));
    }

    private static RowResult error(int rowNumber, String reason) {
        return new RowResult(null, ImportLocationsUseCase.Outcome.skipped(rowNumber, reason));
    }

    // --- header mapping -------------------------------------------------------------------------------

    private record Columns(Map<Integer, Language> languageColumns, Integer typeColumn, Integer latitudeColumn,
                           Integer longitudeColumn, Integer addressColumn, Integer phoneColumn) {
    }

    private static Columns mapColumns(Row header) {
        Map<Integer, Language> languageColumns = new HashMap<>();
        Integer typeColumn = null;
        Integer latitudeColumn = null;
        Integer longitudeColumn = null;
        Integer addressColumn = null;
        Integer phoneColumn = null;

        for (int c = header.getFirstCellNum(); c < header.getLastCellNum(); c++) {
            String key = normalize(text(header, c));
            if (key.isEmpty()) {
                continue;
            }
            switch (key) {
                case "type" -> typeColumn = firstNonNull(typeColumn, c);
                case "latitude", "lat" -> latitudeColumn = firstNonNull(latitudeColumn, c);
                case "longitude", "lng", "lon", "long" -> longitudeColumn = firstNonNull(longitudeColumn, c);
                case "address" -> addressColumn = firstNonNull(addressColumn, c);
                case "phone", "telephone", "tel", "phone number" -> phoneColumn = firstNonNull(phoneColumn, c);
                default -> {
                    Language language = LANGUAGE_HEADERS.get(key);
                    if (language != null) {
                        languageColumns.putIfAbsent(c, language);
                    }
                }
            }
        }
        return new Columns(languageColumns, typeColumn, latitudeColumn, longitudeColumn, addressColumn, phoneColumn);
    }

    private static Integer firstNonNull(Integer existing, int candidate) {
        return existing != null ? existing : candidate;
    }

    private static Map<String, Language> buildLanguageHeaders() {
        Map<String, Language> map = new HashMap<>();
        for (Language language : Language.values()) {
            String code = language.code();
            String english = language.nameEnglish().toLowerCase(Locale.ROOT);
            for (String form : List.of(
                    code, english,
                    "name " + code, "name " + english,
                    code + " name", english + " name")) {
                map.putIfAbsent(normalize(form), language);
            }
        }
        return map;
    }

    private static String normalize(String raw) {
        return raw == null ? "" : raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    // --- cell reading ---------------------------------------------------------------------------------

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

    private static Double number(Row row, Integer column) {
        if (column == null) {
            return null;
        }
        Cell cell = row.getCell(column, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            return cell.getNumericCellValue();
        }
        String value = FORMATTER.formatCellValue(cell).strip();
        if (value.isEmpty()) {
            return null;
        }
        return Double.parseDouble(value.replace(',', '.'));
    }

    // --- template generation --------------------------------------------------------------------------

    /**
     * Build a fresh .xlsx template whose header carries one column per given language (English first, marked
     * required) plus the fixed {@code Type / Latitude / Longitude / Address / Phone} columns and one sample row.
     */
    static byte[] template(List<Language> languages) throws IOException {
        List<Language> ordered = new ArrayList<>();
        ordered.add(Language.ENGLISH);
        languages.stream().filter(l -> l != Language.ENGLISH).forEach(ordered::add);

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Locations");
            CellStyle headerStyle = boldStyle(workbook);

            Row header = sheet.createRow(0);
            Row sample = sheet.createRow(1);
            int c = 0;
            for (Language language : ordered) {
                String label = "Name (" + language.nameEnglish() + ")" + (language == Language.ENGLISH ? " *" : "");
                headerCell(header, c, label, headerStyle);
                if (language == Language.ENGLISH) {
                    sample.createCell(c).setCellValue("Nile Palace Hotel");
                } else if (language == Language.GERMAN) {
                    sample.createCell(c).setCellValue("Nil-Palast Hotel");
                }
                sheet.setColumnWidth(c, 256 * 26);
                c++;
            }
            headerCell(header, c, "Type", headerStyle);
            sample.createCell(c).setCellValue("HOTEL");
            sheet.setColumnWidth(c, 256 * 16);
            c++;
            headerCell(header, c, "Latitude", headerStyle);
            sample.createCell(c).setCellValue(27.2579);
            sheet.setColumnWidth(c, 256 * 14);
            c++;
            headerCell(header, c, "Longitude", headerStyle);
            sample.createCell(c).setCellValue(33.8116);
            sheet.setColumnWidth(c, 256 * 14);
            c++;
            headerCell(header, c, "Address", headerStyle);
            sample.createCell(c).setCellValue("Corniche Rd, Hurghada");
            sheet.setColumnWidth(c, 256 * 30);
            c++;
            headerCell(header, c, "Phone", headerStyle);
            sample.createCell(c).setCellValue("+20 65 123 4567");
            sheet.setColumnWidth(c, 256 * 20);

            sheet.createFreezePane(0, 1);
            workbook.write(out);
            return out.toByteArray();
        }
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
