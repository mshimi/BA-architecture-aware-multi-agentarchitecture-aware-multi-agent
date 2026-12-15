package com.example.demo.getyourguide.internal.application.usecases;
import java.time.LocalDate;
import java.util.*;
/** Refresh source seats and prepare prices for an inclusive range. Each day commits independently.
 * Retrying the same command preserves completed days and retries failed price preparation. */
public interface RefreshInventoryRangeUseCase {
    RangeReport execute(Command command);
    record Command(UseCaseContract.AdminContext context,UUID poolId,LocalDate from,LocalDate to){}
    record RangeReport(List<DayReport> days){ public RangeReport{days=List.copyOf(days);} }
    record DayReport(LocalDate date,String blockedReason,int preparedDepartures,String error){}
}
