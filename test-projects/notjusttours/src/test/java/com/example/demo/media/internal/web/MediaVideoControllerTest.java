package com.example.demo.media.internal.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.MediaType;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaAccess;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaOwner;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StoredFile;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web tests for {@link MediaVideoController} over {@code /api/media/videos/**}: full-body delivery with
 * {@code Accept-Ranges}, {@code 206 Partial Content} range negotiation (mid-slice, open-ended, unsatisfiable),
 * 404 for an unknown / non-video id, the cover endpoint (404 until a poster is linked, then the poster bytes),
 * and the private-video access gate. Media are built directly through the storage + repository ports so bytes
 * are deterministic. Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MediaVideoControllerTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    MediaStorage storage;
    @Autowired
    MediaRepository repository;
    @Autowired
    TokenService tokenService;

    private static final byte[] VIDEO = "0123456789".getBytes(StandardCharsets.UTF_8);
    private static final byte[] COVER = "COVER-BYTES".getBytes(StandardCharsets.UTF_8);

    private String tokenFor(UUID userId, Role role) {
        return tokenService.issue(new AuthenticatedUser(
                userId, new Email("u@example.com"), "User", role, null, false));
    }

    private StoredFile put(byte[] bytes, String mime, MediaObjectRef ref) {
        return storage.store(new ByteArrayInputStream(bytes), mime, ref, null);
    }

    private UUID publicVideo() {
        // The id is allocated before the bytes, because the object's key is derived from it.
        UUID id = UUID.randomUUID();
        Media video = Media.of(id, MediaType.VIDEO,
                new MediaOwner("content", "hero"),
                put(VIDEO, "video/mp4", MediaObjectRef.original(MediaPrivacy.PUBLIC, id)),
                MediaAccess.publicAccess());
        return repository.save(video).id();
    }

    private void attachCover(UUID videoId) {
        UUID posterId = UUID.randomUUID();
        Media poster = Media.of(posterId, MediaType.IMAGE,
                new MediaOwner(Media.POSTER_OWNER_TYPE, videoId.toString()),
                put(COVER, "image/jpeg", MediaObjectRef.original(MediaPrivacy.PUBLIC, posterId)),
                MediaAccess.publicAccess());
        repository.save(poster);
        Media video = repository.findById(videoId).orElseThrow();
        video.attachPoster(posterId);
        repository.save(video);
    }

    @Test
    void servesTheWholeVideoWithAcceptRangesWhenNoRangeRequested() throws Exception {
        UUID id = publicVideo();

        mockMvc.perform(get("/api/media/videos/" + id))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "video/mp4"))
                .andExpect(header().longValue("Content-Length", VIDEO.length))
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andExpect(content().bytes(VIDEO));
    }

    @Test
    void servesARequestedByteRangeAs206PartialContent() throws Exception {
        UUID id = publicVideo();

        mockMvc.perform(get("/api/media/videos/" + id).header(HttpHeaders.RANGE, "bytes=2-5"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 2-5/" + VIDEO.length))
                .andExpect(header().longValue("Content-Length", 4))
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andExpect(content().bytes(Arrays.copyOfRange(VIDEO, 2, 6)));
    }

    @Test
    void servesAnOpenEndedRangeToTheEndOfTheVideo() throws Exception {
        UUID id = publicVideo();

        mockMvc.perform(get("/api/media/videos/" + id).header(HttpHeaders.RANGE, "bytes=4-"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 4-9/" + VIDEO.length))
                .andExpect(content().bytes(Arrays.copyOfRange(VIDEO, 4, VIDEO.length)));
    }

    @Test
    void returns416ForAnUnsatisfiableRange() throws Exception {
        UUID id = publicVideo();

        mockMvc.perform(get("/api/media/videos/" + id).header(HttpHeaders.RANGE, "bytes=100-200"))
                .andExpect(status().isRequestedRangeNotSatisfiable())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes */" + VIDEO.length));
    }

    @Test
    void returns404ForAnUnknownVideoId() throws Exception {
        mockMvc.perform(get("/api/media/videos/" + UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void returns404WhenTheIdIsNotAVideo() throws Exception {
        UUID imageId = UUID.randomUUID();
        Media image = Media.of(imageId, MediaType.IMAGE,
                new MediaOwner("excursion", "e1"),
                put(VIDEO, "image/jpeg", MediaObjectRef.original(MediaPrivacy.PUBLIC, imageId)),
                MediaAccess.publicAccess());
        repository.save(image);

        mockMvc.perform(get("/api/media/videos/" + imageId))
                .andExpect(status().isNotFound());
    }

    @Test
    void coverReturns404UntilAPosterIsLinkedThenServesItsBytes() throws Exception {
        UUID id = publicVideo();

        mockMvc.perform(get("/api/media/videos/" + id + "/cover"))
                .andExpect(status().isNotFound());

        attachCover(id);

        mockMvc.perform(get("/api/media/videos/" + id + "/cover"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(content().bytes(COVER));
    }

    /**
     * Which poster a video points at can change — extraction runs asynchronously, and an admin can replace the cover
     * afterwards. So this is the one media URL that must never be immutable, or a replaced cover would stay invisible
     * for a year to everyone who had already loaded the old one.
     */
    @Test
    void coverIsCacheableButNeverImmutableAndRevalidatesOnThePoster() throws Exception {
        UUID id = publicVideo();
        attachCover(id);

        String eTag = mockMvc.perform(get("/api/media/videos/" + id + "/cover"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", not(containsString("immutable"))))
                .andExpect(header().string("Cache-Control", containsString("public")))
                .andExpect(header().exists("ETag"))
                .andReturn().getResponse().getHeader("ETag");

        // A client that already holds this poster gets no bytes back at all.
        mockMvc.perform(get("/api/media/videos/" + id + "/cover").header("If-None-Match", eTag))
                .andExpect(status().isNotModified());
    }

    @Test
    void privateVideoIsStreamedToItsOwnerButNotAnonymous() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        Media video = Media.of(id, MediaType.VIDEO,
                new MediaOwner("user", owner.toString()),
                put(VIDEO, "video/mp4", MediaObjectRef.original(MediaPrivacy.PRIVATE, id)),
                MediaAccess.privateTo(owner));
        repository.save(video);

        mockMvc.perform(get("/api/media/videos/" + id)
                        .header("Authorization", "Bearer " + tokenFor(owner, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));

        mockMvc.perform(get("/api/media/videos/" + id))
                .andExpect(status().isForbidden());
    }
}
