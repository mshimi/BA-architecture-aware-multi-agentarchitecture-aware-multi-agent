package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.cron.CronJob;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Bounded scheduler work; a failed hold/environment cannot starve other environments. */
@Component
public class GygExpireHoldsJob implements CronJob {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(GygExpireHoldsJob.class);
    private final ExpireHoldsUseCase expiry;
    public GygExpireHoldsJob(ExpireHoldsUseCase expiry){this.expiry=expiry;}
    public String name(){return "gyg-expire-holds";}
    public void run(){
        for(var env:ChannelEnvironment.values()) try {
            for(int page=0;page<10;page++) {
                var result=expiry.execute(new ExpireHoldsUseCase.Command(env,new UseCaseContract.PageRequest(100,Optional.empty())));
                boolean more=result.fold(response -> {
                    response.holds().forEach(hold -> hold.outcome().fold(ok -> ok, failure -> {
                        log.warn("GYG hold expiry in {}: {}",env,failure.message()); return null;
                    }));
                    return response.nextCursor().isPresent();
                },failure -> {log.warn("GYG expiry in {}: {}",env,failure.message());return false;});
                if(!more)break;
            }
        } catch(RuntimeException failure){log.error("GYG expiry failed in {}",env,failure);}
    }
}
