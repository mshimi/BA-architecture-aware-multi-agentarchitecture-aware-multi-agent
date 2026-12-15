package com.example.demo.getyourguide.internal.web.inbound.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;

/**
 * {@code GET /1/products/{productId}/addons/} -> {@code data}. Real products sell no add-ons over this
 * channel and answer {@link #NONE}; the certification add-ons product answers its fixed lines.
 */
@JsonPropertyOrder({"addons"})
public final class AddonsResponse {

    public static final AddonsResponse NONE = new AddonsResponse(List.of());

    private final List<AddonLine> addons;

    public AddonsResponse(List<AddonLine> addons) {
        this.addons = List.copyOf(addons);
    }


    public List<AddonLine> getAddons() {
        return addons;
    }
}
