package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.*;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;

@Repository
class GygInventoryPoolRepositoryAdapter implements GygInventoryPoolRepository {
    private final JdbcAggregateStore store;
    GygInventoryPoolRepositoryAdapter(JdbcAggregateStore store) { this.store=store; }
    public List<GygInventoryPool> findAll(ChannelEnvironment env,UUID after,int limit){
        if(limit<1||limit>1000)throw new IllegalArgumentException("Pool page must contain 1–1000 entries");
        var args=new HashMap<String,Object>();args.put("env",env.name());args.put("limit",limit);
        if(after!=null)args.put("after",after);
        return store.read("gyg_domain_inventory_pools","environment=:env"+(after==null?"":" and id>:after"),args,
                GygInventoryPool.State.class,GygInventoryPool::restore," order by id limit :limit");
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public GygInventoryPool save(GygInventoryPool pool) {
        var s=pool.snapshot();
        long version=store.save("gyg_domain_inventory_pools",JdbcAggregateStore.key(s.environment(),s.id()),pool.version(),s,
            Map.of("environment",s.environment().name(),"id",s.id(),"excursion_id",s.excursionId()));
        return GygInventoryPool.restore(s,version);
    }
    public Optional<GygInventoryPool> find(ChannelEnvironment environment, UUID id) {
        return store.read("gyg_domain_inventory_pools","storage_key=:key",Map.of("key",JdbcAggregateStore.key(environment,id)),
            GygInventoryPool.State.class,GygInventoryPool::restore,"").stream().findFirst();
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void lock(ChannelEnvironment environment, UUID id) {
        JdbcAggregateStore.requireTransaction();
        // Canonical resource lock also protects an absent row and all days against default-policy changes.
        store.jdbc.query("select pg_advisory_xact_lock(hashtextextended(:key, 19841))",
            Map.of("key",JdbcAggregateStore.key(environment,id)),(rs,row)->true);
    }
}
