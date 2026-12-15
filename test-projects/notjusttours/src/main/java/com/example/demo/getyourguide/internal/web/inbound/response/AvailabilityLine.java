package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;

/**
 * One availability line. {@code vacancies} and {@code vacanciesByCategory} are EITHER/OR — the contract
 * rejects a line carrying both — decided by the by-category mode; per-group products always answer the
 * aggregated count. {@code openingTimes} only for time-period products.
 */
@JsonPropertyOrder({"dateTime", "productId", "vacancies", "cutoffSeconds", "currency", "pricesByCategory", "vacanciesByCategory", "openingTimes"})
public final class AvailabilityLine {

    private final String dateTime;
    private final String productId;
    private final Integer vacancies;
    private final long cutoffSeconds;
    private final String currency;
    private final PricesByCategory pricesByCategory;
    private final List<VacancyByCategory> vacanciesByCategory;
    private final List<OpeningTime> openingTimes;

    public AvailabilityLine(String dateTime, String productId, Integer vacancies, long cutoffSeconds,
            String currency, PricesByCategory pricesByCategory, List<VacancyByCategory> vacanciesByCategory,
            List<OpeningTime> openingTimes) {
        this.dateTime = dateTime;
        this.productId = productId;
        this.vacancies = vacancies;
        this.cutoffSeconds = cutoffSeconds;
        this.currency = currency;
        this.pricesByCategory = pricesByCategory;
        this.vacanciesByCategory = List.copyOf(vacanciesByCategory);
        this.openingTimes = List.copyOf(openingTimes);
    }

    public String getDateTime() {
        return dateTime;
    }

    public String getProductId() {
        return productId;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public Integer getVacancies() {
        return vacancies;
    }

    public long getCutoffSeconds() {
        return cutoffSeconds;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String getCurrency() {
        return currency;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public PricesByCategory getPricesByCategory() {
        return pricesByCategory;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public List<VacancyByCategory> getVacanciesByCategory() {
        return vacanciesByCategory;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public List<OpeningTime> getOpeningTimes() {
        return openingTimes;
    }
}
