package com.example.demo.media.internal.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.media.ImageVariant;
import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.MediaType;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaAccess;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaObjectUrls;
import com.example.demo.media.internal.domain.MediaOwner;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.Rendition;
import com.example.demo.media.internal.domain.StoredFile;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the media endpoints do once object storage can hand the browser a URL of its own — the production shape,
 * exercised here with a stubbed {@link MediaObjectUrls} so it is covered long before any cloud account exists.
 *
 * <p>The two things that must hold: nothing is redirected that the requester was not first allowed to see, and a
 * redirect is never cached for longer than the thing it points at remains valid.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MediaRedirectTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    MediaStorage storage;
    @Autowired
    MediaRepository repository;
    @Autowired
    TokenService tokenService;

    /** Stands in for the cloud adapter; the real one arrives with GCS. */
    @MockitoBean
    MediaObjectUrls objectUrls;

    private static final byte[] BYTES = "BYTES".getBytes(StandardCharsets.UTF_8);
    private static final String CDN = "https://cdn.example.test/";

    private String tokenFor(UUID userId, Role role) {
        return tokenService.issue(new AuthenticatedUser(
                userId, new Email("u@example.com"), "User", role, null, false));
    }

    /** Every public key resolves to a plain, permanent CDN URL — no credential, nothing to expire. */
    private void publicKeysResolveToTheCdn() {
        when(objectUrls.readLink(any(), eq(MediaPrivacy.PUBLIC)))
                .thenAnswer(i -> Optional.of(MediaObjectUrls.MediaLink.permanent(URI.create(CDN + i.getArgument(0)))));
    }

    /** Every private key resolves to a URL that carries its own authorisation and expires. */
    private void privateKeysResolveToASignedUrl(Duration ttl) {
        when(objectUrls.readLink(any(), eq(MediaPrivacy.PRIVATE)))
                .thenAnswer(i -> Optional.of(new MediaObjectUrls.MediaLink(
                        URI.create("https://storage.example.test/" + i.getArgument(0) + "?sig=abc"),
                        Instant.now().plus(ttl))));
    }

    private UUID publicImage() {
        UUID id = UUID.randomUUID();
        Media image = Media.of(id, MediaType.IMAGE, new MediaOwner("excursion", "e1"),
                put(MediaObjectRef.original(MediaPrivacy.PUBLIC, id)), MediaAccess.publicAccess());
        image.addRendition(new Rendition(ImageVariant.THUMBNAIL,
                put(MediaObjectRef.rendition(MediaPrivacy.PUBLIC, id, ImageVariant.THUMBNAIL))));
        return repository.save(image).id();
    }

    private StoredFile put(MediaObjectRef ref) {
        return storage.store(new ByteArrayInputStream(BYTES), "image/jpeg", ref, null);
    }

    @Test
    void publicMediaRedirectsToTheObjectAndIsCachedImmutably() throws Exception {
        publicKeysResolveToTheCdn();
        UUID id = publicImage();

        mockMvc.perform(get("/api/media/" + id + "?variant=THUMBNAIL"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", CDN + "public/" + id + "/thumbnail"))
                .andExpect(header().string("Cache-Control", containsString("max-age=31536000")))
                .andExpect(header().string("Cache-Control", containsString("immutable")));
    }

    /**
     * The substitution rule survives the move to redirects: pointing at the original under a {@code medium} URL is
     * still temporary, so a CDN must not pin it for a year.
     */
    @Test
    void aSubstitutedVariantRedirectsWithoutImmutable() throws Exception {
        publicKeysResolveToTheCdn();
        UUID id = publicImage(); // only THUMBNAIL exists

        mockMvc.perform(get("/api/media/" + id + "?variant=MEDIUM"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", CDN + "public/" + id + "/original"))
                .andExpect(header().string("Cache-Control", not(containsString("immutable"))));
    }

    private UUID privateImage(UUID owner) {
        UUID id = UUID.randomUUID();
        Media image = Media.of(id, MediaType.IMAGE, new MediaOwner("support_message", "m1"),
                put(MediaObjectRef.original(MediaPrivacy.PRIVATE, id)), MediaAccess.privateTo(owner));
        return repository.save(image).id();
    }

    /**
     * The access check still runs first, and it is the whole security boundary: minting a signed URL is handing out
     * the object, so it must never happen for a requester who could not have read the bytes.
     */
    @Test
    void privateMediaRedirectsForItsOwnerOnly() throws Exception {
        privateKeysResolveToASignedUrl(Duration.ofMinutes(10));
        UUID owner = UUID.randomUUID();
        UUID id = privateImage(owner);

        mockMvc.perform(get("/api/media/" + id).header("Authorization", "Bearer " + tokenFor(owner, Role.CUSTOMER)))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", containsString("sig=abc")))
                // Never public: the URL it names carries its own authorisation and must not be shared.
                .andExpect(header().string("Cache-Control", containsString("private")))
                .andExpect(header().string("Cache-Control", not(containsString("public"))));

        mockMvc.perform(get("/api/media/" + id)
                        .header("Authorization", "Bearer " + tokenFor(UUID.randomUUID(), Role.CUSTOMER)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/media/" + id)).andExpect(status().isForbidden());
    }

    /**
     * A cached redirect that outlived its signed URL would send the client to something storage has already begun
     * rejecting — a broken image with no way to recover but a hard reload. So the redirect's own lifetime is capped
     * below the URL's.
     */
    @Test
    void aRedirectIsNeverCachedLongerThanTheSignedUrlLives() throws Exception {
        privateKeysResolveToASignedUrl(Duration.ofSeconds(20));
        UUID owner = UUID.randomUUID();
        UUID id = privateImage(owner);

        mockMvc.perform(get("/api/media/" + id).header("Authorization", "Bearer " + tokenFor(owner, Role.CUSTOMER)))
                .andExpect(status().isFound())
                // Half of the ~20s that remain, not the 60s ceiling. A wall-clock second may tick between
                // signing and asserting, so 9 is the same answer as 10 — anything near the ceiling is not.
                .andExpect(header().string("Cache-Control",
                        org.hamcrest.Matchers.matchesRegex(".*max-age=(9|10)\\b.*")));
    }

    /** An admin may read any private media, so the redirect is offered to them too. */
    @Test
    void adminsGetTheRedirectForPrivateMedia() throws Exception {
        privateKeysResolveToASignedUrl(Duration.ofMinutes(10));
        UUID id = privateImage(UUID.randomUUID());

        mockMvc.perform(get("/api/media/" + id)
                        .header("Authorization", "Bearer " + tokenFor(UUID.randomUUID(), Role.ADMIN)))
                .andExpect(status().isFound());
    }

    /** A missing media is still a 404, not a redirect to an object that was never there. */
    @Test
    void unknownMediaStill404s() throws Exception {
        publicKeysResolveToTheCdn();

        mockMvc.perform(get("/api/media/" + UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    /**
     * The reason video matters most: a 100 MB stream stops passing through this process entirely. The browser follows
     * the redirect and issues its own {@code Range} against the object.
     */
    @Test
    void videoRedirectsInsteadOfNegotiatingRangesHere() throws Exception {
        publicKeysResolveToTheCdn();
        UUID id = UUID.randomUUID();
        Media video = Media.of(id, MediaType.VIDEO, new MediaOwner("content", "hero"),
                storage.store(new ByteArrayInputStream(BYTES), "video/mp4",
                        MediaObjectRef.original(MediaPrivacy.PUBLIC, id), null),
                MediaAccess.publicAccess());
        repository.save(video);

        mockMvc.perform(get("/api/media/videos/" + id).header("Range", "bytes=0-1"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", CDN + "public/" + id + "/original"));
    }
}
