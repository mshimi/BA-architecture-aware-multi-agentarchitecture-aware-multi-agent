package com.example.demo.media.internal.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link Media} aggregate. Framework-agnostic — an adapter under
 * {@code internal/infrastructure} implements it over Spring Data JPA.
 */
public interface MediaRepository {

    Media save(Media media);

    Optional<Media> findById(UUID id);

    /** Every storage key referenced by a media row — its original plus each image rendition. */
    Set<String> allReferencedStorageKeys();

    /** All media belonging to the given owning entity. */
    List<Media> findByEntity(String entityType, String entityId);

    /** All media whose owning entity has the given id, regardless of entity type. */
    List<Media> findByEntityId(String entityId);

    /** All media owned by the given user (the owner of private media). */
    List<Media> findByOwnerUser(String ownerId);

    /**
     * Images created within {@code [notBefore, notAfter]} that still have no renditions — post-processing
     * never completed for them. The window's upper bound skips uploads whose first attempt may still be
     * running; the lower bound stops retrying ancient failures forever. At most {@code limit} rows, oldest
     * first. Used by the processing reconcile job.
     */
    List<Media> findImagesWithoutRenditions(Instant notBefore, Instant notAfter, int limit);

    /** Videos in the same window that still have no poster — the video mirror of the above. */
    List<Media> findVideosWithoutPoster(Instant notBefore, Instant notAfter, int limit);

    void delete(Media media);
}