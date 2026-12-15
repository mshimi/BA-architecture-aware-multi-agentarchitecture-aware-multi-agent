package com.example.demo.getyourguide.internal.external;

import com.example.demo.getyourguide.internal.application.ports.OptionNetQuoteGateway;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.PreviewPriceCalculation;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
class CatalogOptionNetQuoteGateway implements OptionNetQuoteGateway {
    private final CatalogSourceHttpClient quotes;
    private final CatalogSourceHttpClient sources;
    CatalogOptionNetQuoteGateway(CatalogSourceHttpClient client){this.quotes=client;this.sources=client;}
    public Result<Quote,Failure> quote(ExcursionMapping mapping,LocalDate date,LocalTime time,int adults,List<Integer> ages) {
        var source=sources.get(mapping.excursionId(),"",CatalogSourceHttpClient.Source.class);
        if(source.isEmpty())return Result.failure(new Failure("SOURCE_MISSING","Source excursion is unavailable"));
        var attendance=mapping.attendance();
        if(attendance==null)return Result.failure(new Failure("ATTENDANCE_MISSING","Configure the option source attendance first"));
        UUID area=attendance.areaId();Money override=null;
        if(attendance.pickupGroup()!=null) {
            var group=attendance.pickupGroup();
            for(var member:group.areas()) if(source.get().transfers().stream().noneMatch(t->t.areaId().equals(member.areaId()) && t.currency()==group.currency()))
                return Result.failure(new Failure("PICKUP_UNAVAILABLE","A grouped pickup area is no longer covered in the saved currency"));
            area=group.areas().getFirst().areaId();override=new Money(group.transferAmount(),group.currency());
        }
        if(attendance.kind()==DraftAttendance.Kind.MEETING_POINT && "REQUIRED".equals(source.get().pickupRequirement()))
            return Result.failure(new Failure("PICKUP_REQUIRED","The source now requires pickup"));
        var result=quotes.quote(new CatalogSourceHttpClient.QuoteRequest(mapping.excursionId(),date,time,adults,ages,area,override));
        if(result.failure()!=null) return Result.failure(new Failure(result.failure().code(),result.failure().message()));
        var q=result.quote();
        return Result.success(new Quote(q.zoneId(),q.onRequest(),q.scheduleId(),q.priceRuleId(),q.excursionNet(),q.transferNet(),
            q.units().stream().map(line->new PreviewPriceCalculation.NetLine(line.label(),line.quantity(),line.excursionNet(),line.transferNet())).toList()));
    }
}
