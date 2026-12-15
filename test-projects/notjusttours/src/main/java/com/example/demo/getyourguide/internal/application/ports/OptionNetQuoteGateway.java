package com.example.demo.getyourguide.internal.application.ports;

import com.example.demo.getyourguide.internal.domain.product.ExcursionMapping;
import com.example.demo.getyourguide.internal.domain.product.pricing.PreviewPriceCalculation;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import java.time.*;
import java.util.*;

/** Supplies dated source NET for an admin sample; outages must not become zero costs or sold-out results. */
public interface OptionNetQuoteGateway {
    Result<Quote,Failure> quote(ExcursionMapping mapping,LocalDate date,LocalTime time,int adults,List<Integer> childAges);
    record Quote(String zoneId,boolean onRequest,UUID scheduleId,UUID priceRuleId,Money excursionNet,
                 Money transferNet,List<PreviewPriceCalculation.NetLine> lines) { public Quote { lines=List.copyOf(lines); } }
    record Failure(String code,String message) {}
}
