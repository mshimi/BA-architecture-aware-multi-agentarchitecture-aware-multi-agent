package com.example.demo.media.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;
import com.example.demo.media.MediaType;
import com.example.demo.media.ImageVariant;
import com.example.demo.media.internal.domain.ImageProcessor;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaAccess;
import com.example.demo.media.internal.domain.MediaOwner;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StoredFile;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MediaPostProcessorTest {

    @Mock
    MediaRepository repository;
    @Mock
    MediaStorage storage;
    @Mock
    ImageProcessor imageProcessor;

    private MediaPostProcessor processor() {
        return new MediaPostProcessor(repository, storage, imageProcessor);
    }

    private static Media imageMedia() {
        return Media.of(UUID.randomUUID(), MediaType.IMAGE, 
                new MediaOwner("excursion", "e1"),
                new StoredFile("original-key", "image/jpeg", 100),
                MediaAccess.publicAccess());
    }

    @Test
    void generatesStoresAndPersistsRenditionsForAnImage() {
        Media media = imageMedia();
        when(repository.findById(media.id())).thenReturn(Optional.of(media));
        when(storage.open("original-key")).thenReturn(new ByteArrayInputStream("img".getBytes()));
        when(imageProcessor.renditions(any())).thenReturn(List.of(
                new ImageProcessor.RenderedImage(ImageVariant.THUMBNAIL, new byte[]{1}, "image/webp"),
                new ImageProcessor.RenderedImage(ImageVariant.MEDIUM, new byte[]{1}, "image/webp"),
                new ImageProcessor.RenderedImage(ImageVariant.LARGE, new byte[]{1}, "image/webp")));
        when(storage.store(any(), any(), any(), any())).thenReturn(new StoredFile("rendition-key", "image/webp", 5));

        processor().generateRenditions(media.id());

        assertThat(media.renditions()).hasSize(3);
        verify(storage, times(3)).store(any(), any(), any(), any());
        verify(repository).save(media);
    }

    @Test
    void isIdempotentWhenRenditionsAlreadyExist() {
        Media media = imageMedia();
        media.addRendition(new com.example.demo.media.internal.domain.Rendition(
                ImageVariant.THUMBNAIL, new StoredFile("existing", "image/webp", 5)));
        when(repository.findById(media.id())).thenReturn(Optional.of(media));

        processor().generateRenditions(media.id());

        verify(imageProcessor, never()).renditions(any());
        verify(storage, never()).store(any(), any(), any(), any());
        verify(repository, never()).save(any());
    }

    @Test
    void noOpWhenMediaIsGone() {
        Media media = imageMedia();
        when(repository.findById(media.id())).thenReturn(Optional.empty());

        processor().generateRenditions(media.id());

        verify(imageProcessor, never()).renditions(any());
        verify(storage, never()).store(any(), any(), any(), any());
    }
}
