package com.example.demo.media.internal.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The sweep's two safety properties: only genuinely unreferenced keys are deleted, and a suspiciously large
 * orphan set (a broken diff, not a dirty volume) deletes nothing at all — the mass-delete fuse.
 */
@ExtendWith(MockitoExtension.class)
class OrphanedMediaSweeperTest {

    @Mock
    MediaStorage storage;

    @Mock
    MediaRepository repository;

    @Test
    void deletesOnlyTheUnreferencedKeys() {
        when(storage.keysOlderThan(any(Duration.class)))
                .thenReturn(new HashSet<>(Set.of("kept/one.jpg", "orphan/two.jpg")));
        when(repository.allReferencedStorageKeys()).thenReturn(Set.of("kept/one.jpg"));

        new OrphanedMediaSweeper(storage, repository).run();

        verify(storage).delete("orphan/two.jpg");
        verify(storage, never()).delete("kept/one.jpg");
    }

    @Test
    void aSuspiciouslyLargeOrphanSetTripsTheFuseAndDeletesNothing() {
        Set<String> suspicious = IntStream.range(0, 501)
                .mapToObj(i -> "orphan/" + i + ".jpg")
                .collect(Collectors.toCollection(HashSet::new));
        when(storage.keysOlderThan(any(Duration.class))).thenReturn(suspicious);
        when(repository.allReferencedStorageKeys()).thenReturn(Set.of());

        new OrphanedMediaSweeper(storage, repository).run();

        // "Delete half the bucket" is a question, not an instruction — the sweep refuses, loudly.
        verify(storage, never()).delete(any());
    }
}
