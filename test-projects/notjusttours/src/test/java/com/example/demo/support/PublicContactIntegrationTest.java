package com.example.demo.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.support.internal.application.OpenContactTicketUseCase;
import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.SupportTicketRepository;
import com.example.demo.support.internal.domain.TicketCategory;
import com.example.demo.support.internal.domain.TicketMessageRepository;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The public contact form: an anonymous POST opens a real support ticket (synthetic owner, denormalized
 * contact, reference → BOOKING category) and answers a bodiless 202 — no ticket id for an anonymous caller
 * to probe. Validation happens at the edge; each submission is its own ticket, so the one-open-ticket
 * index never collides.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PublicContactIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    OpenContactTicketUseCase openTicket;

    @Autowired
    SupportTicketRepository tickets;

    @Autowired
    TicketMessageRepository messages;

    @Test
    void anAnonymousPostOpensATicketAndAnswers202WithNoBody() throws Exception {
        mockMvc.perform(post("/api/public/contact")
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Ada Lovelace","email":"ada@example.com",
                                 "subject":"Question about pickup","message":"When exactly are we picked up?"}
                                """))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));
    }

    @Test
    void theTicketCarriesTheContactAndTheReferenceSelectsTheBookingCategory() {
        UUID id = openTicket.execute(new OpenContactTicketUseCase.Command(
                "Ada Lovelace", "ada@example.com", "Pickup time", "BKG-ABC123", "When are we picked up?"));

        SupportTicket ticket = tickets.findById(id).orElseThrow();
        assertThat(ticket.customerEmail()).isEqualTo("ada@example.com");
        assertThat(ticket.customerName()).isEqualTo("Ada Lovelace");
        assertThat(ticket.category()).isEqualTo(TicketCategory.BOOKING);
        assertThat(messages.findByTicket(id)).hasSize(1);
        assertThat(messages.findByTicket(id).getFirst().body())
                .contains("Pickup time").contains("BKG-ABC123").contains("When are we picked up?");
    }

    @Test
    void twoSubmissionsNeverCollideOnTheOneOpenTicketIndex() {
        UUID first = openTicket.execute(new OpenContactTicketUseCase.Command(
                "A", "a@example.com", null, null, "first"));
        UUID second = openTicket.execute(new OpenContactTicketUseCase.Command(
                "A", "a@example.com", null, null, "second"));
        assertThat(first).isNotEqualTo(second);
        assertThat(tickets.findById(second).orElseThrow().category()).isEqualTo(TicketCategory.OTHER);
    }

    @Test
    void aMissingMessageIsRefused() throws Exception {
        mockMvc.perform(post("/api/public/contact")
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"email\":\"a@example.com\"}"))
                .andExpect(status().isBadRequest());
    }
}
