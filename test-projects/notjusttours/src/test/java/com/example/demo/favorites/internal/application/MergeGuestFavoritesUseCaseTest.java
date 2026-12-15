package com.example.demo.favorites.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.favorites.internal.application.MergeGuestFavoritesUseCase.Command;
import com.example.demo.favorites.internal.domain.FavoriteExcursion;
import com.example.demo.favorites.internal.domain.FavoriteExcursionRepository;
import com.example.demo.favorites.internal.domain.LikerKind;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MergeGuestFavoritesUseCaseTest {

    @Mock
    FavoriteExcursionRepository favorites;

    @Captor
    ArgumentCaptor<FavoriteExcursion> saved;

    private final UUID guestId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private MergeGuestFavoritesUseCase handler() {
        return new MergeGuestFavoritesUseCase(favorites);
    }

    private static FavoriteExcursion guestLike(UUID owner, String slug) {
        return FavoriteExcursion.like(owner, LikerKind.GUEST, slug);
    }

    @Test
    void reassignsAllGuestLikesToTheAccountWhenNoneClash() {
        when(favorites.findByUser(guestId)).thenReturn(List.of(guestLike(guestId, "a"), guestLike(guestId, "b")));
        when(favorites.findByUserAndExcursion(eq(userId), anyString())).thenReturn(Optional.empty());
        when(favorites.save(any())).thenAnswer(inv -> inv.getArgument(0, FavoriteExcursion.class));

        handler().execute(new Command(guestId, userId));

        verify(favorites, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).allSatisfy(f -> {
            assertThat(f.userId()).isEqualTo(userId);
            assertThat(f.kind()).isEqualTo(LikerKind.CUSTOMER);
        });
        assertThat(saved.getAllValues()).extracting(FavoriteExcursion::excursionId)
                .containsExactlyInAnyOrder("a", "b");
    }

    @Test
    void skipsExcursionsTheAccountAlreadyLiked() {
        when(favorites.findByUser(guestId)).thenReturn(List.of(guestLike(guestId, "a"), guestLike(guestId, "b")));
        when(favorites.findByUserAndExcursion(userId, "a")).thenReturn(Optional.of(guestLike(userId, "a")));
        when(favorites.findByUserAndExcursion(userId, "b")).thenReturn(Optional.empty());
        when(favorites.save(any())).thenAnswer(inv -> inv.getArgument(0, FavoriteExcursion.class));

        handler().execute(new Command(guestId, userId));

        verify(favorites, times(1)).save(saved.capture());
        assertThat(saved.getValue().excursionId()).isEqualTo("b");
        assertThat(saved.getValue().userId()).isEqualTo(userId);
        assertThat(saved.getValue().kind()).isEqualTo(LikerKind.CUSTOMER);
    }

    @Test
    void noOpWhenGuestHasNoLikes() {
        when(favorites.findByUser(guestId)).thenReturn(List.of());

        handler().execute(new Command(guestId, userId));

        verify(favorites, never()).save(any());
    }
}
