package com.example.demo.catalog.internal.domain.excursion.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The cover ↔ gallery ownership rule (D1): an id is <strong>either</strong> the cover or a gallery item, never
 * both, and an unassign reports an id for file deletion only once nothing here still references it.
 *
 * <p>Before this, {@code AssignImage(A)} followed by {@code AssignImageAsCover(A)} left A in both places; the
 * subsequent unassign cleared the cover, returned early — and still reported A for deletion, so the file was
 * deleted while the gallery went on displaying it.
 */
class MediaCoverGalleryTest {

    private final Media media = new Media(null, null, null);
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    private static List<UUID> ids(Set<MediaItem> items) {
        return items.stream().map(MediaItem::mediaId).toList();
    }

    @Test
    void promotingAGalleryImageToCoverTakesItOutOfTheGallery() {
        media.apply(new MediaEdit.AddImage(a));
        media.apply(new MediaEdit.AssignImageAsCover(a));

        assertThat(media.coverImageId()).isEqualTo(a);
        assertThat(ids(media.images())).doesNotContain(a);
    }

    @Test
    void unassigningTheCoverReportsItForDeletionWhenNothingElseUsesIt() {
        media.apply(new MediaEdit.AddImage(a));
        media.apply(new MediaEdit.AssignImageAsCover(a));

        List<UUID> toDelete = media.apply(new MediaEdit.UnassignImage(a));

        assertThat(media.coverImageId()).isNull();
        assertThat(ids(media.images())).doesNotContain(a);
        assertThat(toDelete).containsExactly(a);
    }

    @Test
    void unassigningALegacyAliasedIdClearsBothPlacesBeforeReportingIt() {
        // A value object persisted before the ownership rule existed can hold the same id as cover AND gallery
        // item; the edit API can no longer produce that state, so it is constructed directly. This is the case
        // that used to delete a file the gallery still referenced: the old unassign cleared the cover, returned
        // early leaving the gallery entry, and reported the id for deletion anyway.
        Media aliased = new Media(new LinkedHashSet<>(List.of(new MediaItem(a, 0))), null, a);

        List<UUID> toDelete = aliased.apply(new MediaEdit.UnassignImage(a));

        assertThat(aliased.coverImageId()).isNull();
        assertThat(ids(aliased.images())).doesNotContain(a);
        assertThat(toDelete).containsExactly(a); // reported only because *both* references are now gone
    }

    @Test
    void changingTheCoverDemotesThePreviousOneIntoTheGallery() {
        media.apply(new MediaEdit.AssignImageAsCover(a));
        media.apply(new MediaEdit.AssignImageAsCover(b));

        assertThat(media.coverImageId()).isEqualTo(b);
        assertThat(ids(media.images())).containsExactly(a);
    }

    @Test
    void reassigningTheSameCoverIsANoOp() {
        media.apply(new MediaEdit.AssignImageAsCover(a));
        media.apply(new MediaEdit.AssignImageAsCover(a));

        assertThat(media.coverImageId()).isEqualTo(a);
        assertThat(media.images()).isEmpty(); // it must not demote itself into the gallery
    }

    @Test
    void unassigningSomethingThatIsNeitherCoverNorGalleryIsRejected() {
        assertThatExceptionOfType(ExcursionException.MediaRejected.class)
                .isThrownBy(() -> media.apply(new MediaEdit.UnassignImage(a)));
    }
}
