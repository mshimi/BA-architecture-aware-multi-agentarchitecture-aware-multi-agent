package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;

/** {@code POST /1/book/} -> {@code data}: one ticket per person and the booking reference. */
@JsonPropertyOrder({"tickets", "bookingReference"})
public final class BookedResponse {

    private final List<TicketLine> tickets;
    private final String bookingReference;

    public BookedResponse(List<TicketLine> tickets, String bookingReference) {
        this.tickets = List.copyOf(tickets);
        this.bookingReference = bookingReference;
    }

    public List<TicketLine> getTickets() {
        return tickets;
    }

    public String getBookingReference() {
        return bookingReference;
    }
}
