package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;

/** {@code GET /1/suppliers/{supplierId}/products/} -> {@code data}. */
@JsonPropertyOrder({"supplierId", "supplierName", "products"})
public final class SupplierProductsResponse {

    private final String supplierId;
    private final String supplierName;
    private final List<SupplierProductLine> products;

    public SupplierProductsResponse(String supplierId, String supplierName, List<SupplierProductLine> products) {
        this.supplierId = supplierId;
        this.supplierName = supplierName;
        this.products = List.copyOf(products);
    }

    public String getSupplierId() {
        return supplierId;
    }

    public String getSupplierName() {
        return supplierName;
    }

    public List<SupplierProductLine> getProducts() {
        return products;
    }
}
