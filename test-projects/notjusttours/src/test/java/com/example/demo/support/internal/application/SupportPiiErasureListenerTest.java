package com.example.demo.support.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.IamEvent;
import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.SupportTicketRepository;
import com.example.demo.support.internal.domain.TicketCategory;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.Scenario;

/**
 * The support side of account erasure, through the real async listener: every ticket of the deleted user
 * loses its cached identity, an open one is closed, other users' tickets are untouched — and the aggregate
 * operations behind it are idempotent, so a redelivered event can change nothing.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
class SupportPiiErasureListenerTest {

    @Autowired
    SupportTicketRepository tickets;

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    private final UUID deleted = UUID.randomUUID();
    private final UUID bystander = UUID.randomUUID();

    @org.junit.jupiter.api.AfterEach
    void cleanUp() {
        // Committed for real (the async listener needs commits) — remove exactly what this test wrote, or
        // the leftover OPEN ticket inflates every later inbox/stats assertion in the shared database.
        jdbc.update("delete from support_tickets where user_id in (?, ?)", deleted, bystander);
    }

    @Test
    void erasesIdentityClosesOpenTicketsAndLeavesStrangersAlone(Scenario scenario) {
        UUID openId = tickets.save(SupportTicket.openByCustomer(deleted, "gone@example.com", "Gone Person",
                "please help with my booking", null, TicketCategory.OTHER)).id();
        SupportTicket closedBefore = SupportTicket.openByCustomer(deleted, "gone@example.com", "Gone Person",
                "an older matter", null, TicketCategory.OTHER);
        closedBefore.close(UUID.randomUUID());
        UUID closedId = tickets.save(closedBefore).id();
        UUID strangerId = tickets.save(SupportTicket.openByCustomer(bystander, "here@example.com", "Still Here",
                "unrelated question", null, TicketCategory.OTHER)).id();

        scenario.publish(new IamEvent.UserDeleted(deleted))
                .andWaitForStateChange(() -> tickets.findById(openId)
                        .filter(ticket -> ticket.customerEmail() == null)
                        .orElse(null))
                .andVerify(erasedOpen -> {
                    assertThat(erasedOpen.customerName()).isNull();
                    assertThat(erasedOpen.isClosed()).isTrue(); // nobody is left to answer

                    SupportTicket erasedClosed = tickets.findById(closedId).orElseThrow();
                    assertThat(erasedClosed.customerEmail()).isNull();
                    assertThat(erasedClosed.isClosed()).isTrue();

                    SupportTicket untouched = tickets.findById(strangerId).orElseThrow();
                    assertThat(untouched.customerEmail()).isEqualTo("here@example.com");
                    assertThat(untouched.isClosed()).isFalse();

                    // Idempotence lives on the aggregate: a redelivery finds nothing left to change.
                    assertThat(erasedOpen.eraseCustomerIdentity()).isFalse();
                    assertThat(erasedOpen.close(null)).isFalse();
                });
    }
}
