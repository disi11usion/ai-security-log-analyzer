package com.aisecurityloganalyzer.demo.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.demo.model.SshAlert;
import com.aisecurityloganalyzer.demo.model.SshEvent;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class SshAlertRepository {

    private static final RowMapper<SshAlert> ALERT_MAPPER = (row, index) -> new SshAlert(
            row.getObject("id", UUID.class),
            row.getString("source_key"),
            row.getString("source_ip"),
            row.getString("rule_code"),
            row.getObject("window_start", OffsetDateTime.class),
            row.getLong("hit_count")
    );

    private final JdbcClient jdbc;
    private final String upsertWindowAlert;
    private final String listRecent;
    private final String findById;

    SshAlertRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.upsertWindowAlert = sql.load("alert/upsert-window-alert.sql");
        this.listRecent = sql.load("alert/list-recent.sql");
        this.findById = sql.load("alert/find-by-id.sql");
    }

    public int upsert(UUID sourceId, String sourceIp, String ruleCode, SshEvent.Type type,
               OffsetDateTime windowStart, OffsetDateTime windowEnd, int threshold) {
        return jdbc.sql(upsertWindowAlert)
                .param("sourceId", sourceId)
                .param("sourceIp", sourceIp)
                .param("ruleCode", ruleCode)
                .param("eventType", type.name())
                .param("windowStart", windowStart)
                .param("windowEnd", windowEnd)
                .param("threshold", threshold)
                .update();
    }

    public List<SshAlert> listRecent() {
        return jdbc.sql(listRecent).query(ALERT_MAPPER).list();
    }

    public Optional<SshAlert> findById(UUID alertId) {
        return jdbc.sql(findById).param("id", alertId).query(ALERT_MAPPER).optional();
    }
}
