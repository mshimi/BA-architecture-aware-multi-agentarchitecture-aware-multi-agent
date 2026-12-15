package com.example.demo.excursionref.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.excursionref.BookingFieldUseCase;
import com.example.demo.excursionref.CategoryUseCase;
import com.example.demo.excursionref.CategoryView;
import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.InfoItemUseCase;
import com.example.demo.excursionref.InfoType;
import com.example.demo.excursionref.ReviewPointUseCase;
import com.example.demo.excursionref.TagUseCase;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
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
 * Round-trips every reference type through the Excel controller: seed one row each via the use cases,
 * export the sheet, re-import the identical bytes (→ everything matches by slug / code / id and counts
 * as UPDATED), and prove a sheet-only row is CREATED. All languages ride along — the German translations
 * must survive the round trip.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
@Transactional
class ExcursionRefExcelRoundTripTest {

    @Autowired
    ExcursionRefExcelController controller;

    @Autowired
    ExcursionRefQueries queries;

    @Autowired
    CategoryUseCase categories;
    @Autowired
    TagUseCase tags;
    @Autowired
    InfoItemUseCase infoItems;
    @Autowired
    ReviewPointUseCase reviewPoints;
    @Autowired
    BookingFieldUseCase bookingFields;

    private static final Jwt ADMIN = Jwt.withTokenValue("test")
            .header("alg", "none")
            .subject("test-admin")
            .claim("email", "admin@test.local")
            .build();

    private static Translated<String> text(String english, String german) {
        return new Translated<>(Map.of(Language.ENGLISH, english, Language.GERMAN, german));
    }

    private static MockMultipartFile upload(byte[] workbook) {
        return new MockMultipartFile("file", "import.xlsx", ExcursionRefExcel.contentType(), workbook);
    }

    @Test
    void everyTypeRoundTripsAsAnUpdateAndSheetOnlyRowsCreate() {
        categories.create(new CategoryUseCase.Create(text("Diving Trips", "Tauchausflüge"), 3, null, "seed"));
        tags.create(new TagUseCase.Create(text("family friendly", "familienfreundlich"), "seed"));
        infoItems.create(new InfoItemUseCase.Create(text("Towels included", "Handtücher inklusive"),
                InfoType.INCLUSION, 1, "seed"));
        reviewPoints.create(new ReviewPointUseCase.Create(text("Boat quality", "Bootsqualität"), "boat", 2, "seed"));
        bookingFields.create(new BookingFieldUseCase.Create(text("Shoe size", "Schuhgröße"), null, null,
                BookingFieldType.SELECT, List.of("36", "37"), null, 1, "seed"));

        // Export each sheet and feed the identical bytes straight back: every row must match its
        // existing aggregate (slug / code / id) and come back UPDATED — nothing duplicated, nothing lost.
        assertRoundTrip(controller.importCategories(upload(body(controller.exportCategories().getBody())), ADMIN));
        assertRoundTrip(controller.importTags(upload(body(controller.exportTags().getBody())), ADMIN));
        assertRoundTrip(controller.importInfoItems(upload(body(controller.exportInfoItems().getBody())), ADMIN));
        assertRoundTrip(controller.importReviewPoints(upload(body(controller.exportReviewPoints().getBody())), ADMIN));
        assertRoundTrip(controller.importBookingFields(upload(body(controller.exportBookingFields().getBody())), ADMIN));

        // The German name must have survived the category round trip (all languages, not just English).
        CategoryView.Detail diving = queries.searchCategories(
                        new com.example.demo.excursionref.ExcursionRefSearch.Category(null, null, null, false, 0, 100), true)
                .items().stream().map(CategoryView.Detail.class::cast)
                .filter(detail -> detail.slug().equals("diving-trips"))
                .findFirst().orElseThrow();
        assertThat(diving.name().raw()).containsEntry(Language.GERMAN, "Tauchausflüge");

        // A sheet-only row (unknown slug) is created — with its translations and state applied.
        byte[] sheetWithNewRow;
        try {
            sheetWithNewRow = ExcursionRefExcel.exportCategories(List.of(new CategoryView.Detail(
                    java.util.UUID.randomUUID(), "quad-safaris", true, 9, null,
                    text("Quad Safaris", "Quad-Safaris"))));
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
        ExcursionRefExcelController.ImportResponse created = controller.importCategories(upload(sheetWithNewRow), ADMIN);
        assertThat(created.created()).isEqualTo(1);
        assertThat(created.skipped()).isZero();

        CategoryView.Detail quads = queries.searchCategories(
                        new com.example.demo.excursionref.ExcursionRefSearch.Category(null, null, null, false, 0, 100), true)
                .items().stream().map(CategoryView.Detail.class::cast)
                .filter(detail -> detail.slug().equals("quad-safaris"))
                .findFirst().orElseThrow();
        assertThat(quads.active()).as("active column applied on create").isTrue();
        assertThat(quads.sortOrder()).isEqualTo(9);
        assertThat(quads.name().raw()).containsEntry(Language.GERMAN, "Quad-Safaris");
    }

    private static byte[] body(byte[] bytes) {
        assertThat(bytes).isNotEmpty();
        return bytes;
    }

    private static void assertRoundTrip(ExcursionRefExcelController.ImportResponse response) {
        assertThat(response.skipped()).as("no row may be skipped on a straight re-import").isZero();
        assertThat(response.created()).as("re-importing an export must never duplicate").isZero();
        assertThat(response.updated()).isEqualTo(1);
    }
}
