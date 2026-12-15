package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.iam.UnverifiedAccountCleanupParticipant;
import com.example.demo.iam.internal.infrastructure.MediaCleanupParticipant;
import com.example.demo.media.MediaAccountReferences;
import com.example.demo.promocode.internal.infrastructure.PromoCodeCleanupParticipant;
import com.example.demo.pushnotification.infrastructure.NotificationCleanupParticipant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class MediaPromoNotificationCleanupTest {

    @Autowired MediaCleanupParticipant media;
    @Autowired PromoCodeCleanupParticipant promos;
    @Autowired NotificationCleanupParticipant notifications;
    @Autowired JdbcTemplate jdbc;

    @ParameterizedTest
    @ValueSource(strings = {"STORED", "STAGED", "BOTH"})
    void protectsStoredAndStagedUploads(String location) {
        UUID owner = UUID.randomUUID();
        if (!location.equals("STAGED")) {
            jdbc.update("""
                    insert into media (id, privacy, owner_user_id, type)
                    values (?, 'PRIVATE', ?, 'FILE')
                    """, UUID.randomUUID(), owner.toString());
        }
        if (!location.equals("STORED")) {
            jdbc.update("""
                    insert into media_staging
                        (id, entity_id, entity_type, owner_user_id, privacy, staged_at, type)
                    values (?, 'cleanup-test', 'support', ?, 'PRIVATE',
                            current_timestamp, 'FILE')
                    """, UUID.randomUUID(), owner.toString());
        }
        assertProtected(media, owner, Set.of("MEDIA_HISTORY"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void protectsEveryAssignedCustomerEvenForInactiveCodes(boolean active) {
        UUID owner = UUID.randomUUID();
        UUID secondOwner = UUID.randomUUID();
        UUID code = seedPromo(active);
        jdbc.update("""
                update promo_codes
                set customer_ids = jsonb_build_array(cast(? as text), cast(? as text))
                where id = ?
                """, owner.toString(), secondOwner.toString(), code);
        assertThat(promos.blockingReasons(Set.of(owner, secondOwner)))
                .isEqualTo(Map.of(owner, Set.of("PROMO_ASSIGNMENT"),
                        secondOwner, Set.of("PROMO_ASSIGNMENT")));
        assertProtected(promos, owner, Set.of("PROMO_ASSIGNMENT"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void protectsRedemptionsEvenAfterReversal(boolean reversed) {
        UUID owner = UUID.randomUUID();
        seedRedemption(owner, seedPromo(false), reversed);
        assertProtected(promos, owner, Set.of("PROMO_REDEMPTION"));
    }

    @Test
    void returnsBothPromoReasons() {
        UUID owner = UUID.randomUUID();
        UUID code = seedPromo(true);
        jdbc.update("""
                update promo_codes
                set customer_ids = jsonb_build_array(cast(? as text))
                where id = ?
                """, owner.toString(), code);
        seedRedemption(owner, code, false);
        assertProtected(promos, owner, Set.of("PROMO_ASSIGNMENT", "PROMO_REDEMPTION"));
    }

    @Test
    void unrestrictedPromoCodesDoNotBlockAccounts() {
        seedPromo(true);
        UUID emptyListCode = seedPromo(true);
        jdbc.update("update promo_codes set customer_ids = '[]'::jsonb where id = ?",
                emptyListCode);
        UUID owner = UUID.randomUUID();
        assertThat(promos.blockingReasons(Set.of(owner)))
                .isEqualTo(Map.of(owner, Set.<String>of()));
    }

    @ParameterizedTest
    @CsvSource({
            "SUPPORT_REPLY,false", "SUPPORT_REPLY,true",
            "SUPPORT_CLOSED,false", "SUPPORT_CLOSED,true",
            "PICKUP_INFO,false", "PICKUP_INFO,true",
            "BOOKING_UPDATE,false", "BOOKING_UPDATE,true",
            "PROMOTION,false", "PROMOTION,true",
            "GENERAL,false", "GENERAL,true"
    })
    void protectsUnreadAndHiddenNotificationHistory(String type, boolean hidden) {
        UUID owner = UUID.randomUUID();
        jdbc.update("""
                insert into customer_notifications
                    (id, recipient_id, type, created_at, needs_email_notification,
                     read_at, hidden_at)
                values (?, ?, ?, current_timestamp, false,
                        case when ? then current_timestamp else null end,
                        case when ? then current_timestamp else null end)
                """, UUID.randomUUID(), owner, type, hidden, hidden);
        assertProtected(notifications, owner, Set.of("NOTIFICATION_HISTORY"));
    }

    @Test
    void acceptsEmptyBatches() {
        for (var participant : List.<UnverifiedAccountCleanupParticipant>of(
                media, promos, notifications)) {
            assertThat(participant.blockingReasons(Set.of())).isEmpty();
        }
    }

    @Test
    void mediaLookupFailureCannotBecomeAnEligibleAccount() {
        MediaAccountReferences references = mock(MediaAccountReferences.class);
        Set<UUID> ids = Set.of(UUID.randomUUID());
        when(references.findOwners(ids))
                .thenThrow(new IllegalStateException("Lookup unavailable"));
        var participant = new MediaCleanupParticipant(references);
        assertThatThrownBy(() -> participant.blockingReasons(ids))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Lookup unavailable");
    }

    private void assertProtected(UnverifiedAccountCleanupParticipant participant,
                                 UUID owner, Set<String> reasons) {
        UUID emptyOwner = UUID.randomUUID();
        Set<UUID> ids = Set.of(owner, emptyOwner);
        var expected = Map.of(owner, reasons, emptyOwner, Set.<String>of());
        assertThat(participant.blockingReasons(ids)).isEqualTo(expected);
        assertThat(participant.blockingReasons(Set.of(emptyOwner)))
                .isEqualTo(Map.of(emptyOwner, Set.<String>of()));
        participant.deleteSignupData(owner);
        assertThat(participant.blockingReasons(ids)).isEqualTo(expected);
    }

    private UUID seedPromo(boolean active) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into promo_codes
                    (id, code, active, percentage, redeemed_count, created_at,
                     created_by_admin_id)
                values (?, ?, ?, 10, 0, current_timestamp, ?)
                """, id, id.toString().replace("-", ""), active, UUID.randomUUID());
        return id;
    }

    private void seedRedemption(UUID owner, UUID code, boolean reversed) {
        jdbc.update("""
                insert into promo_code_redemptions
                    (id, customer_id, order_id, promo_code_id, redeemed_at, reversed_at)
                values (?, ?, ?, ?, current_timestamp,
                        case when ? then current_timestamp else null end)
                """, UUID.randomUUID(), owner, UUID.randomUUID(), code, reversed);
    }
}
