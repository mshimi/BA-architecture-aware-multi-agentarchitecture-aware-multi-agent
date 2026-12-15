package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** One ticket of a booking, as GetYourGuide prints it on the voucher. */
@JsonPropertyOrder({"category", "ticketCode", "ticketCodeType"})
public final class TicketLine {

    private final GygTicketCategory category;
    private final String ticketCode;
    private final GygTicketCodeType ticketCodeType;

    public TicketLine(GygTicketCategory category, String ticketCode, GygTicketCodeType ticketCodeType) {
        this.category = category;
        this.ticketCode = ticketCode;
        this.ticketCodeType = ticketCodeType;
    }

    public GygTicketCategory getCategory() {
        return category;
    }

    public String getTicketCode() {
        return ticketCode;
    }

    public GygTicketCodeType getTicketCodeType() {
        return ticketCodeType;
    }
}
