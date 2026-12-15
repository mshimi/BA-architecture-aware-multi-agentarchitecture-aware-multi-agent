package com.example.demo.geography;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web tests for the area-scoped bulk location import over {@code /api/admin/areas/{areaId}/locations}:
 * gating, partial-success import (created / skipped-with-reason), and the .xlsx template download.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AreaLocationsImportControllerTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    CountryUseCase countryUseCase;

    @Autowired
    CityUseCase cityUseCase;

    @Autowired
    AreaUseCase areaUseCase;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("admin@example.com"), "Admin", role, null, false));
    }

    private <B extends org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B b) {
        return b.header("Authorization", "Bearer " + tokenFor(Role.ADMIN))
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    private UUID downtownArea() {
        UUID countryId = countryUseCase.create(new CountryUseCase.Create(
                "EG", new Translated<>(Map.of(Language.ENGLISH, "Egypt")), null, "tester"));
        UUID cityId = cityUseCase.create(new CityUseCase.Create(
                countryId, new Translated<>(Map.of(Language.ENGLISH, "Cairo")), 0, "Africa/Cairo",
                Polygon.box(27.0, 33.0, 27.5, 33.9), null, "tester"));
        return areaUseCase.create(new AreaUseCase.Create(cityId, "Downtown", 0,
                Polygon.box(27.1, 33.1, 27.2, 33.2), "tester"));
    }

    private static byte[] sampleWorkbook() throws IOException {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Locations");
            String[] header = {"Name (English)", "Name (German)", "Type", "Latitude", "Longitude", "Address", "Phone"};
            var headerRow = sheet.createRow(0);
            for (int c = 0; c < header.length; c++) {
                headerRow.createCell(c).setCellValue(header[c]);
            }
            // Valid row.
            var r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("Marina Hotel");
            r1.createCell(1).setCellValue("Marina Hotel DE");
            r1.createCell(2).setCellValue("HOTEL");
            r1.createCell(3).setCellValue(27.25);
            r1.createCell(4).setCellValue(33.81);
            r1.createCell(5).setCellValue("Corniche Rd");
            r1.createCell(6).setCellValue("+20 65 123");
            // Duplicate English name â†’ same slug â†’ skipped.
            var r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("Marina Hotel");
            r2.createCell(2).setCellValue("RESTAURANT");
            // Invalid type â†’ parse-skipped.
            var r3 = sheet.createRow(3);
            r3.createCell(0).setCellValue("Mystery Place");
            r3.createCell(2).setCellValue("CASTLE");
            wb.write(out);
            return out.toByteArray();
        }
    }

    @Test
    void importsValidRowsAndReportsSkips() throws Exception {
        UUID areaId = downtownArea();
        MockMultipartFile file = new MockMultipartFile("file", "locations.xlsx", XLSX, sampleWorkbook());

        mockMvc.perform(asAdmin(multipart("/api/admin/areas/{areaId}/locations/import", areaId)).file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.skipped").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.results.length()").value(3));

        // The one valid row was persisted under the area.
        mockMvc.perform(get("/api/admin/locations?areaId=" + areaId).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].slug").value("marina-hotel"));
    }

    @Test
    void downloadsTheXlsxTemplate() throws Exception {
        UUID areaId = downtownArea();
        mockMvc.perform(get("/api/admin/areas/{areaId}/locations/import/template", areaId)
                        .header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andExpect(header().string("Content-Type", XLSX));
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        UUID areaId = downtownArea();
        mockMvc.perform(get("/api/admin/areas/{areaId}/locations/import/template", areaId)
                        .header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }
}
