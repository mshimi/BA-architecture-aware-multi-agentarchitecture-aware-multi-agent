package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.stereotype.Repository;
@Repository
class JdbcPreparedOptionDepartures implements PreparedOptionDepartureRepository {
    private final JdbcAggregateStore store;private final GygSnapshotCodec codec=new GygSnapshotCodec();
    JdbcPreparedOptionDepartures(JdbcAggregateStore store){this.store=store;}
    public void save(PreparedOptionDeparture d){
        JdbcAggregateStore.requireTransaction();
        store.jdbc.update("insert into gyg_option_departures(environment,supplier_product_id,start_instant,snapshot) values(:env,:option,:start,cast(:data as jsonb)) on conflict(environment,supplier_product_id,start_instant) do update set snapshot=excluded.snapshot",
            Map.of("env",d.environment().name(),"option",d.supplierProductId().value(),"start",Timestamp.from(d.start()),"data",codec.write(d)));
    }
    public List<PreparedOptionDeparture> find(ChannelEnvironment env,SupplierProductId option,Instant from,Instant until){
        return store.jdbc.query("select snapshot::text from gyg_option_departures where environment=:env and supplier_product_id=:option and start_instant between :from and :until order by start_instant",
            Map.of("env",env.name(),"option",option.value(),"from",Timestamp.from(from),"until",Timestamp.from(until)),(rs,row)->codec.read(rs.getString(1),PreparedOptionDeparture.class));
    }
}
