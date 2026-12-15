package com.example.demo.getyourguide.internal.application.usecases;
import java.util.*;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
@Service
public class RefreshInventoryRangeHandler implements RefreshInventoryRangeUseCase {
    private final InventoryAdminUseCase inventory;
    private final PrepareSharedAvailability preparation;
    public RefreshInventoryRangeHandler(InventoryAdminUseCase inventory,PrepareSharedAvailability preparation){this.inventory=inventory;this.preparation=preparation;}
    public RangeReport execute(Command c){
        if(c==null||c.context()==null||c.poolId()==null||c.from()==null||c.to()==null||c.to().isBefore(c.from())||ChronoUnit.DAYS.between(c.from(),c.to())>=120)
            throw new IllegalArgumentException("Choose an inclusive range of 1–120 days");
        String key=c.context().commandKey().orElseThrow();
        if(key.isBlank()||key.length()>150)throw new IllegalArgumentException("Command key must contain 1–150 characters");
        var reports=new ArrayList<DayReport>();var run=new PrepareSharedAvailability.Run();
        for(var date=c.from();!date.isAfter(c.to());date=date.plusDays(1)){
            String blocked=null;
            try {
                var context=new UseCaseContract.AdminContext(c.context().environment(),c.context().actorId(),Optional.of(key+":"+date));
                var pool=inventory.refresh(new InventoryAdminUseCase.Refresh(context,c.poolId(),date));
                blocked=pool.blockedReason();
                int count=preparation.prepare(context.environment(),c.poolId(),date,run);
                reports.add(new DayReport(date,blocked,count,null));
            }catch(RuntimeException failure){reports.add(new DayReport(date,blocked,0,Optional.ofNullable(failure.getMessage()).orElse("Refresh failed; retry this date")));}
        }
        return new RangeReport(reports);
    }
}
