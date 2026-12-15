package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.credit.internal.infrastructure.CreditCleanupParticipant;
import com.example.demo.favorites.internal.infrastructure.FavoritesCleanupParticipant;
import com.example.demo.iam.UnverifiedAccountCleanupParticipant;
import com.example.demo.review.internal.infrastructure.ReviewCleanupParticipant;
import com.example.demo.support.internal.infrastructure.SupportCleanupParticipant;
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
class CustomerActivityCleanupParticipantsTest {

    @Autowired CreditCleanupParticipant credit;
    @Autowired SupportCleanupParticipant support;
    @Autowired FavoritesCleanupParticipant favorites;
    @Autowired ReviewCleanupParticipant review;
    @Autowired JdbcTemplate jdbc;

    @ParameterizedTest
    @ValueSource(strings = {"USABLE", "BLOCKED"})
    void protectsCreditAccountsWithoutAnyRemainingLots(String status) {
        UUID owner = UUID.randomUUID();
        seedCredit(owner, status);
        assertProtected(credit, owner, Set.of("CREDIT_HISTORY"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"REQUESTED", "APPROVED", "REJECTED", "WITHDRAWN"})
    void protectsPayoutRequestsIndependentlyOfCreditAccounts(String status) {
        UUID owner = UUID.randomUUID();
        seedPayout(owner, status);
        assertProtected(credit, owner, Set.of("PAYOUT_HISTORY"));
    }

    @Test
    void returnsBothFinancialReasons() {
        UUID owner = UUID.randomUUID();
        seedCredit(owner, "USABLE");
        seedPayout(owner, "WITHDRAWN");
        assertProtected(credit, owner, Set.of("CREDIT_HISTORY", "PAYOUT_HISTORY"));
    }

    @ParameterizedTest
    @CsvSource({
            "OWNER,OPEN", "OWNER,CLOSED",
            "CREATOR,OPEN", "CREATOR,CLOSED",
            "AUTHOR,OPEN", "AUTHOR,CLOSED"
    })
    void protectsEachSupportReference(String relationship, String status) {
        UUID owner = UUID.randomUUID();
        UUID ticket = UUID.randomUUID();
        jdbc.update("""
                insert into support_tickets
                    (id, user_id, created_by, category, created_at, priority,
                     status, subject, updated_at, waiting_state)
                values (?, ?, ?, 'ACCOUNT', current_timestamp, 'NORMAL',
                        ?, 'Cleanup test', current_timestamp, 'WAITING_ADMIN')
                """, ticket,
                relationship.equals("OWNER") ? owner : UUID.randomUUID(),
                relationship.equals("CREATOR") ? owner : UUID.randomUUID(),
                status);
        if (relationship.equals("AUTHOR")) {
            jdbc.update("""
                    insert into support_ticket_messages
                        (id, ticket_id, author_user_id, body, created_at, kind)
                    values (?, ?, ?, 'Cleanup test', current_timestamp,
                            'CUSTOMER_MESSAGE')
                    """, UUID.randomUUID(), ticket, owner);
        }
        assertProtected(support, owner, Set.of("SUPPORT_HISTORY"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"GUEST", "CUSTOMER", "SUPPLIER", "ADMIN"})
    void protectsFavoritesRegardlessOfRecordedRole(String role) {
        UUID owner = UUID.randomUUID();
        jdbc.update("""
                insert into customer_favorites
                    (id, user_id, user_role, excursion_id, liked_at)
                values (?, ?, ?, 'cleanup-test', current_timestamp)
                """, UUID.randomUUID(), owner, role);
        assertProtected(favorites, owner, Set.of("FAVORITES_HISTORY"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"OPEN", "SUBMITTED"})
    void protectsUnpublishedReviews(String status) {
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into reviews
                    (id, service_kind, owner_id, supplier_id, booking_reference,
                     leg_index, admin_published, consent_to_publish,
                     created_at, status, version)
                values (?, 'EXCURSION', ?, ?, ?, 0, false, false,
                        current_timestamp, ?, 0)
                """, id, owner, UUID.randomUUID(), id.toString(), status);
        assertProtected(review, owner, Set.of("REVIEW_HISTORY"));
    }

    @Test
    void acceptsEmptyBatches() {
        for (var participant : List.<UnverifiedAccountCleanupParticipant>of(
                credit, support, favorites, review)) {
            assertThat(participant.blockingReasons(Set.of())).isEmpty();
        }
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

    private void seedCredit(UUID owner, String status) {
        jdbc.update("""
                insert into customer_credit_accounts
                    (id, customer_id, status, version)
                values (?, ?, ?, 0)
                """, UUID.randomUUID(), owner, status);
    }

    private void seedPayout(UUID owner, String status) {
        jdbc.update("""
                insert into credit_payout_requests
                    (id, customer_id, amount, currency, destination, status, requested_at)
                values (?, ?, 10, 'EUR', 'Test destination', ?, current_timestamp)
                """, UUID.randomUUID(), owner, status);
    }
}
