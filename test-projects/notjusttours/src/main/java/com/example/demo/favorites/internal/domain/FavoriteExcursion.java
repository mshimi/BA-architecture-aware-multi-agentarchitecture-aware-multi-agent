package com.example.demo.favorites.internal.domain;

import com.example.demo.favorites.FavoriteEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a single "like": a visitor has marked an excursion as a favourite. Liking is open to
 * <strong>any</strong> storefront visitor — a guest or any signed-in role ({@link #kind}) — so {@code userId}
 * is the acting principal's id: a signed-in user's account id, or a guest's guest id (both UUIDs, from the
 * token subject). Kept as its own small, high-churn aggregate so liking/unliking one excursion never loads or
 * locks anything else, and a visitor's like-list can grow without bound.
 *
 * <p>Like/unlike is symmetric: liking inserts a row, unliking deletes it (there is no soft-delete). The
 * {@code (user_id, excursion_id)} pair is unique. Both {@code userId} and {@code excursionId} are loose id
 * references (the principal, and the {@code catalog} excursion slug) — no code coupling. When a guest signs in,
 * {@link #reassignTo} hands their likes over to the account (guest → customer merge).
 */
@Entity
@Table(name = "customer_favorites",
        uniqueConstraints = @UniqueConstraint(name = "uq_customer_favorites_user_excursion",
                columnNames = {"user_id", "excursion_id"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FavoriteExcursion extends AbstractAggregateRoot<FavoriteExcursion> {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** The kind of visitor who liked it — guest or a signed-in role. Column name is legacy ({@code user_role}). */
    @Enumerated(EnumType.STRING)
    @Column(name = "user_role", nullable = false)
    private LikerKind kind;

    @Column(name = "excursion_id", nullable = false)
    private String excursionSlug;

    @Column(name = "liked_at", nullable = false)
    private Instant likedAt;

    /** Record a new like. Registers {@link FavoriteEvent.StateChanged} with {@code liked = true}. */
    public static FavoriteExcursion like(UUID userId, LikerKind kind, String excursionSlug) {
        FavoriteExcursion favorite = new FavoriteExcursion();
        favorite.id = UUID.randomUUID();
        favorite.userId = Objects.requireNonNull(userId, "userId");
        favorite.kind = Objects.requireNonNull(kind, "kind");
        favorite.excursionSlug = Objects.requireNonNull(excursionSlug, "excursionId");
        favorite.likedAt = Instant.now();
        favorite.registerEvent(new FavoriteEvent.StateChanged(userId, excursionSlug, true));
        return favorite;
    }

    /**
     * Register the unlike event before the row is deleted through the repository (Spring Data publishes an
     * aggregate's events on delete). Registers {@link FavoriteEvent.StateChanged} with {@code liked = false}.
     */
    public void markUnliked() {
        registerEvent(new FavoriteEvent.StateChanged(userId, excursionSlug, false));
    }

    /**
     * Re-own this like onto {@code newUserId} (a {@code newKind} principal) — the guest → account favourites
     * merge at sign-in. Registers two {@link FavoriteEvent.StateChanged}s so both like-caches refresh: the
     * former (guest) owner drops the slug ({@code liked = false}) and the new owner gains it ({@code liked = true}).
     */
    public void reassignTo(UUID newUserId, LikerKind newKind) {
        UUID formerUserId = this.userId;
        this.userId = Objects.requireNonNull(newUserId, "newUserId");
        this.kind = Objects.requireNonNull(newKind, "newKind");
        registerEvent(new FavoriteEvent.StateChanged(formerUserId, excursionSlug, false));
        registerEvent(new FavoriteEvent.StateChanged(newUserId, excursionSlug, true));
    }

    public UUID id() {
        return id;
    }

    public UUID userId() {
        return userId;
    }

    public LikerKind kind() {
        return kind;
    }

    public String excursionId() {
        return excursionSlug;
    }
}
