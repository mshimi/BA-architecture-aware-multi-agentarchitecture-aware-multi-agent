package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.domain.configuration.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcGygConfigurationRepository implements GygConfigurationRepository {
    private final JdbcTemplate jdbc;
    public JdbcGygConfigurationRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public Optional<GygConfiguration> find(ChannelEnvironment env) {
        return jdbc.query("select * from gyg_configuration where environment=?", (rs,n)->new GygConfiguration(env,rs.getLong("version"),
            rs.getBigDecimal("commission_percentage"),rs.getInt("minimum_lead_hours"),rs.getObject("updated_by",UUID.class),rs.getTimestamp("updated_at").toInstant()),env.name()).stream().findFirst();
    }
    public GygConfiguration save(GygConfiguration c,long expected) {
        if(c.version()!=expected+1) throw new IllegalArgumentException("Invalid next configuration version");
        int changed=expected==-1 ? jdbc.update("insert into gyg_configuration(environment,version,commission_percentage,minimum_lead_hours,updated_by,updated_at) values(?,?,?,?,?,?) on conflict(environment) do nothing",
            c.environment().name(),c.version(),c.commissionPercentage(),c.minimumLeadHours(),c.updatedBy(),Timestamp.from(c.updatedAt()))
            : jdbc.update("update gyg_configuration set version=?,commission_percentage=?,minimum_lead_hours=?,updated_by=?,updated_at=? where environment=? and version=?",
            c.version(),c.commissionPercentage(),c.minimumLeadHours(),c.updatedBy(),Timestamp.from(c.updatedAt()),c.environment().name(),expected);
        if(changed!=1) throw new GygRepositoryConflictException("GYG settings changed. Reopen the dialog before saving.");
        return c;
    }
}
