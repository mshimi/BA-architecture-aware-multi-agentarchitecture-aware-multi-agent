package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.application.ports.AvailabilityPushLedger;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.external.GygSupplierApiClient.SlotVacancies;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Repository;

/** PostgreSQL inbox and desired/accepted ledger, using the surrounding transaction. */
@Repository
public class JdbcAvailabilityPushLedger implements AvailabilityPushLedger {
    private final JdbcAggregateStore store;
    private final GygSnapshotCodec codec=new GygSnapshotCodec();
    public JdbcAvailabilityPushLedger(JdbcAggregateStore store) { this.store=store; }
    public boolean lockPlanner() { return lock(19844); }
    public boolean lockSender() { return lock(19845); }
    private boolean lock(int key) {
        return Boolean.TRUE.equals(store.jdbc.queryForObject("select pg_try_advisory_xact_lock(:key)",Map.of("key",key),Boolean.class));
    }
    public List<Change> claimChanges(int limit) {
        return store.jdbc.query("select id,environment,pool_id,activity_date from gyg_inventory_changes where delivered_at is null order by id limit :limit for update skip locked",Map.of("limit",limit),
            (rs,row)->new Change(rs.getLong(1),ChannelEnvironment.valueOf(rs.getString(2)),rs.getObject(3,UUID.class),rs.getObject(4,LocalDate.class)));
    }
    public void acknowledgeChanges(List<Change> changes, Instant now) {
        if(!changes.isEmpty())store.jdbc.update("update gyg_inventory_changes set delivered_at=:now where id in (:ids)",Map.of("now",Timestamp.from(now),"ids",changes.stream().map(Change::id).toList()));
    }
    public void retainChangesSince(Instant before) {
        store.jdbc.update("delete from gyg_inventory_changes where delivered_at<:before",Map.of("before",Timestamp.from(before)));
    }
    public List<SlotVacancies> plannedSlots(ChannelEnvironment env,String option,Instant from,Instant until) {
        var args=args(env,option);args.put("from",Timestamp.from(from));args.put("until",Timestamp.from(until));
        return store.jdbc.query("select desired::text from gyg_availability_pushes where environment=:env and supplier_product_id=:option and start_instant between :from and :until",args,
            (rs,row)->codec.read(rs.getString(1),SlotVacancies.class));
    }
    public void plan(ChannelEnvironment env,String option,SlotVacancies slot,Instant now) {
        var args=args(env,option);args.put("start",Timestamp.from(slot.dateTime().toInstant()));args.put("data",codec.write(slot));args.put("now",Timestamp.from(now));
        store.jdbc.update("""
            insert into gyg_availability_pushes(environment,supplier_product_id,start_instant,desired,next_attempt_at,updated_at)
            values(:env,:option,:start,cast(:data as jsonb),:now,:now)
            on conflict(environment,supplier_product_id,start_instant) do update set
              desired=excluded.desired,pending=(gyg_availability_pushes.sent is distinct from excluded.desired),
              attempts=0,next_attempt_at=:now,last_error=null,updated_at=:now
            where gyg_availability_pushes.desired is distinct from excluded.desired or gyg_availability_pushes.last_error='INVALID_PRODUCT'
            """,args);
    }
    public int requestsSince(Instant before) {
        store.jdbc.update("delete from gyg_push_requests where attempted_at<:before",Map.of("before",Timestamp.from(before)));
        return Objects.requireNonNull(store.jdbc.queryForObject("select count(*) from gyg_push_requests",Map.of(),Integer.class));
    }
    public List<Pending> due(Instant now,int limit) {
        var keys=store.jdbc.query("select environment,supplier_product_id from gyg_availability_pushes where pending and next_attempt_at<=:now order by next_attempt_at,environment,supplier_product_id limit 1",Map.of("now",Timestamp.from(now)),
            (rs,row)->Map.of("env",rs.getString(1),"option",rs.getString(2)));
        if(keys.isEmpty())return List.of();
        var args=new HashMap<String,Object>(keys.getFirst());args.put("now",Timestamp.from(now));args.put("limit",limit);
        return store.jdbc.query("select environment,supplier_product_id,start_instant,desired::text,attempts from gyg_availability_pushes where environment=:env and supplier_product_id=:option and pending and next_attempt_at<=:now order by start_instant limit :limit for update",args,
            (rs,row)->new Pending(ChannelEnvironment.valueOf(rs.getString(1)),rs.getString(2),rs.getTimestamp(3).toInstant(),codec.read(rs.getString(4),SlotVacancies.class),rs.getInt(5)));
    }
    public void attempted(Instant now) { store.jdbc.update("insert into gyg_push_requests(attempted_at) values(:now)",Map.of("now",Timestamp.from(now))); }
    public void accepted(Pending item,Instant now) {
        store.jdbc.update("update gyg_availability_pushes set sent=desired,pending=false,attempts=0,last_error=null,updated_at=:now where environment=:env and supplier_product_id=:option and start_instant=:start",args(item,now));
    }
    public void failed(Pending item,String error,boolean pending,Instant retry,Instant now) {
        var args=args(item,now);args.put("error",error);args.put("pending",pending);args.put("retry",Timestamp.from(retry));
        store.jdbc.update("update gyg_availability_pushes set pending=:pending,attempts=attempts+1,next_attempt_at=:retry,last_error=:error,updated_at=:now where environment=:env and supplier_product_id=:option and start_instant=:start",args);
    }
    public void abandonOption(ChannelEnvironment env,String option) {
        store.jdbc.update("update gyg_availability_pushes set pending=false,last_error='INVALID_PRODUCT' where environment=:env and supplier_product_id=:option and pending",args(env,option));
    }
    private static Map<String,Object> args(ChannelEnvironment env,String option) {
        var args=new HashMap<String,Object>();args.put("env",env.name());args.put("option",option);return args;
    }
    private static Map<String,Object> args(Pending item,Instant now) {
        var args=args(item.environment(),item.option());args.put("start",Timestamp.from(item.start()));args.put("now",Timestamp.from(now));return args;
    }
}
