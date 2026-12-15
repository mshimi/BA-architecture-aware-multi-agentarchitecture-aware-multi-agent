package com.example.demo.media.internal.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import com.example.demo.media.internal.domain.MediaOwner;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.Rendition;
import com.example.demo.media.internal.domain.StoredFile;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web tests for {@link MediaController} over {@code GET /api/media/{id}}: serving the original, selecting
 * an {@link ImageVariant} (and falling back to the original when the rendition is absent), 404 for an
 * unknown id, public cache headers, and the private-media access gate (owner / admin / other / anonymous).
 * Media are built directly through the storage + repository ports so the bytes and renditions are
 * deterministic (no async rendition generation). Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MediaControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    MediaStorage storage;

    @Autowired
    MediaRepository repository;

    @Autowired
    TokenService tokenService;

    private static final byte[] ORIGINAL = "ORIGINAL-BYTES".getBytes(StandardCharsets.UTF_8);
    private static final byte[] THUMB = "THUMB-BYTES".getBytes(StandardCharsets.UTF_8);

    private String tokenFor(UUID userId, Role role) {
        return tokenService.issue(new AuthenticatedUser(
                userId, new Email("u@example.com"), "User", role, null, false));
    }

    private StoredFile put(byte[] bytes, String mime, MediaObjectRef ref) {
        return storage.store(new ByteArrayInputStream(bytes), mime, ref, null);
    }

    private UUID publicImageWithThumbnail() {
        // The id comes first now: an object's key is derived from it, so it has to be settled before the bytes go
        // anywhere. Same order the real upload path uses.
        UUID id = UUID.randomUUID();
        Media image = Media.of(id, MediaType.IMAGE,
                new MediaOwner("excursion", "e1"),
                put(ORIGINAL, "image/jpeg", MediaObjectRef.original(MediaPrivacy.PUBLIC, id)),
                MediaAccess.publicAccess());
        image.addRendition(new Rendition(ImageVariant.THUMBNAIL,
                put(THUMB, "image/jpeg", MediaObjectRef.rendition(MediaPrivacy.PUBLIC, id, ImageVariant.THUMBNAIL))));
        return repository.save(image).id();
    }

    @Test
    void servesTheOriginalBytesWithPublicCacheHeaders() throws Exception {
        UUID id = publicImageWithThumbnail();

        mockMvc.perform(get("/api/media/" + id))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().longValue("Content-Length", ORIGINAL.length))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=31536000")))
                .andExpect(content().bytes(ORIGINAL));
    }

    @Test
    void servesTheRequestedVariantWhenPresent() throws Exception {
        UUID id = publicImageWithThumbnail();

        // Renditions are JPEG like the original, so the bytes — not the content type — are what distinguish them.
        mockMvc.perform(get("/api/media/" + id + "?variant=THUMBNAIL"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(content().bytes(THUMB));
    }

    @Test
    void fallsBackToOriginalWhenTheVariantIsNotReady() throws Exception {
        UUID id = publicImageWithThumbnail();

        // No MEDIUM rendition was added, so the original is served rather than 404.
        mockMvc.perform(get("/api/media/" + id + "?variant=MEDIUM"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(ORIGINAL));
    }

    /**
     * A fallback response is a substitution: the same URL starts answering with different bytes once the rendition
     * lands. Caching it as immutable for a year would pin the full-size original under a thumbnail URL permanently —
     * in the browser and in any CDN in front of it.
     */
    @Test
    void aSubstitutedVariantIsNotCachedAsImmutable() throws Exception {
        UUID id = publicImageWithThumbnail();

        mockMvc.perform(get("/api/media/" + id + "?variant=MEDIUM"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", not(containsString("immutable"))))
                .andExpect(header().string("Cache-Control", not(containsString("max-age=31536000"))))
                .andExpect(header().string("Cache-Control", containsString("public")));
    }

    /** The requested rendition really was served, so this URL's bytes can never change — immutable is honest. */
    @Test
    void anExactVariantIsCachedAsImmutable() throws Exception {
        UUID id = publicImageWithThumbnail();

        mockMvc.perform(get("/api/media/" + id + "?variant=THUMBNAIL"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("immutable")))
                .andExpect(header().string("Cache-Control", containsString("max-age=31536000")));
    }

    /**
     * A variant of a video or PDF is meaningless rather than missing — they can never grow renditions — so serving
     * the original is an exact answer, not a substitution.
     */
    @Test
    void aVariantOfNonImageMediaIsStillImmutable() throws Exception {
        UUID id = UUID.randomUUID();
        Media pdf = Media.of(id, MediaType.FILE,
                new MediaOwner("support_message", "m1"),
                put(ORIGINAL, "application/pdf", MediaObjectRef.original(MediaPrivacy.PUBLIC, id)),
                MediaAccess.publicAccess());
        repository.save(pdf);

        mockMvc.perform(get("/api/media/" + id + "?variant=LARGE"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("immutable")));
    }

    /**
     * A PDF used to render inline on the API origin under a UUID. It now downloads under the name it was uploaded
     * with — and the header is built from the same rule the cloud adapter writes as object metadata, so a document
     * behaves the same whether this application serves it or the browser fetches it directly.
     */
    @Test
    void aDocumentDownloadsUnderTheNameItWasUploadedWith() throws Exception {
        UUID id = UUID.randomUUID();
        Media pdf = Media.of(id, MediaType.FILE,
                new MediaOwner("support_message", "m1"),
                put(ORIGINAL, "application/pdf", MediaObjectRef.original(MediaPrivacy.PUBLIC, id)),
                MediaAccess.publicAccess());
        pdf.nameForDownload("Rechnung Mai.pdf");
        repository.save(pdf);

        mockMvc.perform(get("/api/media/" + id))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", containsString("Rechnung Mai.pdf")));
    }

    /** Images render in place; telling a browser to save one would fight the page that wanted to show it. */
    @Test
    void anImageIsNotSentAsADownload() throws Exception {
        UUID id = publicImageWithThumbnail();

        mockMvc.perform(get("/api/media/" + id))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Content-Disposition"));
    }

    @Test
    void returns404ForUnknownId() throws Exception {
        mockMvc.perform(get("/api/media/" + UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void privateMediaIsServedToItsOwnerButNotOthersOrAnonymous() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        Media image = Media.of(id, MediaType.IMAGE,
                new MediaOwner("user", owner.toString()),
                put(ORIGINAL, "image/jpeg", MediaObjectRef.original(MediaPrivacy.PRIVATE, id)),
                MediaAccess.privateTo(owner));
        repository.save(image);

        // Owner: 200, and never cached.
        mockMvc.perform(get("/api/media/" + id).header("Authorization", "Bearer " + tokenFor(owner, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(content().bytes(ORIGINAL));

        // A different user: forbidden.
        mockMvc.perform(get("/api/media/" + id)
                        .header("Authorization", "Bearer " + tokenFor(UUID.randomUUID(), Role.CUSTOMER)))
                .andExpect(status().isForbidden());

        // Anonymous: forbidden.
        mockMvc.perform(get("/api/media/" + id))
                .andExpect(status().isForbidden());

        // Admin: allowed.
        mockMvc.perform(get("/api/media/" + id)
                        .header("Authorization", "Bearer " + tokenFor(UUID.randomUUID(), Role.ADMIN)))
                .andExpect(status().isOk());
    }
}
