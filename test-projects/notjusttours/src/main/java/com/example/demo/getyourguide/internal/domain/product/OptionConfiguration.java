package com.example.demo.getyourguide.internal.domain.product;

import com.example.demo.getyourguide.internal.domain.inventory.InventoryBinding;
import com.example.demo.getyourguide.internal.domain.product.attendance.Attendance;
import com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy;
import com.example.demo.getyourguide.internal.domain.shared.ChannelBookingTerms;

/** Immutable option configuration; language may be absent when not restricted. */
public record OptionConfiguration(
        Attendance attendance,
        LanguageSelection language,
        OptionSchedulePolicy schedule,
        TicketingPolicy ticketing,
        RetailPricingPolicy pricing,
        InventoryBinding inventory,
        SourceEligibilityPolicy sourceEligibility,
        ChannelBookingTerms bookingTerms) {
}

