package com.example.demo.shared.web;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.function.Function;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * The house .xlsx writer for flat exports: a bold frozen header row, one column definition per field, and
 * the download response with the right content type and attachment filename. Lifted from the generic core
 * that {@code TransferRefExcel}/{@code ExcursionRefExcel} each grew independently (their translated-column
 * machinery stays with them); new exports — reports, statements — should build on this instead of a third
 * copy.
 */
public final class ExcelWriter {

    private static final String CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private ExcelWriter() {
    }

    /** One column: a header and how to read the cell value off an item. */
    public record Col<T>(String header, Function<T, Object> value) {
    }

    public static <T> Col<T> col(String header, Function<T, Object> value) {
        return new Col<>(header, value);
    }

    /** A single-sheet workbook: bold frozen header, one row per item, columns autosized by a fixed width. */
    public static <T> byte[] sheet(String sheetName, List<T> items, List<Col<T>> cols) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(sheetName);
            CellStyle headerStyle = boldStyle(workbook);

            Row header = sheet.createRow(0);
            for (int c = 0; c < cols.size(); c++) {
                Cell cell = header.createCell(c);
                cell.setCellValue(cols.get(c).header());
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(c, 256 * 18);
            }

            int r = 1;
            for (T item : items) {
                Row row = sheet.createRow(r++);
                for (int c = 0; c < cols.size(); c++) {
                    write(row.createCell(c), cols.get(c).value().apply(item));
                }
            }

            sheet.createFreezePane(0, 1);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** The download response: attachment disposition + the xlsx media type. */
    public static ResponseEntity<byte[]> download(String filename, byte[] workbook) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(CONTENT_TYPE))
                .body(workbook);
    }

    public static String contentType() {
        return CONTENT_TYPE;
    }

    private static void write(Cell cell, Object value) {
        switch (value) {
            case null -> { /* leave blank */ }
            case Boolean bool -> cell.setCellValue(bool);
            case Integer number -> cell.setCellValue(number);
            case Long number -> cell.setCellValue(number);
            case Double number -> cell.setCellValue(number);
            case java.math.BigDecimal number -> cell.setCellValue(number.doubleValue());
            default -> cell.setCellValue(String.valueOf(value));
        }
    }

    private static CellStyle boldStyle(Workbook workbook) {
        Font font = workbook.createFont();
        font.setBold(true);
        CellStyle style = workbook.createCellStyle();
        style.setFont(font);
        return style;
    }
}
