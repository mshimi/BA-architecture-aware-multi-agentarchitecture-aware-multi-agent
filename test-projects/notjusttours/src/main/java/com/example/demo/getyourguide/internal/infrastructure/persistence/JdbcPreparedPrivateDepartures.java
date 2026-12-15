package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.stereotype.Repository;
@Repository
class JdbcPreparedPrivateDepartures implements PreparedPrivateDepartureRepository {
    private final JdbcAggregateStore store;private final GygSnapshotCodec codec=new GygSnapshotCodec();
    JdbcPreparedPrivateDepartures(JdbcAggregateStore store) { this.store=store; }
    public void save(PreparedPrivateDeparture d) {
        JdbcAggregateStore.requireTransaction();
        store.jdbc.update("insert into gyg_private_departures(environment,supplier_product_id,start_instant,snapshot) values(:env,:option,:start,cast(:data as jsonb)) on conflict(environment,supplier_product_id,start_instant) do update set snapshot=excluded.snapshot",
            Map.of("env",d.environment().name(),"option",d.supplierProductId().value(),"start",Timestamp.from(d.start().toInstant()),"data",codec.write(d)));
    }
    public Optional<PreparedPrivateDeparture> find(ChannelEnvironment env,SupplierProductId option,Instant start) { return find(env,option,start,start).stream().findFirst(); }
    public List<PreparedPrivateDeparture> find(ChannelEnvironment env,SupplierProductId option,Instant from,Instant until) {
        return store.jdbc.query("select snapshot::text from gyg_private_departures where environment=:env and supplier_product_id=:option and start_instant between :from and :until order by start_instant",
            Map.of("env",env.name(),"option",option.value(),"from",Timestamp.from(from),"until",Timestamp.from(until)),(rs,row)->codec.read(rs.getString(1),PreparedPrivateDeparture.class));
    }
}
