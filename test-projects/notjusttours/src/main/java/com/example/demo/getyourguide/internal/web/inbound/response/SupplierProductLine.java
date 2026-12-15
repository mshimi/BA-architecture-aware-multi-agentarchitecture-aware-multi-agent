package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** One live product on the supplier self-mapping list. */
@JsonPropertyOrder({"productId", "productTitle"})
public final class SupplierProductLine {

    private final String productId;
    private final String productTitle;

    public SupplierProductLine(String productId, String productTitle) {
        this.productId = productId;
        this.productTitle = productTitle;
    }

    public String getProductId() {
        return productId;
    }

    public String getProductTitle() {
        return productTitle;
    }
}
