package com.example.demo.geography.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.geography.ImportLocationsUseCase.Row;
import com.example.demo.geography.ImportLocationsUseCase.Status;
import com.example.demo.geography.LocationType;
import com.example.demo.geography.internal.web.LocationExcelParser.ParseResult;
import com.example.demo.language.Language;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class LocationExcelParserTest {

    /** Build an .xlsx in memory: first row is the header, the rest are data (nulls become blank cells). */
    private static byte[] workbook(String[] header, Object[]... rows) throws IOException {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Locations");
            var headerRow = sheet.createRow(0);
            for (int c = 0; c < header.length; c++) {
                headerRow.createCell(c).setCellValue(header[c]);
            }
            for (int r = 0; r < rows.length; r++) {
                var dataRow = sheet.createRow(r + 1);
                Object[] cells = rows[r];
                for (int c = 0; c < cells.length; c++) {
                    Object value = cells[c];
                    if (value == null) {
                        continue;
                    }
                    if (value instanceof Number number) {
                        dataRow.createCell(c).setCellValue(number.doubleValue());
                    } else {
                        dataRow.createCell(c).setCellValue(value.toString());
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static ParseResult parse(byte[] bytes) throws IOException {
        return LocationExcelParser.parse(new ByteArrayInputStream(bytes));
    }

    @Test
    void mapsLanguageColumnsByCodeEnglishNameAndLabel() throws IOException {
        byte[] bytes = workbook(
                new String[] {"en", "German", "Name (Russian)", "Type"},
                new Object[] {"Hotel A", "Hotel A DE", "Отель А", "HOTEL"});

        ParseResult result = parse(bytes);

        assertThat(result.errors()).isEmpty();
        assertThat(result.rows()).hasSize(1);
        Row row = result.rows().getFirst();
        assertThat(row.name().getExact(Language.ENGLISH)).contains("Hotel A");
        assertThat(row.name().getExact(Language.GERMAN)).contains("Hotel A DE");
        assertThat(row.name().getExact(Language.RUSSIAN)).contains("Отель А");
        assertThat(row.type()).isEqualTo(LocationType.HOTEL);
        assertThat(row.rowNumber()).isEqualTo(2);
    }

    @Test
    void extractsCoordinatesAddressAndPhone() throws IOException {
        byte[] bytes = workbook(
                new String[] {"Name (English)", "Type", "Latitude", "Longitude", "Address", "Phone"},
                new Object[] {"Nile Palace", "hotel", 27.2579, 33.8116, "Corniche Rd", "+20 65 123"});

        Row row = parse(bytes).rows().getFirst();

        assertThat(row.type()).isEqualTo(LocationType.HOTEL); // case-insensitive
        assertThat(row.latitude()).isEqualTo(27.2579);
        assertThat(row.longitude()).isEqualTo(33.8116);
        assertThat(row.address()).isEqualTo("Corniche Rd");
        assertThat(row.phone()).isEqualTo("+20 65 123");
    }

    @Test
    void reportsMissingType() throws IOException {
        byte[] bytes = workbook(
                new String[] {"Name (English)", "Type"},
                new Object[] {"No Type Here", null});

        ParseResult result = parse(bytes);

        assertThat(result.rows()).isEmpty();
        assertThat(result.errors()).singleElement()
                .satisfies(o -> {
                    assertThat(o.status()).isEqualTo(Status.SKIPPED);
                    assertThat(o.reason()).contains("missing type");
                });
    }

    @Test
    void reportsInvalidType() throws IOException {
        byte[] bytes = workbook(
                new String[] {"Name (English)", "Type"},
                new Object[] {"Castle", "CASTLE"});

        assertThat(parse(bytes).errors().getFirst().reason()).contains("invalid type 'CASTLE'");
    }

    @Test
    void reportsOutOfRangeLatitude() throws IOException {
        byte[] bytes = workbook(
                new String[] {"Name (English)", "Type", "Latitude", "Longitude"},
                new Object[] {"Off Map", "HOTEL", 200.0, 33.0});

        assertThat(parse(bytes).errors().getFirst().reason()).contains("out of range");
    }

    @Test
    void reportsOneCoordinateWithoutTheOther() throws IOException {
        byte[] bytes = workbook(
                new String[] {"Name (English)", "Type", "Latitude", "Longitude"},
                new Object[] {"Half Point", "HOTEL", 27.0, null});

        assertThat(parse(bytes).errors().getFirst().reason()).contains("provided together");
    }

    @Test
    void reportsNonNumericLatitude() throws IOException {
        byte[] bytes = workbook(
                new String[] {"Name (English)", "Type", "Latitude", "Longitude"},
                new Object[] {"Bad Coord", "HOTEL", "north", "33.0"});

        assertThat(parse(bytes).errors().getFirst().reason()).contains("invalid latitude");
    }

    @Test
    void ignoresFullyBlankRows() throws IOException {
        byte[] bytes = workbook(
                new String[] {"Name (English)", "Type"},
                new Object[] {"Real One", "HOTEL"},
                new Object[] {null, null});

        ParseResult result = parse(bytes);

        assertThat(result.rows()).hasSize(1);
        assertThat(result.errors()).isEmpty();
    }

    @Test
    void requiresAtLeastOneLanguageColumn() throws IOException {
        byte[] bytes = workbook(new String[] {"Type", "Latitude"});

        assertThatThrownBy(() -> parse(bytes))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("language");
    }

    @Test
    void requiresATypeColumn() throws IOException {
        byte[] bytes = workbook(new String[] {"Name (English)", "Address"});

        assertThatThrownBy(() -> parse(bytes))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Type");
    }

    @Test
    void rejectsANonXlsxFile() {
        byte[] notAnXlsx = "this is definitely not a spreadsheet".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> parse(notAnXlsx))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void templateRoundTripsBackToAValidRow() throws IOException {
        byte[] template = LocationExcelParser.template(List.of(Language.ENGLISH, Language.GERMAN));

        ParseResult result = parse(template);

        assertThat(result.errors()).isEmpty();
        assertThat(result.rows()).singleElement().satisfies(row -> {
            assertThat(row.name().getExact(Language.ENGLISH)).contains("Nile Palace Hotel");
            assertThat(row.name().getExact(Language.GERMAN)).isPresent();
            assertThat(row.type()).isEqualTo(LocationType.HOTEL);
            assertThat(row.latitude()).isNotNull();
            assertThat(row.longitude()).isNotNull();
            assertThat(row.address()).isNotBlank();
            assertThat(row.phone()).isNotBlank();
        });
    }
}
