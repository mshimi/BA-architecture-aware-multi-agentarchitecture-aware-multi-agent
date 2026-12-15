package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.PreviewPriceCalculation.Quantity;
import com.example.demo.shared.domain.Result;
import java.time.*;
import java.util.*;

/** UC-06 pricing slice: read one saved option and calculate a dated sample without reserving or changing it.
 * Requires current owner version, saved schedule/pricing and a source-compatible party/departure.
 * Explicit managed category quantities are illustrative until ticketing ages/limits and full readiness are implemented.
 * Source NET excludes offers; selected pickup is included once. No implicit FX, publication or sales activation.
 */
public interface PreviewOptionPriceUseCase {
    Result<Response,Failure> execute(Query query);
    record Query(AdminContext context,UUID productId,UUID optionId,long expectedVersion,LocalDate date,
                 LocalTime time,int adults,List<Integer> childAges,List<Quantity> quantities) {}
    record Response(long productVersion,long configurationRevision,OffsetDateTime departure,String zoneId,
                    Instant quotedAt,String sourceCurrency,String excursionNet,String transferNet,String completeNet,
                    String sellingCurrency,List<Line> lines,String sellingTotal,UUID sourceScheduleId,UUID sourcePriceRuleId,
                    List<String> notices) {}
    record Line(String label,int quantity,String unitPrice,String total) {}
}
