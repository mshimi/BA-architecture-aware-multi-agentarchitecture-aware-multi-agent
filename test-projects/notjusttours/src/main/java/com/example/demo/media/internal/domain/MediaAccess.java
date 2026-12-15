package com.example.demo.media.internal.domain;

import com.example.demo.media.MediaPrivacy;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.util.UUID;

/**
 * Access policy for a media item: its {@link MediaPrivacy} together with, for private media, the id
 * of the user who owns it (kept as a plain {@code String}).
 *
 * <p>Privacy and owner are kept consistent by the canonical constructor — the pair can never exist
 * in a contradictory state:
 * <ul>
 *   <li>{@link MediaPrivacy#PRIVATE} ⇒ {@code owner} is set (only that user may access it);</li>
 *   <li>{@link MediaPrivacy#PUBLIC}  ⇒ {@code owner} is {@code null} (anyone may access it).</li>
 * </ul>
 *
 * <p>Prefer the {@link #publicAccess()} / {@link #privateTo(String)} factories at call sites.
 */
@Embeddable
public record MediaAccess(

        @Enumerated(EnumType.STRING)
        @Column(name = "privacy")
        MediaPrivacy privacy,

        @Column(name = "owner_user_id")
        String owner) {

    public MediaAccess {
        if (privacy == null) {
            throw new IllegalArgumentException("privacy must not be null");
        }
        if (privacy == MediaPrivacy.PRIVATE && (owner == null || owner.isBlank())) {
            throw new IllegalArgumentException("Private media must have an owner");
        }
        if (privacy == MediaPrivacy.PUBLIC && owner != null) {
            throw new IllegalArgumentException("Public media must not have an owner");
        }
    }

    /** Public media — accessible to anyone, with no owner. */
    public static MediaAccess publicAccess() {
        return new MediaAccess(MediaPrivacy.PUBLIC, null);
    }

    /** Private media — accessible only to the given owning user. */
    public static MediaAccess privateTo(String owner) {
        return new MediaAccess(MediaPrivacy.PRIVATE, owner);
    }

    public static MediaAccess privateTo(UUID owner) {
        return new MediaAccess(MediaPrivacy.PRIVATE, owner.toString());
    }
}