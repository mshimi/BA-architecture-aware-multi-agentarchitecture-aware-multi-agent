package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.application.live.LiveExcursionFactory;
import com.example.demo.catalog.internal.application.usecases.live.CurateSocialProofUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.live.SocialProof;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.inputs.Email;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The social-proof curation store end to end: the admin endpoint upserts the figures, and — the motivating
 * regression — every (re)compute of the live projection re-reads them through
 * {@link LiveExcursionFactory#socialProofFor}, so curated numbers survive the projection row being re-minted
 * (they used to live only on the row and die with it).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SocialProofCurationIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    EntityManager em;

    @Autowired
    CurateSocialProofUseCase curate;

    @Autowired
    LiveExcursionFactory factory;

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B builder) {
        return builder.header("Authorization", "Bearer " + tokenService.issue(new AuthenticatedUser(
                        UUID.randomUUID(), new Email("a@example.com"), "A", Role.ADMIN, null, false)))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private UUID seedExcursion(String title) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, title)),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return excursion.id();
    }

    @Test
    void everyRecomputeReadsTheCuratedFiguresFromTheStore() {
        UUID id = seedExcursion("Curated Cruise");

        // Uncurated: the factory assembles zeroes — nothing invented.
        SocialProof before = factory.socialProofFor(id);
        assertThat(before.fakeBookingCount()).isZero();
        assertThat(before.fakeAverageRating()).isNull();

        curate.execute(new CurateSocialProofUseCase.Command(id, 250, 40, new BigDecimal("4.7"),
                UUID.randomUUID()));

        // The same call every mint AND refresh goes through — curated figures land on any future row,
        // which is exactly why re-minting the projection cannot lose them anymore.
        SocialProof after = factory.socialProofFor(id);
        assertThat(after.fakeBookingCount()).isEqualTo(250);
        assertThat(after.fakeReviewCount()).isEqualTo(40);
        assertThat(after.fakeAverageRating()).isEqualByComparingTo("4.70");

        // Re-curating updates the one row rather than stacking a second.
        curate.execute(new CurateSocialProofUseCase.Command(id, 300, 40, null, UUID.randomUUID()));
        SocialProof updated = factory.socialProofFor(id);
        assertThat(updated.fakeBookingCount()).isEqualTo(300);
        assertThat(updated.fakeAverageRating()).isNull();
    }

    @Test
    void theEndpointRoundTripsTheCuration() throws Exception {
        UUID id = seedExcursion("Endpoint Cruise");

        mockMvc.perform(asAdmin(get("/api/admin/excursions/" + id + "/social-proof")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fakeBookingCount").value(0))
                .andExpect(jsonPath("$.updatedAt").isEmpty());

        mockMvc.perform(asAdmin(put("/api/admin/excursions/" + id + "/social-proof"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fakeBookingCount":120,"fakeReviewCount":30,"fakeAverageRating":"4.5"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fakeBookingCount").value(120))
                .andExpect(jsonPath("$.fakeAverageRating").value(4.5));

        mockMvc.perform(asAdmin(get("/api/admin/excursions/" + id + "/social-proof")))
                .andExpect(jsonPath("$.fakeBookingCount").value(120))
                .andExpect(jsonPath("$.fakeReviewCount").value(30));
    }

    @Test
    void anUnknownExcursionCannotBeCurated() throws Exception {
        mockMvc.perform(asAdmin(put("/api/admin/excursions/" + UUID.randomUUID() + "/social-proof"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fakeBookingCount":1,"fakeReviewCount":1,"fakeAverageRating":null}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void nonsenseFiguresAreRefused() throws Exception {
        UUID id = seedExcursion("Strict Cruise");

        mockMvc.perform(asAdmin(put("/api/admin/excursions/" + id + "/social-proof"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fakeBookingCount":-1,"fakeReviewCount":0,"fakeAverageRating":null}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(asAdmin(put("/api/admin/excursions/" + id + "/social-proof"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fakeBookingCount":0,"fakeReviewCount":0,"fakeAverageRating":"5.1"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
