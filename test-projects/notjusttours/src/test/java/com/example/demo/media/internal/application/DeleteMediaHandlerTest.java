package com.example.demo.media.internal.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.media.MediaType;
import com.example.demo.media.DeleteMediaUseCase;
import com.example.demo.media.ImageVariant;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaAccess;
import com.example.demo.media.internal.domain.MediaOwner;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.Rendition;
import com.example.demo.media.internal.domain.StoredFile;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
class DeleteMediaHandlerTest {

    @Mock
    MediaRepository repository;
    @Mock
    MediaStorage storage;

    private DeleteMediaHandler handler() {
        return new DeleteMediaHandler(repository, storage);
    }

    /** An image media with one rendition → two stored objects (original + thumbnail). */
    private static Media imageWithOneRendition() {
        Media media = Media.of(UUID.randomUUID(), MediaType.IMAGE, 
                new MediaOwner("excursion", "e1"),
                new StoredFile("public/orig.jpg", "image/jpeg", 100),
                MediaAccess.publicAccess());
        media.addRendition(new Rendition(ImageVariant.THUMBNAIL, new StoredFile("public/thumb.jpg", "image/jpeg", 10)));
        return media;
    }

    @Test
    void deletesByIdRemovingRowAndAllStoredObjects() {
        Media media = imageWithOneRendition();
        when(repository.findById(media.id())).thenReturn(Optional.of(media));

        handler().execute(new DeleteMediaUseCase.ById(media.id()));

        verify(repository).delete(media);
        verify(storage).delete("public/orig.jpg");
        verify(storage).delete("public/thumb.jpg");
    }

    @Test
    void byIdMissingIsANoOp() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        handler().execute(new DeleteMediaUseCase.ById(id));

        verify(repository, never()).delete(any());
        verify(storage, never()).delete(any());
    }

    @Test
    void deletesEveryMediaForAParent() {
        Media a = imageWithOneRendition();
        Media b = imageWithOneRendition();
        when(repository.findByEntity("excursion", "e1")).thenReturn(List.of(a, b));

        handler().execute(new DeleteMediaUseCase.ByParent("excursion", "e1"));

        verify(repository).delete(a);
        verify(repository).delete(b);
        verify(storage, times(4)).delete(any()); // 2 media × (original + 1 rendition)
    }

    @Test
    void deletesEveryMediaForAParentIdRegardlessOfType() {
        Media media = imageWithOneRendition();
        when(repository.findByEntityId("e1")).thenReturn(List.of(media));

        handler().execute(new DeleteMediaUseCase.ByParentId("e1"));

        verify(repository).delete(media);
        verify(storage, times(2)).delete(any());
    }

    @Test
    void deletesEveryMediaForAnOwner() {
        Media media = imageWithOneRendition();
        when(repository.findByOwnerUser("user-1")).thenReturn(List.of(media));

        handler().execute(new DeleteMediaUseCase.ByOwner("user-1"));

        verify(repository).delete(media);
        verify(storage, times(2)).delete(any());
    }

    /**
     * Row deletion is reversible, object deletion is not — so inside a caller's transaction the bytes must
     * not go until the commit does. This is what protects a page image being replaced or a video cover being
     * swapped: those callers delete through this use case inside their own transaction.
     */
    @Test
    void insideATransactionTheObjectsGoOnlyAfterCommit() {
        Media media = imageWithOneRendition();
        when(repository.findById(media.id())).thenReturn(Optional.of(media));
        TransactionSynchronizationManager.initSynchronization();
        try {
            handler().execute(new DeleteMediaUseCase.ById(media.id()));

            verify(repository).delete(media);
            verify(storage, never()).delete(any()); // still reversible at this point

            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);

            verify(storage, times(2)).delete(any()); // original + rendition, once it is durable
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    /** The point of the deferral: a rollback restores the rows, so the bytes they reference must still exist. */
    @Test
    void aRollbackLeavesTheStoredObjectsIntact() {
        Media media = imageWithOneRendition();
        when(repository.findById(media.id())).thenReturn(Optional.of(media));
        TransactionSynchronizationManager.initSynchronization();
        try {
            handler().execute(new DeleteMediaUseCase.ById(media.id()));
            // The transaction rolls back: afterCommit never runs.
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(storage, never()).delete(any());
    }
}