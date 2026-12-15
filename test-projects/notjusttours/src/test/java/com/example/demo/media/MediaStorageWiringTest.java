package com.example.demo.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.media.internal.domain.MediaObjectUrls;
import com.example.demo.media.internal.domain.MediaStagingStore;
import com.example.demo.media.internal.domain.MediaStorage;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * Guards the adapter switch itself.
 *
 * <p>Storage, URL minting and upload staging all hang off one property, and they have to move together: cloud storage
 * with local URL minting would silently keep streaming every byte through this application, and cloud storage with a
 * local staging directory would lose staged uploads whenever an instance was replaced. Since each pair is wired by a
 * {@code @ConditionalOnProperty} and its negation, a typo in either condition shows up as two beans or none — which
 * is exactly what this asserts.
 *
 * <p>It also pins the default: with nothing configured, this application serves its own bytes. That is what makes a
 * developer checkout work with no cloud account, and what the rest of the media tests assume.
 */
@SpringBootTest
class MediaStorageWiringTest {

    @Autowired
    ApplicationContext context;

    @Test
    void exactlyOneAdapterIsWiredForEachPort() {
        assertSingleBean(MediaStorage.class);
        assertSingleBean(MediaObjectUrls.class);
        assertSingleBean(MediaStagingStore.class);
    }

    @Test
    void theDefaultIsToServeOurOwnBytes() {
        assertThat(context.getBean(MediaStorage.class).getClass().getSimpleName())
                .isEqualTo("LocalFileSystemMediaStorage");
        assertThat(context.getBean(MediaStagingStore.class).getClass().getSimpleName())
                .isEqualTo("LocalFileSystemMediaStagingStore");
        assertThat(context.getBean(MediaObjectUrls.class).getClass().getSimpleName())
                .isEqualTo("NoRemoteMediaObjectUrls");
    }

    /**
     * And the declining adapter really does decline — this is what keeps every serve path on the streaming branch
     * without any of them having to know which environment they are in.
     */
    @Test
    void theDefaultUrlAdapterMintsNothing() {
        MediaObjectUrls urls = context.getBean(MediaObjectUrls.class);

        assertThat(urls.readLink("public/" + java.util.UUID.randomUUID() + "/original", MediaPrivacy.PUBLIC)).isEmpty();
        assertThat(urls.readLink("private/" + java.util.UUID.randomUUID() + "/original", MediaPrivacy.PRIVATE)).isEmpty();
    }

    private void assertSingleBean(Class<?> port) {
        Map<String, ?> beans = context.getBeansOfType(port);
        assertThat(beans)
                .as("%s must have exactly one adapter — check the @ConditionalOnProperty pair", port.getSimpleName())
                .hasSize(1);
    }
}
