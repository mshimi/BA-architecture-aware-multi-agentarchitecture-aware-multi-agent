package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.application.ports.SupplierOptionCandidates;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
/** Reads the existing option identity index and owner snapshot; no new persistence model. */
@Repository
class JdbcSupplierOptionCandidates implements SupplierOptionCandidates {
    private final JdbcTemplate jdbc;private final GygSnapshotCodec codec=new GygSnapshotCodec();
    JdbcSupplierOptionCandidates(DataSource ds){jdbc=new JdbcTemplate(ds);}
    public List<Candidate> after(ChannelEnvironment environment,String after,int limit){
        if(environment==null || limit<1 || limit>1000)throw new IllegalArgumentException("Environment and limit 1-1000 required");
        return jdbc.query("""
            select p.snapshot::text,k.supplier_product_id from gyg_domain_option_keys k
            join gyg_domain_products p on p.storage_key=k.owner_key
            where k.environment=? and p.environment=? and k.supplier_product_id>?
            order by k.supplier_product_id limit ?
            """,(rs,n)->{var p=codec.read(rs.getString("snapshot"),GygProduct.State.class);var id=rs.getString("supplier_product_id");
                return new Candidate(p,p.options().stream().filter(o->o.supplierProductId().value().equals(id)).findFirst().orElseThrow());
            },environment.name(),environment.name(),after==null?"":after,limit);
    }
}
