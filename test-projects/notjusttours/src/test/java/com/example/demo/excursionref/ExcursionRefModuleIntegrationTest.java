package com.example.demo.excursionref;

import com.example.demo.media.TestImages;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.language.Language;
import com.example.demo.media.MediaEvent;
import com.example.demo.shared.domain.i18n.Translated;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for the {@code excursionref} module: drives the real per-aggregate use-case handlers
 * and the per-aggregate query readers, asserting persistence, the {@code StateChanged} events, the
 * translated-text JSON round-trip projected into the sealed {@code *View.Detail} records, slug uniqueness, the
 * active filter, the info-item type filter, and the category cover-image media flow.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
@Transactional
class ExcursionRefModuleIntegrationTest {

    private static final byte[] PNG = TestImages.PNG;


    @Autowired CategoryUseCase categoryUseCase;
    @Autowired TagUseCase tagUseCase;
    @Autowired InfoItemUseCase infoItemUseCase;
    @Autowired ReviewPointUseCase reviewPointUseCase;
    @Autowired BookingFieldUseCase bookingFieldUseCase;
    @Autowired ExcursionRefQueries excursionRefs;

    private static Translated<String> text(String english, String german) {
        return new Translated<>(Map.of(Language.ENGLISH, english, Language.GERMAN, german));
    }

    private static long count(AssertablePublishedEvents events, Class<?> type) {
        long n = 0;
        for (Object ignored : events.ofType(type)) {
            n++;
        }
        return n;
    }

    @Test
    void createCategoryPublishesEventAndProjectsTranslatedName(AssertablePublishedEvents events) {
        UUID id = categoryUseCase.create(
                new CategoryUseCase.Create(text("Diving", "Tauchen"), 3, null, "seed"));

        assertThat(events).contains(ExcursionRefEvent.CategoryStateChanged.class)
                .matching(e -> e.categoryId().equals(id));

        CategoryView.Detail view = excursionRefs.category(id).orElseThrow();
        assertThat(view.slug()).isEqualTo("diving");
        assertThat(view.sortOrder()).isEqualTo(3);
        assertThat(view.active()).isFalse();
        assertThat(view.name(Language.GERMAN)).isEqualTo("Tauchen"); // JSON converter round-trip
        assertThat(view.name(Language.ENGLISH)).isEqualTo("Diving");
    }

    @Test
    void duplicateCategorySlugIsRejected() {
        categoryUseCase.create(new CategoryUseCase.Create(text("Safari", "Safari"), 0, null, "seed"));
        assertThatThrownBy(() -> categoryUseCase.create(
                new CategoryUseCase.Create(text("Safari", "X"), 0, null, "seed")))
                .isInstanceOf(ExcursionRefException.SlugAlreadyExists.class);
    }

    @Test
    void tagLifecycleAndActiveFilter() {
        UUID id = tagUseCase.create(new TagUseCase.Create(text("Family Friendly", "Familienfreundlich"), "seed"));
        TagView.Detail view = excursionRefs.tag(id).orElseThrow();
        assertThat(view.slug()).isEqualTo("family-friendly");
        assertThat(view.name(Language.ENGLISH)).isEqualTo("Family Friendly");
        assertThat(view.name(Language.GERMAN)).isEqualTo("Familienfreundlich"); // JSON converter round-trip

        assertThat(excursionRefs.activeTags()).extracting(TagView::id).doesNotContain(id);
        tagUseCase.changeState(new TagUseCase.ChangeState(id, true));
        assertThat(excursionRefs.activeTags()).extracting(TagView::id).contains(id);

        assertThatThrownBy(() -> tagUseCase.create(new TagUseCase.Create(text("family friendly", "x"), "seed")))
                .isInstanceOf(ExcursionRefException.SlugAlreadyExists.class);
    }

    @Test
    void renamingATagKeepsItsSlugStable() {
        // D1: the slug is a stable storefront reference key, frozen at creation across all five aggregates.
        UUID id = tagUseCase.create(new TagUseCase.Create(text("Family Friendly", "Familienfreundlich"), "seed"));

        tagUseCase.updateName(new TagUseCase.UpdateName(id, text("Families & Kids", "Familien & Kinder")));

        TagView.Detail view = excursionRefs.tag(id).orElseThrow();
        assertThat(view.name(Language.ENGLISH)).isEqualTo("Families & Kids");
        assertThat(view.slug()).isEqualTo("family-friendly");
    }

    @Test
    void aNameWithoutLatinCharactersIsRejectedWithAnActionableMessage() {
        // D5: a non-Latin/symbol-only ENGLISH name derives an empty slug; the rejection names the actual
        // rule, not the misleading "slug is required".
        assertThatThrownBy(() -> tagUseCase.create(new TagUseCase.Create(text("Экскурсия", "Ausflug"), "seed")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Latin letters or digits");
    }

    @Test
    void infoItemTypeFilterAndTranslatedText() {
        UUID inclusion = infoItemUseCase.create(
                new InfoItemUseCase.Create(text("Lunch included", "Mittagessen inklusive"), InfoType.INCLUSION, 1, "seed"));
        UUID bring = infoItemUseCase.create(
                new InfoItemUseCase.Create(text("Sunscreen", "Sonnencreme"), InfoType.WHAT_TO_BRING, 1, "seed"));

        assertThat(excursionRefs.infoItemsByType(InfoType.INCLUSION))
                .extracting(InfoItemView::id).contains(inclusion).doesNotContain(bring);
        assertThat(excursionRefs.infoItem(bring).orElseThrow().text(Language.GERMAN)).isEqualTo("Sonnencreme");

        infoItemUseCase.changeType(new InfoItemUseCase.ChangeType(bring, InfoType.NOTICE));
        assertThat(excursionRefs.infoItem(bring).orElseThrow().type()).isEqualTo(InfoType.NOTICE);
    }

    @Test
    void reviewPointLifecycle(AssertablePublishedEvents events) {
        UUID id = reviewPointUseCase.create(
                new ReviewPointUseCase.Create(text("Guide", "Reiseleiter"), "user", 2, "seed"));

        assertThat(events).contains(ExcursionRefEvent.ReviewPointStateChanged.class)
                .matching(e -> e.reviewPointId().equals(id));

        ReviewPointView.Detail view = excursionRefs.reviewPoint(id).orElseThrow();
        assertThat(view.slug()).isEqualTo("guide");
        assertThat(view.iconKey()).isEqualTo("user");
        assertThat(view.label(Language.GERMAN)).isEqualTo("Reiseleiter");

        reviewPointUseCase.update(new ReviewPointUseCase.Update(id, text("Tour guide", "Reiseleiter"), "users"));
        assertThat(excursionRefs.reviewPoint(id).orElseThrow().iconKey()).isEqualTo("users");
    }

    @Test
    void bookingFieldProjectsTranslatedContentAndSelectOptions(AssertablePublishedEvents events) {
        UUID id = bookingFieldUseCase.create(new BookingFieldUseCase.Create(
                text("Meal preference", "Essenswunsch"), text("Pick one", "Bitte wählen"), text("For catering", "Für Catering"),
                BookingFieldType.SELECT, List.of("Vegetarian", "Vegan", "Halal"), PrefillSource.CUSTOMER_NATIONALITY, 1,
                "seed"));

        assertThat(events).contains(ExcursionRefEvent.BookingFieldStateChanged.class)
                .matching(e -> e.bookingFieldId().equals(id));

        BookingFieldView.Detail view = excursionRefs.bookingField(id).orElseThrow();
        assertThat(view.code()).isEqualTo("meal-preference");
        assertThat(view.type()).isEqualTo(BookingFieldType.SELECT);
        assertThat(view.selectOptions()).containsExactly("Vegetarian", "Vegan", "Halal");
        assertThat(view.label(Language.GERMAN)).isEqualTo("Essenswunsch");
        assertThat(view.placeholder(Language.ENGLISH)).isEqualTo("Pick one");
        assertThat(view.helpText(Language.GERMAN)).isEqualTo("Für Catering");
        assertThat(view.prefillSource()).isEqualTo(PrefillSource.CUSTOMER_NATIONALITY);

        // switching away from SELECT drops the options
        bookingFieldUseCase.configure(new BookingFieldUseCase.Configure(id, BookingFieldType.TEXT, null));
        BookingFieldView.Detail text = excursionRefs.bookingField(id).orElseThrow();
        assertThat(text.type()).isEqualTo(BookingFieldType.TEXT);
        assertThat(text.selectOptions()).isEmpty();
    }

    @Test
    void categoryCoverImageUploadedOnCreateAndDeletedViaEvent(AssertablePublishedEvents events) {
        MockMultipartFile image = new MockMultipartFile("image", "c.png", "image/png", PNG);
        UUID id = categoryUseCase.create(new CategoryUseCase.Create(text("Beaches", "Strände"), 0, image, "seed"));

        UUID mediaId = excursionRefs.category(id).orElseThrow().coverImageId();
        assertThat(mediaId).isNotNull();

        categoryUseCase.removeCoverImage(new CategoryUseCase.RemoveCoverImage(id));
        assertThat(excursionRefs.category(id).orElseThrow().coverImageId()).isNull();
        assertThat(events).contains(MediaEvent.DeleteRequested.ById.class)
                .matching(e -> e.mediaId().equals(mediaId.toString()));
    }

    // ── bulk reorder: one transaction, one batch event ─────────────────────────────────────────────

    @Test
    void reorderingCategoriesPublishesOneBatchEventAndNoPerRowStateChanged(AssertablePublishedEvents events) {
        UUID a = categoryUseCase.create(new CategoryUseCase.Create(text("Order A", "A"), null, null, "seed"));
        UUID b = categoryUseCase.create(new CategoryUseCase.Create(text("Order B", "B"), null, null, "seed"));
        UUID c = categoryUseCase.create(new CategoryUseCase.Create(text("Order C", "C"), null, null, "seed"));
        // no position given → appended in creation order
        assertThat(excursionRefs.categoryDetails().stream().map(CategoryView.Detail::id))
                .containsSubsequence(a, b, c);
        long stateChangedBefore = count(events, ExcursionRefEvent.CategoryStateChanged.class);

        List<UUID> all = excursionRefs.categoryDetails().stream().map(CategoryView.Detail::id).toList();
        List<UUID> reversed = new java.util.ArrayList<>(all);
        java.util.Collections.swap(reversed, all.indexOf(a), all.indexOf(c));
        categoryUseCase.reorder(new CategoryUseCase.Reorder(reversed));

        assertThat(excursionRefs.categoryDetails().stream().map(CategoryView.Detail::id).toList()).isEqualTo(reversed);
        assertThat(excursionRefs.category(c).orElseThrow().sortOrder()).isEqualTo(all.indexOf(a));
        assertThat(count(events, ExcursionRefEvent.CategoriesReordered.class)).isEqualTo(1);
        // the batch is the whole story: reposition() registers nothing per row
        assertThat(count(events, ExcursionRefEvent.CategoryStateChanged.class)).isEqualTo(stateChangedBefore);
    }

    @Test
    void reorderingInfoItemsIsPerTypeAndCarriesTheTypeOnTheEvent(AssertablePublishedEvents events) {
        UUID in1 = infoItemUseCase.create(new InfoItemUseCase.Create(text("Lunch", "Mittag"), InfoType.INCLUSION, null, "seed"));
        UUID in2 = infoItemUseCase.create(new InfoItemUseCase.Create(text("Guide", "Guide"), InfoType.INCLUSION, null, "seed"));
        UUID notice = infoItemUseCase.create(new InfoItemUseCase.Create(text("Passport", "Pass"), InfoType.NOTICE, null, "seed"));
        int noticeBefore = excursionRefs.infoItem(notice).orElseThrow().sortOrder();

        List<UUID> inclusions = new java.util.ArrayList<>(
                excursionRefs.infoItemDetails(InfoType.INCLUSION).stream().map(InfoItemView.Detail::id).toList());
        assertThat(inclusions).containsSubsequence(in1, in2).doesNotContain(notice);
        java.util.Collections.swap(inclusions, inclusions.indexOf(in1), inclusions.indexOf(in2));
        infoItemUseCase.reorder(new InfoItemUseCase.Reorder(InfoType.INCLUSION, inclusions));

        assertThat(excursionRefs.infoItemDetails(InfoType.INCLUSION).stream().map(InfoItemView.Detail::id).toList())
                .isEqualTo(inclusions);
        assertThat(excursionRefs.infoItem(notice).orElseThrow().sortOrder()).isEqualTo(noticeBefore);
        assertThat(events).contains(ExcursionRefEvent.InfoItemsReordered.class)
                .matching(e -> e.type() == InfoType.INCLUSION);

        // an item that changes type joins the new type at its end
        infoItemUseCase.changeType(new InfoItemUseCase.ChangeType(in1, InfoType.NOTICE));
        assertThat(excursionRefs.infoItemDetails(InfoType.NOTICE).stream().map(InfoItemView.Detail::id).toList())
                .endsWith(in1);
        assertThat(excursionRefs.infoItem(in1).orElseThrow().sortOrder()).isGreaterThan(noticeBefore);
    }

    @Test
    void anIncompleteReorderIsRefusedAndChangesNothing() {
        UUID a = reviewPointUseCase.create(new ReviewPointUseCase.Create(text("Order One", "Eins"), null, null, "seed"));
        UUID b = reviewPointUseCase.create(new ReviewPointUseCase.Create(text("Order Two", "Zwei"), null, null, "seed"));
        List<UUID> before = excursionRefs.reviewPointDetails().stream().map(ReviewPointView.Detail::id).toList();
        assertThat(before).endsWith(a, b);

        // a subset (whatever else the table holds, `a` is left out)
        List<UUID> subset = before.stream().filter(id -> !id.equals(a)).toList();
        assertThatThrownBy(() -> reviewPointUseCase.reorder(new ReviewPointUseCase.Reorder(subset)))
                .isInstanceOf(ExcursionRefException.InvalidReorder.class)
                .hasMessageContaining("missing [" + a + "]");
        assertThatThrownBy(() -> reviewPointUseCase.reorder(new ReviewPointUseCase.Reorder(
                        java.util.stream.Stream.concat(before.stream(), java.util.stream.Stream.of(a)).toList())))
                .isInstanceOf(ExcursionRefException.InvalidReorder.class)
                .hasMessageContaining("duplicated");
        assertThat(excursionRefs.reviewPointDetails().stream().map(ReviewPointView.Detail::id).toList()).isEqualTo(before);
    }
}
