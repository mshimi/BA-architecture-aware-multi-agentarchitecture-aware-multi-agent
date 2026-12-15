package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.stereotype.Repository;
@Repository
class JdbcInventoryJournal implements InventoryChanges, InventoryCommandJournal {
    private final JdbcAggregateStore store;
    private final GygSnapshotCodec codec=new GygSnapshotCodec();
    JdbcInventoryJournal(JdbcAggregateStore store) { this.store=store; }
    public void record(ChannelEnvironment environment,UUID poolId,LocalDate date) {
        JdbcAggregateStore.requireTransaction();
        var params=new HashMap<String,Object>(); params.put("env",environment.name()); params.put("pool",poolId); params.put("date",date);
        store.jdbc.update("insert into gyg_inventory_changes(environment,pool_id,activity_date) values(:env,:pool,:date)",params);
    }
    public <T> T execute(ChannelEnvironment environment,String key,Object payload,Class<T> type,Supplier<T> operation) {
        JdbcAggregateStore.requireTransaction();
        if(key==null || key.isBlank() || key.length()>200) throw new IllegalArgumentException("A command key of 1–200 characters is required");
        String json=codec.write(payload);
        var params=new HashMap<String,Object>(); params.put("env",environment.name()); params.put("key",key); params.put("payload",json);
        store.jdbc.query("select pg_advisory_xact_lock(hashtextextended(:env || ':' || :key,19842))",params,(rs,row)->true);
        var found=store.jdbc.query("select response::text, payload=cast(:payload as jsonb) as matches from gyg_inventory_commands where environment=:env and command_key=:key",params,
            (rs,row)->new Saved(rs.getString(1),rs.getBoolean(2)));
        if(!found.isEmpty()) {
            if(!found.getFirst().matches()) throw new IllegalArgumentException("Idempotency key was already used for a different inventory command");
            return codec.read(found.getFirst().response(),type);
        }
        T result=operation.get(); params.put("response",codec.write(result));
        store.jdbc.update("insert into gyg_inventory_commands(environment,command_key,payload,response) values(:env,:key,cast(:payload as jsonb),cast(:response as jsonb))",params);
        return result;
    }
    record Saved(String response,boolean matches) {}
}
