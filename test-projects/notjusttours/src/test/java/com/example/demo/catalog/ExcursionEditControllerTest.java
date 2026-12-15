package com.example.demo.catalog;

import com.example.demo.media.TestImages;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.application.usecases.commercial.pricing.IntroducePriceRuleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.OpenScheduleUseCase;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.content.ItineraryStep;
import com.example.demo.catalog.internal.domain.excursion.media.MediaItem;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.catalog.internal.domain.live.SocialProof;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.excursionref.CategoryUseCase;
import com.example.demo.excursionref.InfoItemUseCase;
import com.example.demo.excursionref.InfoType;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.inputs.Email;
import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SupplierUseCase;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web wiring for the excursion edit controllers (classification / transfer / cancellation / children / media) on
 * both portals: happy paths return 204 and are visible through the read model; an invalid reference → 400 and an
 * unknown / foreign excursion → 404 (via {@code ExcursionExceptionAdvice} + the use cases' ownership guard).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExcursionEditControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    CategoryUseCase categoryUseCase;

    @Autowired
    InfoItemUseCase infoItemUseCase;

    @Autowired
    LiveExcursionRepository liveRepository;

    @Autowired
    SupplierUseCase supplierUseCase;

    @Autowired
    OpenScheduleUseCase openSchedule;

    @Autowired
    IntroducePriceRuleUseCase introducePriceRule;

    private String tokenFor(Role role, UUID supplierId) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("u@example.com"), "U", role, supplierId, false));
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B csrf(B b, String auth) {
        return b.header("Authorization", auth)
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private UUID seed(UUID supplierId) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Edit Wiring Test")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(supplierId), Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug("edit-wiring-test").orElseThrow().id();
    }

    /**
     * Seed a fully publish-ready excursion — every checklist requirement satisfied <em>and</em> every reference
     * (a real active supplier offering excursions, a real active category) valid, so the publish gate's
     * {@code ExcursionReferenceValidator} passes. Transfer is UNAVAILABLE (no geography area needed) with a
     * meeting point, and no city, keeping the external refs to just supplier + category. The commercial half of
     * the gate is satisfied too: {@link #seedCommercials} opens a schedule and a matching price rule.
     */
    private UUID seedPublishable() {
        UUID supplierId = supplierUseCase.register(new SupplierUseCase.Register(
                "Ready Co", "book@ready.example", null, null, "EG", "We run excursions.", null, "admin"));
        supplierUseCase.assignService(new SupplierUseCase.AssignService(supplierId, ServiceType.EXCURSIONS));
        UUID categoryId = activeCategory();
        Translated<String> en = new Translated<>(Map.of(Language.ENGLISH, "Ready text"));
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Ready Excursion")),
                        ExcursionType.SHARED, TransferRequirement.UNAVAILABLE, SupplierInfo.of(supplierId), Currency.EUR)
                .shortDescription(en)
                .longDescription(en)
                .highlights(List.of(en))
                .itinerary(List.of(new ItineraryStep.Texts(en, en)))
                .meetingPoint(en, "Main pier") // UNAVAILABLE ⇒ can book without transfer ⇒ meeting point required
                .coverImage(UUID.randomUUID())
                .galleryImages(List.of(
                        new MediaItem(UUID.randomUUID(), 0),
                        new MediaItem(UUID.randomUUID(), 1),
                        new MediaItem(UUID.randomUUID(), 2)))
                .categories(Set.of(categoryId)) // a real, active category — passes reference validation
                .childAdmission(new ChildAdmission(false, 18)) // adults only ⇒ no children policy required
                .build();
        em.persist(excursion);
        em.flush();
        UUID id = queries.bySlug("ready-excursion").orElseThrow().id();
        seedCommercials(id);
        return id;
    }

    /**
     * Satisfy the commercial half of the publish gate: one active daily schedule and one active per-person price
     * rule (the excursion is SHARED, so a per-person rule matches its type).
     */
    private void seedCommercials(UUID excursionId) {
        openSchedule.execute(new OpenScheduleUseCase.Command(excursionId, new ScheduleInput(
                PatternKind.DAILY, Set.of(), 1, List.of(), null, null,
                List.of("09:00"), CapacityKind.PER_DEPARTURE, 20, null, null)));
        introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(excursionId, new PriceRuleInput(
                "50.00", List.of(), LocalDate.of(2099, 1, 1), null, null, null, List.of(), 0)));
        em.flush();
    }

    private UUID activeCategory() {
        UUID id = categoryUseCase.create(new CategoryUseCase.Create(
                new Translated<>(Map.of(Language.ENGLISH, "Diving")), 0, null, "test"));
        categoryUseCase.changeState(new CategoryUseCase.ChangeState(id, true));
        return id;
    }

    /**
     * A real ACTIVE supplier row: supplier tokens only pass the {@code @CurrentSupplier} gate when the
     * supplier exists and is active (supplier F5) — a bare random UUID in the token is a 403 now.
     */
    private UUID activeSupplier() {
        return supplierUseCase.register(new SupplierUseCase.Register(
                "Supplier " + UUID.randomUUID(), "s@example.com", null, null, "EG", "Test supplier.",
                null, "test"));
    }

    @Test
    void adminSetsClassificationAndItIsVisible() throws Exception {
        UUID id = seed(UUID.randomUUID());
        UUID categoryId = activeCategory();

        mockMvc.perform(csrf(patch("/api/admin/excursions/" + id + "/classification/categories"), tokenFor(Role.ADMIN, null))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[\"" + categoryId + "\"]}"))
                .andExpect(status().isNoContent());

        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", tokenFor(Role.ADMIN, null)))
                .andExpect(jsonPath("$.categories[0].id").value(categoryId.toString()));
    }

    @Test
    void invalidReferenceIs400AndUnknownExcursionIs404() throws Exception {
        UUID id = seed(UUID.randomUUID());

        // unknown category → InvalidReference → 400 (ExcursionExceptionAdvice)
        mockMvc.perform(csrf(patch("/api/admin/excursions/" + id + "/classification/categories"), tokenFor(Role.ADMIN, null))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[\"" + UUID.randomUUID() + "\"]}"))
                .andExpect(status().isBadRequest());

        // unknown excursion → ExcursionNotFound → 404
        mockMvc.perform(csrf(patch("/api/admin/excursions/" + UUID.randomUUID() + "/classification/categories"), tokenFor(Role.ADMIN, null))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[]}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void supplierEditsOwnButNotAForeignExcursion() throws Exception {
        UUID mine = activeSupplier();
        UUID id = seed(mine);
        UUID categoryId = activeCategory();

        mockMvc.perform(csrf(patch("/api/supplier/excursions/" + id + "/classification/categories"), tokenFor(Role.SUPPLIER, mine))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[\"" + categoryId + "\"]}"))
                .andExpect(status().isNoContent());

        // another (real, active) supplier is treated as if the excursion does not exist
        mockMvc.perform(csrf(patch("/api/supplier/excursions/" + id + "/classification/categories"), tokenFor(Role.SUPPLIER, activeSupplier()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[\"" + categoryId + "\"]}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminEditsTransferCancellationAndChildren() throws Exception {
        UUID id = seed(UUID.randomUUID());
        String admin = tokenFor(Role.ADMIN, null);

        mockMvc.perform(csrf(patch("/api/admin/excursions/" + id + "/transfer/requirement"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"requirement\":\"REQUIRED\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(csrf(put("/api/admin/excursions/" + id + "/cancellation-policy"), admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Std\",\"notes\":\"\",\"tiers\":[{\"hoursBeforeDeparture\":48,\"refundPercent\":100}]}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/children-policies"), admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kids\",\"usage\":\"EXCURSION\",\"bands\":[{\"label\":\"child\",\"ageFrom\":2,\"ageTo\":11,\"percentage\":50}]}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void editsAttributesAndScopesToTheOwner() throws Exception {
        UUID mine = activeSupplier();
        UUID id = seed(mine);
        String admin = tokenFor(Role.ADMIN, null);

        mockMvc.perform(csrf(patch("/api/admin/excursions/" + id + "/type"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"PRIVATE\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(csrf(patch("/api/admin/excursions/" + id + "/pax-range"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"minPax\":3,\"maxPax\":9}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(csrf(put("/api/admin/excursions/" + id + "/guide-languages"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"languages\":[\"ENGLISH\",\"GERMAN\"]}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(csrf(put("/api/admin/excursions/" + id + "/guide-languages/FRENCH"), admin))
                .andExpect(status().isNoContent());

        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.type").value("PRIVATE"))
                .andExpect(jsonPath("$.minPax").value(3))
                .andExpect(jsonPath("$.guideLanguages.length()").value(3));

        // the owning supplier may edit; another (real, active) supplier is a 404
        mockMvc.perform(csrf(patch("/api/supplier/excursions/" + id + "/type"), tokenFor(Role.SUPPLIER, mine))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"SHARED\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(csrf(patch("/api/supplier/excursions/" + id + "/type"), tokenFor(Role.SUPPLIER, activeSupplier()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"SHARED\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminDrivesThePublicationLifecycle() throws Exception {
        UUID id = seedPublishable();
        String admin = tokenFor(Role.ADMIN, null);

        // Ready to publish, but DRAFT → PUBLISHED is an illegal transition → 400 (ExcursionExceptionAdvice default)
        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/publish"), admin))
                .andExpect(status().isBadRequest());

        // submit → reject → re-submit → publish → unpublish
        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/submit"), admin)).andExpect(status().isNoContent());
        assertStatus(id, admin, "PENDING");

        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/reject"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"needs a cover image\"}"))
                .andExpect(status().isNoContent());
        assertStatus(id, admin, "REJECTED");

        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/submit"), admin)).andExpect(status().isNoContent());
        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/publish"), admin)).andExpect(status().isNoContent());
        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedBy").isNotEmpty());

        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/unpublish"), admin)).andExpect(status().isNoContent());
        assertStatus(id, admin, "UNPUBLISHED");

        // an empty rejection note is rejected by validation → 400
        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/reject"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publishIsBlockedUntilTheChecklistIsComplete() throws Exception {
        UUID id = seed(UUID.randomUUID()); // bare: title + default cancellation only
        String admin = tokenFor(Role.ADMIN, null);

        // submit is not gated — a DRAFT can move to PENDING without being complete
        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/submit"), admin))
                .andExpect(status().isNoContent());

        // publish is gated: 409 with the missing checklist items
        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/publish"), admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NotReadyForPublication"))
                .andExpect(jsonPath("$.missing[?(@.code=='cover_image')]").exists())
                .andExpect(jsonPath("$.missing[?(@.code=='category')]").exists())
                .andExpect(jsonPath("$.missing[?(@.code=='gallery_images')]").exists())
                // the commercial half of the gate: no schedule and no price rule yet
                .andExpect(jsonPath("$.missing[?(@.code=='active_schedule')]").exists())
                .andExpect(jsonPath("$.missing[?(@.code=='active_price_rule')]").exists());

        // the readiness endpoint reports the same, unpublished, as a plain read
        mockMvc.perform(get("/api/admin/excursions/" + id + "/publish-readiness").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.missing[?(@.code=='cover_image')]").exists());
    }

    @Test
    void aReadyExcursionReportsNothingMissing() throws Exception {
        UUID id = seedPublishable();
        mockMvc.perform(get("/api/admin/excursions/" + id + "/publish-readiness")
                        .header("Authorization", tokenFor(Role.ADMIN, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(true))
                .andExpect(jsonPath("$.missing").isEmpty());
    }

    @Test
    void publishBlockedAndReportedWhenAReferenceIsInactive() throws Exception {
        String admin = tokenFor(Role.ADMIN, null);
        UUID supplierId = supplierUseCase.register(new SupplierUseCase.Register(
                "Ref Co", "book@ref.example", null, null, "EG", "We run excursions.", null, "admin"));
        supplierUseCase.assignService(new SupplierUseCase.AssignService(supplierId, ServiceType.EXCURSIONS));
        UUID categoryId = activeCategory();

        Translated<String> en = new Translated<>(Map.of(Language.ENGLISH, "Ready text"));
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Ref Gated Excursion")),
                        ExcursionType.SHARED, TransferRequirement.UNAVAILABLE, SupplierInfo.of(supplierId), Currency.EUR)
                .shortDescription(en).longDescription(en)
                .highlights(List.of(en)).itinerary(List.of(new ItineraryStep.Texts(en, en)))
                .meetingPoint(en, "Main pier")
                .coverImage(UUID.randomUUID())
                .galleryImages(List.of(new MediaItem(UUID.randomUUID(), 0),
                        new MediaItem(UUID.randomUUID(), 1), new MediaItem(UUID.randomUUID(), 2)))
                .categories(Set.of(categoryId))
                .childAdmission(new ChildAdmission(false, 18))
                .build();
        em.persist(excursion);
        em.flush();
        UUID id = queries.bySlug("ref-gated-excursion").orElseThrow().id();
        seedCommercials(id);

        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/submit"), admin)).andExpect(status().isNoContent());

        // deactivate the assigned category → the excursion now references an inactive one
        categoryUseCase.changeState(new CategoryUseCase.ChangeState(categoryId, false));
        em.flush();

        // the readiness report lists it as an invalid reference (structural checklist is still satisfied)
        mockMvc.perform(get("/api/admin/excursions/" + id + "/publish-readiness").header("Authorization", admin))
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.missing").isEmpty())
                .andExpect(jsonPath("$.invalidReferences[0]", containsString("is not active")));

        // publishing is blocked → 400 (InvalidReference)
        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/publish"), admin))
                .andExpect(status().isBadRequest());

        // reactivating the category makes it publishable again
        categoryUseCase.changeState(new CategoryUseCase.ChangeState(categoryId, true));
        em.flush();
        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/publish"), admin))
                .andExpect(status().isNoContent());
    }

    @Test
    void supplierSeesOwnReadinessButNotAForeignOne() throws Exception {
        UUID mine = activeSupplier();
        UUID id = seed(mine);

        mockMvc.perform(get("/api/supplier/excursions/" + id + "/publish-readiness")
                        .header("Authorization", tokenFor(Role.SUPPLIER, mine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(false));

        mockMvc.perform(get("/api/supplier/excursions/" + id + "/publish-readiness")
                        .header("Authorization", tokenFor(Role.SUPPLIER, activeSupplier())))
                .andExpect(status().isNotFound());
    }

    @Test
    void editingAPublishedExcursionBelowReadinessAutoUnpublishesIt() throws Exception {
        UUID id = seedPublishable();
        String admin = tokenFor(Role.ADMIN, null);

        // take it live: DRAFT → PENDING → PUBLISHED
        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/submit"), admin)).andExpect(status().isNoContent());
        mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/publish"), admin)).andExpect(status().isNoContent());
        assertStatus(id, admin, "PUBLISHED");

        // a non-readiness edit (the "limited" flag) leaves it published
        mockMvc.perform(csrf(patch("/api/admin/excursions/" + id + "/limited"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"limited\":true}"))
                .andExpect(status().isNoContent());
        assertStatus(id, admin, "PUBLISHED");

        // removing all categories drops it below the checklist → it unpublishes itself with the reason
        mockMvc.perform(csrf(patch("/api/admin/excursions/" + id + "/classification/categories"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[]}"))
                .andExpect(status().isNoContent());

        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.status").value("UNPUBLISHED"))
                .andExpect(jsonPath("$.unpublishReason", containsString("category")));
    }

    private void assertStatus(UUID id, String admin, String expected) throws Exception {
        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.status").value(expected));
    }

    // ── Custom info items (the excursion's own inclusions / exclusions / what-to-bring) ──────────────────

    /**
     * The whole custom-line lifecycle through the admin API, and the promise the read model makes: shared references
     * and custom lines arrive in ONE {@code infoItems} list, each with its {@code kind}, custom lines flagged.
     */
    @Test
    void adminAuthorsUpdatesAndRemovesACustomInfoItemAndTheViewMergesItWithSharedOnes() throws Exception {
        UUID id = seed(UUID.randomUUID());
        String admin = tokenFor(Role.ADMIN, null);
        UUID sharedId = activeInfoItem(InfoType.EXCLUSION, "Tips");

        // a shared reference assigned by id (the existing half of the info block)
        mockMvc.perform(csrf(patch("/api/admin/excursions/" + id + "/classification/info-items"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[\"" + sharedId + "\"]}"))
                .andExpect(status().isNoContent());

        // a custom line authored for this excursion alone → 201 + its id
        String created = mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/classification/custom-info-items"), admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"INCLUSION\",\"text\":{\"ENGLISH\":\"Lunch at the Nubian village\"}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        UUID itemId = UUID.fromString(created.replaceAll(".*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1"));

        // the admin view: one list in display order — grouped by kind (inclusions before exclusions), so the custom
        // INCLUSION line prints before the shared EXCLUSION; kind resolved from excursionref, custom lines flagged
        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.infoItems.length()").value(2))
                .andExpect(jsonPath("$.infoItems[0].id").value(itemId.toString()))
                .andExpect(jsonPath("$.infoItems[0].kind").value("INCLUSION"))
                .andExpect(jsonPath("$.infoItems[0].name.ENGLISH").value("Lunch at the Nubian village"))
                .andExpect(jsonPath("$.infoItems[0].custom").value(true))
                .andExpect(jsonPath("$.infoItems[1].id").value(sharedId.toString()))
                .andExpect(jsonPath("$.infoItems[1].kind").value("EXCLUSION"))
                .andExpect(jsonPath("$.infoItems[1].custom").value(false))
                .andExpect(jsonPath("$.customOrder.infoItems").value(false));

        // re-author it in place: kind and text change, the id does not — and it moves to its new kind's group
        mockMvc.perform(csrf(patch("/api/admin/excursions/" + id + "/classification/custom-info-items/" + itemId), admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"WHAT_TO_BRING\",\"text\":{\"ENGLISH\":\"Sunscreen\"}}"))
                .andExpect(status().isNoContent());
        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.infoItems[0].id").value(sharedId.toString()))
                .andExpect(jsonPath("$.infoItems[1].id").value(itemId.toString()))
                .andExpect(jsonPath("$.infoItems[1].kind").value("WHAT_TO_BRING"))
                .andExpect(jsonPath("$.infoItems[1].name.ENGLISH").value("Sunscreen"));

        // and gone once removed; the shared reference is untouched
        mockMvc.perform(csrf(delete("/api/admin/excursions/" + id + "/classification/custom-info-items/" + itemId), admin))
                .andExpect(status().isNoContent());
        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.infoItems.length()").value(1))
                .andExpect(jsonPath("$.infoItems[0].id").value(sharedId.toString()));
    }

    @Test
    void customInfoItemRejectsNoticeMissingEnglishAndUnknownIds() throws Exception {
        UUID id = seed(UUID.randomUUID());
        String admin = tokenFor(Role.ADMIN, null);
        String base = "/api/admin/excursions/" + id + "/classification/custom-info-items";

        // a NOTICE is shared-only → the domain refuses it → 400
        mockMvc.perform(csrf(post(base), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"NOTICE\",\"text\":{\"ENGLISH\":\"Passport needed\"}}"))
                .andExpect(status().isBadRequest());

        // no English text → rejected at the edge → 400
        mockMvc.perform(csrf(post(base), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"INCLUSION\",\"text\":{\"GERMAN\":\"Mittagessen\"}}"))
                .andExpect(status().isBadRequest());

        // update / delete of a line that does not exist → 404
        UUID unknown = UUID.randomUUID();
        mockMvc.perform(csrf(patch(base + "/" + unknown), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"INCLUSION\",\"text\":{\"ENGLISH\":\"Lunch\"}}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(csrf(delete(base + "/" + unknown), admin))
                .andExpect(status().isNotFound());

        // and a supplier token has no such route at all (admin-only by design)
        mockMvc.perform(csrf(post("/api/supplier/excursions/" + id + "/classification/custom-info-items"), tokenFor(Role.SUPPLIER, activeSupplier()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"INCLUSION\",\"text\":{\"ENGLISH\":\"Lunch\"}}"))
                .andExpect(status().is4xxClientError());
    }

    /**
     * The storefront promise: the public detail — and the admin "view as customer" preview that shares its
     * mapper — return the assigned (shared) items and the excursion's own custom lines as ONE {@code infoItems}
     * list, each with its {@code kind}, in the same public shape (no {@code custom} flag: the guest need not know
     * where a line came from). Pins the live path end to end — a real LIVE projection row, the public endpoint,
     * no auth — so a narrowed column list or a mapper change cannot silently drop custom lines from the storefront.
     */
    @Test
    void storefrontDetailMergesAssignedAndCustomInfoItems() throws Exception {
        UUID id = seed(UUID.randomUUID());
        String admin = tokenFor(Role.ADMIN, null);
        UUID sharedId = activeInfoItem(InfoType.EXCLUSION, "Tips");

        mockMvc.perform(csrf(patch("/api/admin/excursions/" + id + "/classification/info-items"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[\"" + sharedId + "\"]}"))
                .andExpect(status().isNoContent());
        String created = mockMvc.perform(csrf(post("/api/admin/excursions/" + id + "/classification/custom-info-items"), admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"INCLUSION\",\"text\":{\"ENGLISH\":\"Fresh-caught fish BBQ on board\"}}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID customId = UUID.fromString(created.replaceAll(".*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1"));
        em.flush();

        // (1) the admin storefront preview — same mapper as the public detail, works before publishing. Display
        // order groups by kind (inclusions before exclusions), so the custom INCLUSION line prints first.
        mockMvc.perform(get("/api/admin/excursions/" + id + "/storefront-preview").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.infoItems.length()").value(2))
                .andExpect(jsonPath("$.infoItems[0].id").value(customId.toString()))
                .andExpect(jsonPath("$.infoItems[0].kind").value("INCLUSION"))
                .andExpect(jsonPath("$.infoItems[0].name.ENGLISH").value("Fresh-caught fish BBQ on board"))
                .andExpect(jsonPath("$.infoItems[0].custom").doesNotExist())
                .andExpect(jsonPath("$.infoItems[1].id").value(sharedId.toString()))
                .andExpect(jsonPath("$.infoItems[1].kind").value("EXCLUSION"))
                .andExpect(jsonPath("$.infoItems[1].name.ENGLISH").value("Tips"));

        // (2) the real public detail: mint the LIVE projection row and read it anonymously by slug
        liveRepository.save(LiveExcursion.create(id, "edit-wiring-test", ExcursionType.SHARED,
                TransferRequirement.OPTIONAL, ConfirmationMode.INSTANT,
                FromPrice.of(new BigDecimal("50.00"), Currency.EUR),
                new BigDecimal("50.00"), List.of(), SocialProof.none()));
        em.flush();
        mockMvc.perform(get("/api/public/live-excursions/edit-wiring-test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.infoItems.length()").value(2))
                .andExpect(jsonPath("$.infoItems[0].id").value(customId.toString()))
                .andExpect(jsonPath("$.infoItems[0].kind").value("INCLUSION"))
                .andExpect(jsonPath("$.infoItems[0].name.ENGLISH").value("Fresh-caught fish BBQ on board"))
                .andExpect(jsonPath("$.infoItems[0].custom").doesNotExist())
                .andExpect(jsonPath("$.infoItems[1].id").value(sharedId.toString()))
                .andExpect(jsonPath("$.infoItems[1].kind").value("EXCLUSION"));
    }

    private UUID activeInfoItem(InfoType type, String text) {
        UUID id = infoItemUseCase.create(new InfoItemUseCase.Create(
                new Translated<>(Map.of(Language.ENGLISH, text)), type, 0, "test"));
        infoItemUseCase.changeState(new InfoItemUseCase.ChangeState(id, true));
        return id;
    }

    @Test
    void adminUploadsAnImage() throws Exception {
        UUID id = seed(UUID.randomUUID());
        MockMultipartFile file = new MockMultipartFile("file", "img.png", "image/png", TestImages.PNG);

        mockMvc.perform(csrf(multipart("/api/admin/excursions/" + id + "/media/images").file(file), tokenFor(Role.ADMIN, null)))
                .andExpect(status().isNoContent());

        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", tokenFor(Role.ADMIN, null)))
                .andExpect(jsonPath("$.imageIds.length()").value(1));
    }

    // ── Per-excursion display order ─────────────────────────────────────────────────────────────────

    /**
     * Without an arrangement the excursion prints its refs in the reference lists' global order (never the id set's
     * hash order); a PUT …/order imposes its own; a later assignment lands after the arranged ones; a DELETE returns
     * to the global order; and anything but a permutation is a 422.
     */
    @Test
    void anExcursionArrangesItsCategoriesOrFollowsTheGlobalOrder() throws Exception {
        UUID id = seed(UUID.randomUUID());
        String admin = tokenFor(Role.ADMIN, null);
        UUID zebra = activeCategory("Zebra Safari", 0);
        UUID apple = activeCategory("Apple Picking", 1);
        UUID mango = activeCategory("Mango Tasting", 2);
        String base = "/api/admin/excursions/" + id + "/classification/categories";

        mockMvc.perform(csrf(patch(base), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + apple + "\",\"" + zebra + "\"]}"))
                .andExpect(status().isNoContent());
        em.flush();
        // global order (sortOrder 0, 1), not alphabetical, not hash order
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.categories[0].id").value(zebra.toString()))
                .andExpect(jsonPath("$.categories[1].id").value(apple.toString()))
                .andExpect(jsonPath("$.customOrder.categories").value(false));

        // the excursion's own arrangement wins
        mockMvc.perform(csrf(put(base + "/order"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + apple + "\",\"" + zebra + "\"]}"))
                .andExpect(status().isNoContent());
        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.categories[0].id").value(apple.toString()))
                .andExpect(jsonPath("$.categories[1].id").value(zebra.toString()))
                .andExpect(jsonPath("$.customOrder.categories").value(true));

        // a category assigned afterwards is appended after the arranged ones
        mockMvc.perform(csrf(patch(base), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + mango + "\",\"" + apple + "\",\"" + zebra + "\"]}"))
                .andExpect(status().isNoContent());
        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.categories[0].id").value(apple.toString()))
                .andExpect(jsonPath("$.categories[1].id").value(zebra.toString()))
                .andExpect(jsonPath("$.categories[2].id").value(mango.toString()))
                .andExpect(jsonPath("$.customOrder.categories").value(true));

        // not a permutation of the assigned set → 422, nothing changes
        mockMvc.perform(csrf(put(base + "/order"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + apple + "\",\"" + zebra + "\"]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("InvalidReorder"));
        mockMvc.perform(csrf(put(base + "/order"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + apple + "\",\"" + zebra + "\",\"" + mango + "\",\"" + UUID.randomUUID() + "\"]}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(csrf(put("/api/admin/excursions/" + UUID.randomUUID() + "/classification/categories/order"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[]}"))
                .andExpect(status().isNotFound());

        // reset → back to the global order (0, 1, 2)
        mockMvc.perform(csrf(delete(base + "/order"), admin)).andExpect(status().isNoContent());
        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.categories[0].id").value(zebra.toString()))
                .andExpect(jsonPath("$.categories[1].id").value(apple.toString()))
                .andExpect(jsonPath("$.categories[2].id").value(mango.toString()))
                .andExpect(jsonPath("$.customOrder.categories").value(false));
        // and again — idempotent
        mockMvc.perform(csrf(delete(base + "/order"), admin)).andExpect(status().isNoContent());
    }

    /** The info block is arranged as ONE flat list over shared refs and custom lines; unassigning prunes the order. */
    @Test
    void anExcursionArrangesItsInfoBlockAcrossSharedAndCustomLines() throws Exception {
        UUID id = seed(UUID.randomUUID());
        String admin = tokenFor(Role.ADMIN, null);
        UUID sharedLunch = activeInfoItem(InfoType.INCLUSION, "Lunch");
        UUID sharedGuide = activeInfoItem(InfoType.INCLUSION, "Guide");
        String base = "/api/admin/excursions/" + id + "/classification";

        mockMvc.perform(csrf(patch(base + "/info-items"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + sharedLunch + "\",\"" + sharedGuide + "\"]}"))
                .andExpect(status().isNoContent());
        String created = mockMvc.perform(csrf(post(base + "/custom-info-items"), admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"INCLUSION\",\"text\":{\"ENGLISH\":\"A cold towel\"}}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID custom = UUID.fromString(created.replaceAll(".*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1"));

        // custom line first, then the shared ones — the flat list names all three
        mockMvc.perform(csrf(put(base + "/info-items/order"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + custom + "\",\"" + sharedGuide + "\",\"" + sharedLunch + "\"]}"))
                .andExpect(status().isNoContent());
        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.infoItems[0].id").value(custom.toString()))
                .andExpect(jsonPath("$.infoItems[1].id").value(sharedGuide.toString()))
                .andExpect(jsonPath("$.infoItems[2].id").value(sharedLunch.toString()))
                .andExpect(jsonPath("$.customOrder.infoItems").value(true));

        // leaving the custom line out is not a permutation
        mockMvc.perform(csrf(put(base + "/info-items/order"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + sharedGuide + "\",\"" + sharedLunch + "\"]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("InvalidReorder"));

        // removing the custom line prunes it from the arrangement, which otherwise stands
        mockMvc.perform(csrf(delete(base + "/custom-info-items/" + custom), admin)).andExpect(status().isNoContent());
        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.infoItems.length()").value(2))
                .andExpect(jsonPath("$.infoItems[0].id").value(sharedGuide.toString()))
                .andExpect(jsonPath("$.infoItems[1].id").value(sharedLunch.toString()))
                .andExpect(jsonPath("$.customOrder.infoItems").value(true));
    }

    private UUID activeCategory(String name, int sortOrder) {
        UUID id = categoryUseCase.create(new CategoryUseCase.Create(
                new Translated<>(Map.of(Language.ENGLISH, name)), sortOrder, null, "test"));
        categoryUseCase.changeState(new CategoryUseCase.ChangeState(id, true));
        return id;
    }
}
