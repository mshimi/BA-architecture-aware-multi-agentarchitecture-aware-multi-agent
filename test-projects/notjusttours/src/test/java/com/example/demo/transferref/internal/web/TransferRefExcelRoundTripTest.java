package com.example.demo.transferref.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.transferref.TransferExtraUseCase;
import com.example.demo.transferref.TransferExtraView;
import com.example.demo.transferref.TransferRefQueries;
import com.example.demo.transferref.TransferRefSearch;
import com.example.demo.transferref.TransferReviewPointUseCase;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transferref.VehicleUseCase;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;

/**
 * Round-trips the three transfer-reference types through the Excel controller: seed one row each via the
 * use cases, export the sheet, re-import the identical bytes (→ everything matches by id / slug and counts
 * as UPDATED), and prove a sheet-only row is CREATED. The German translations must survive the round trip.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
@Transactional
class TransferRefExcelRoundTripTest {

    @Autowired
    TransferRefExcelController controller;

    @Autowired
    TransferRefQueries queries;

    @Autowired
    VehicleUseCase vehicles;
    @Autowired
    TransferExtraUseCase extras;
    @Autowired
    TransferReviewPointUseCase reviewPoints;

    private static final Jwt ADMIN = Jwt.withTokenValue("test")
            .header("alg", "none")
            .subject("test-admin")
            .claim("email", "admin@test.local")
            .build();

    private static Translated<String> text(String english, String german) {
        return new Translated<>(Map.of(Language.ENGLISH, english, Language.GERMAN, german));
    }

    private static MockMultipartFile upload(byte[] workbook) {
        return new MockMultipartFile("file", "import.xlsx", TransferRefExcel.contentType(), workbook);
    }

    @Test
    void everyTypeRoundTripsAsAnUpdateAndSheetOnlyExtrasCreate() {
        vehicles.create(new VehicleUseCase.Create("Toyota", "Hiace", VehicleCategory.VAN));
        extras.create(new TransferExtraUseCase.Create(
                text("Child seat", "Kindersitz"), text("For ages 1-4", "Für 1-4 Jahre"), 45, 45, 65, 1));
        reviewPoints.create(new TransferReviewPointUseCase.Create(
                text("Punctuality", "Pünktlichkeit"), "clock", List.of(), 1, "seed"));

        assertRoundTrip(controller.importVehicles(upload(controller.exportVehicles().getBody())));
        assertRoundTrip(controller.importExtras(upload(controller.exportExtras().getBody())));
        assertRoundTrip(controller.importReviewPoints(upload(controller.exportReviewPoints().getBody()), ADMIN));

        // The German title survived the extras round trip (all languages, not just English).
        TransferExtraView childSeat = queries.searchExtras(
                        new TransferRefSearch.TransferExtra(null, null, null, false, 0, 100))
                .items().getFirst();
        assertThat(childSeat.title().raw()).containsEntry(Language.GERMAN, "Kindersitz");
        assertThat(childSeat.description().raw()).containsEntry(Language.GERMAN, "Für 1-4 Jahre");

        // A sheet-only extra (no id) is created with its translations, specs and state applied.
        byte[] sheetWithNewRow;
        try {
            sheetWithNewRow = TransferRefExcel.exportExtras(List.of(new TransferExtraView(
                    java.util.UUID.randomUUID(), text("Booster seat", "Sitzerhöhung"),
                    text("For ages 4-12", "Für 4-12 Jahre"), 40, 40, 25, 1, true)));
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
        TransferRefExcelController.ImportResponse created = controller.importExtras(upload(stripIds(sheetWithNewRow)));
        assertThat(created.skipped()).isZero();
        assertThat(created.created()).isEqualTo(1);

        boolean boosterExists = queries.searchExtras(
                        new TransferRefSearch.TransferExtra(null, null, null, false, 0, 100))
                .items().stream()
                .anyMatch(extra -> "Sitzerhöhung".equals(extra.title().raw().get(Language.GERMAN))
                        && extra.active());
        assertThat(boosterExists).as("sheet-only extra created active with German title").isTrue();
    }

    /** Blank the Id column so the rows read as a hand-authored sheet (no id ⇒ create). */
    private static byte[] stripIds(byte[] workbook) {
        try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(workbook));
             var out = new java.io.ByteArrayOutputStream()) {
            var sheet = wb.getSheetAt(0);
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                var row = sheet.getRow(r);
                if (row != null && row.getCell(0) != null) {
                    row.getCell(0).setBlank();
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }

    private static void assertRoundTrip(TransferRefExcelController.ImportResponse response) {
        assertThat(response.skipped()).as("no row may be skipped on a straight re-import").isZero();
        assertThat(response.created()).as("re-importing an export must never duplicate").isZero();
        assertThat(response.updated()).isEqualTo(1);
    }
}
