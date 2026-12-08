package com.aisecurityloganalyzer.detection.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.detection.model.AlertEvidence;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.detection.model.SecurityAlert;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class DetectionRepository {

    private static final RowMapper<SecurityAlert> ALERT_MAPPER = (row, index) -> new SecurityAlert(
            row.getObject("id", UUID.class), row.getString("source_key"), row.getString("source_ip"),
            row.getString("rule_code"), row.getObject("window_start", OffsetDateTime.class), row.getLong("hit_count")
    );

    private final JdbcClient jdbc;
    private final String upsertStart;
    private final String upsertEnd;
    private final String eventScope;
    private final String byStatus;
    private final String selectEvidence;
    private final String paginateEvidence;
    private final String listRecent;
    private final String findById;

    DetectionRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        upsertStart = sql.load("alert/upsert-window-alert.sql");
        upsertEnd = sql.load("alert/threshold-and-conflict.sql");
        eventScope = sql.load("event/in-rule-window.sql");
        byStatus = sql.load("event/in-status-range.sql");
        selectEvidence = sql.load("event/list-alert-evidence.sql");
        paginateEvidence = sql.load("event/paginate-evidence.sql");
        listRecent = sql.load("alert/list-recent.sql");
        findById = sql.load("alert/find-by-id.sql");
    }

    public int upsert(UUID sourceId, String sourceIp, DetectionRule rule, OffsetDateTime start) {
        return inWindow(upsertStart, upsertEnd, sourceId, sourceIp, rule, start)
                .param("ruleCode", rule.definition().code())
                .param("threshold", rule.definition().threshold())
                .update();
    }

    public List<SecurityAlert> listRecent() {
        return jdbc.sql(listRecent).query(ALERT_MAPPER).list();
    }

    public Optional<StoredAlert> findById(UUID alertId) {
        return jdbc.sql(findById).param("id", alertId)
                .query((row, index) -> new StoredAlert(row.getObject("source_id", UUID.class),
                        ALERT_MAPPER.mapRow(row, index)))
                .optional();
    }

    public List<AlertEvidence> listEvidence(StoredAlert stored, DetectionRule rule, int size, long offset) {
        SecurityAlert alert = stored.alert();
        return inWindow(selectEvidence, paginateEvidence, stored.sourceId(), alert.sourceIp(), rule, alert.windowStart())
                .param("size", size).param("offset", offset)
                .query((row, index) -> new AlertEvidence(
                        row.getObject("id", UUID.class),
                        row.getString("external_event_id"),
                        row.getObject("event_time", OffsetDateTime.class),
                        row.getString("http_method"),
                        row.getString("request_path"),
                        row.getObject("http_status", Integer.class)))
                .list();
    }

    private JdbcClient.StatementSpec inWindow(String select, String suffix, UUID sourceId, String ip,
                                              DetectionRule rule, OffsetDateTime start) {
        DetectionRule.StatusRange range = rule.statusRange();
        String scope = range == null ? eventScope : eventScope + "\n" + byStatus;
        var statement = jdbc.sql(String.join("\n", select, scope, suffix))
                .param("sourceId", sourceId)
                .param("sourceIp", ip)
                .param("eventType", rule.eventType().name())
                .param("windowStart", start)
                .param("windowEnd", start.plusMinutes(rule.definition().windowMinutes()));
        return range == null ? statement : statement.param("statusFrom", range.from()).param("statusTo", range.to());
    }

    public record StoredAlert(UUID sourceId, SecurityAlert alert) { }
}
