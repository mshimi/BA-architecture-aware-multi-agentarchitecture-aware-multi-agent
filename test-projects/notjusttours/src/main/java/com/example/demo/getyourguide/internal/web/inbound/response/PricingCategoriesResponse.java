package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;

/** {@code GET /1/products/{productId}/pricing-categories/} -> {@code data}. */
@JsonPropertyOrder({"pricingCategories"})
public final class PricingCategoriesResponse {

    private final List<PricingCategoryLine> pricingCategories;

    public PricingCategoriesResponse(List<PricingCategoryLine> pricingCategories) {
        this.pricingCategories = List.copyOf(pricingCategories);
    }

    public List<PricingCategoryLine> getPricingCategories() {
        return pricingCategories;
    }
}
