package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.internal.domain.Media;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Spring Data JPA repository for {@link Media}. Package-private — used only by
 * {@link MediaRepositoryAdapter}; the rest of the module talks to the {@code MediaRepository} port.
 */
interface MediaJpaRepository extends JpaRepository<Media, UUID> {

    /** Media addressed by its owning entity (the embedded {@code MediaOwner}). */
    List<Media> findByOwner_EntityTypeAndOwner_EntityId(String entityType, String entityId);

    /** Media addressed by owning-entity id only, regardless of entity type. */
    List<Media> findByOwner_EntityId(String entityId);

    /** Media addressed by its owning user (the embedded {@code MediaAccess.owner}). */
    List<Media> findByAccess_Owner(String owner);

    /** Every original's storage key. */
    @Query("select m.original.storageKey from Media m")
    List<String> originalStorageKeys();

    /** Every image rendition's storage key. */
    @Query("select r.file.storageKey from Media m join m.renditions r")
    List<String> renditionStorageKeys();

    /** Images created in the given window that still carry no renditions — post-processing never completed. */
    @Query("""
            select m from Media m
            where m.type = com.example.demo.media.MediaType.IMAGE
              and m.renditions is empty
              and m.createdAt between :notBefore and :notAfter
            order by m.createdAt
            """)
    List<Media> findImagesWithoutRenditions(Instant notBefore, Instant notAfter, Pageable pageable);

    /**
     * How many originals sit at a key that is <em>not</em> the one their media id derives.
     *
     * <p>Nothing in this application parses a storage key, so such rows keep serving perfectly well from here. The
     * problem is elsewhere: a client composes an object's URL from the media id alone, so a row keyed some other
     * way is unreachable to it — a scattered, silent set of broken images with no error anywhere to explain them.
     * Counting them turns that into one line in the log.
     *
     * <p>Native because the expected key is derived per row from its own id and privacy.
     */
    @Query(value = """
            select count(*) from media
            where storage_key <>
                  (case when privacy = 'PUBLIC' then 'public/' else 'private/' end || id::text || '/original')
            """, nativeQuery = true)
    long countOriginalsNotAtTheirDerivedKey();

    /** Videos created in the given window that still carry no poster — extraction never completed. */
    @Query("""
            select m from Media m
            where m.type = com.example.demo.media.MediaType.VIDEO
              and m.posterImageId is null
              and m.createdAt between :notBefore and :notAfter
            order by m.createdAt
            """)
    List<Media> findVideosWithoutPoster(Instant notBefore, Instant notAfter, Pageable pageable);
}