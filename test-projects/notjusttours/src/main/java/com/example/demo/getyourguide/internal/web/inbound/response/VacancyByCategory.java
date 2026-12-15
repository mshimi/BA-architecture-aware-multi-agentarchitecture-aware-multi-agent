package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** Availability by ticket category: one category vacancies on an availability line. */
@JsonPropertyOrder({"category", "vacancies"})
public final class VacancyByCategory {

    private final GygTicketCategory category;
    private final int vacancies;

    public VacancyByCategory(GygTicketCategory category, int vacancies) {
        this.category = category;
        this.vacancies = vacancies;
    }

    public GygTicketCategory getCategory() {
        return category;
    }

    public int getVacancies() {
        return vacancies;
    }
}
