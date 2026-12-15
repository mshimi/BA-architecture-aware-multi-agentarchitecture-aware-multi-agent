package com.example.demo.catalog;
import java.time.*;
import java.util.*;
/** Version 1 transport facts for channel inventory. Holds exclude commitments owned by the channel.
 * Capacity components remain separate; consumers must reject unsupported mixed topology. */
public interface ChannelSeatQueries {
    Optional<SeatFacts> seats(UUID excursionId,LocalDate from,LocalDate to);
    record SeatFacts(int schemaVersion,UUID excursionId,String zoneId,boolean sellable,Instant observedAt,List<Day> days){}
    record Day(LocalDate date,List<Slot> slots,int heldOnDay){}
    record Slot(LocalTime startTime,int perDepartureCapacity,int pooledCapacity,int heldOnSlot,boolean stopSale){}
}
