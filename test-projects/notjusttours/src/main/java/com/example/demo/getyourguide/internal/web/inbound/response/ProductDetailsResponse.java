package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** {@code GET /1/products/{productId}} -> {@code data}. */
@JsonPropertyOrder({"supplierId", "productTitle", "productDescription", "destinationLocation", "configuration"})
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class ProductDetailsResponse {

    private final String supplierId;
    private final String productTitle;
    private final String productDescription;
    private final DestinationLocation destinationLocation;
    private final ProductConfiguration configuration;

    public ProductDetailsResponse(String supplierId, String productTitle, String productDescription, DestinationLocation destinationLocation, ProductConfiguration configuration) {
        this.supplierId = supplierId;
        this.productTitle = productTitle;
        this.productDescription = productDescription;
        this.destinationLocation = destinationLocation;
        this.configuration = configuration;
    }

    public String getSupplierId() {
        return supplierId;
    }

    public String getProductTitle() {
        return productTitle;
    }

    public String getProductDescription() {
        return productDescription;
    }

    public DestinationLocation getDestinationLocation() {
        return destinationLocation;
    }

    public ProductConfiguration getConfiguration() {
        return configuration;
    }
}
