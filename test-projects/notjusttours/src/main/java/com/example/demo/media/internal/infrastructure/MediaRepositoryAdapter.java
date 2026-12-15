package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaRepository;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing {@link MediaRepository} over the Spring Data
 * {@link MediaJpaRepository}. The only place the JPA repository is used.
 */
@Repository
class MediaRepositoryAdapter implements MediaRepository {

    private final MediaJpaRepository jpa;

    MediaRepositoryAdapter(MediaJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Media save(Media media) {
        return jpa.save(media);
    }

    @Override
    public Optional<Media> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public Set<String> allReferencedStorageKeys() {
        Set<String> keys = new HashSet<>(jpa.originalStorageKeys());
        keys.addAll(jpa.renditionStorageKeys());
        return keys;
    }

    @Override
    public List<Media> findByEntity(String entityType, String entityId) {
        return jpa.findByOwner_EntityTypeAndOwner_EntityId(entityType, entityId);
    }

    @Override
    public List<Media> findByEntityId(String entityId) {
        return jpa.findByOwner_EntityId(entityId);
    }

    @Override
    public List<Media> findByOwnerUser(String ownerId) {
        return jpa.findByAccess_Owner(ownerId);
    }

    @Override
    public List<Media> findImagesWithoutRenditions(Instant notBefore, Instant notAfter, int limit) {
        return jpa.findImagesWithoutRenditions(notBefore, notAfter, PageRequest.of(0, limit));
    }

    @Override
    public List<Media> findVideosWithoutPoster(Instant notBefore, Instant notAfter, int limit) {
        return jpa.findVideosWithoutPoster(notBefore, notAfter, PageRequest.of(0, limit));
    }

    @Override
    public void delete(Media media) {
        jpa.delete(media);
    }
}