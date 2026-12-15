package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;

/** One line of the pricing-categories answer; absent bounds are serialized as {@code null}, per the contract. */
@JsonPropertyOrder({"category", "minTicketAmount", "maxTicketAmount", "groupSizeMin", "groupSizeMax", "ageFrom", "ageTo", "bookingCategory", "price"})
public final class PricingCategoryLine {

    private final GygTicketCategory category;
    private final Integer minTicketAmount;
    private final Integer maxTicketAmount;
    private final Integer groupSizeMin;
    private final Integer groupSizeMax;
    private final Integer ageFrom;
    private final Integer ageTo;
    private final GygBookingCategory bookingCategory;
    private final List<PriceLine> price;

    public PricingCategoryLine(GygTicketCategory category, Integer minTicketAmount, Integer maxTicketAmount, Integer groupSizeMin, Integer groupSizeMax, Integer ageFrom, Integer ageTo, GygBookingCategory bookingCategory, List<PriceLine> price) {
        this.category = category;
        this.minTicketAmount = minTicketAmount;
        this.maxTicketAmount = maxTicketAmount;
        this.groupSizeMin = groupSizeMin;
        this.groupSizeMax = groupSizeMax;
        this.ageFrom = ageFrom;
        this.ageTo = ageTo;
        this.bookingCategory = bookingCategory;
        this.price = List.copyOf(price);
    }

    public GygTicketCategory getCategory() {
        return category;
    }

    public Integer getMinTicketAmount() {
        return minTicketAmount;
    }

    public Integer getMaxTicketAmount() {
        return maxTicketAmount;
    }

    public Integer getGroupSizeMin() {
        return groupSizeMin;
    }

    public Integer getGroupSizeMax() {
        return groupSizeMax;
    }

    public Integer getAgeFrom() {
        return ageFrom;
    }

    public Integer getAgeTo() {
        return ageTo;
    }

    public GygBookingCategory getBookingCategory() {
        return bookingCategory;
    }

    public List<PriceLine> getPrice() {
        return price;
    }
}
