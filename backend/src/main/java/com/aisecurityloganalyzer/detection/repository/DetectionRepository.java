package com.aisecurityloganalyzer.detection.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.detection.model.AlertEvidence;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.detection.model.SecurityAlert;
import com.aisecurityloganalyzer.detection.model.WindowEvidence;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.function.Function;
import java.util.UUID;

@Repository
public class DetectionRepository {

    private static final RowMapper<SecurityAlert> ALERT_MAPPER = (row, index) -> new SecurityAlert(
            row.getObject("id", UUID.class), row.getString("source_key"), row.getString("source_ip"),
            row.getString("rule_code"), row.getObject("window_start", OffsetDateTime.class), row.getLong("hit_count"),
            row.getObject("result_id") == null ? null : new SecurityAlert.Signal(
                    row.getObject("result_id", UUID.class), row.getLong("window_id"), row.getInt("revision"),
                    row.getString("metric"), row.getInt("samples"), row.getDouble("mean"), row.getDouble("deviation"),
                    row.getDouble("score"), row.getDouble("threshold"), row.getString("algorithm"), row.getString("policy_version"),
                    DetectionRule.fromCode(row.getString("rule_code")).definition())
    );

    private final JdbcClient jdbc;
    private final String upsertStart;
    private final String upsertEnd;
    private final String eventScope;
    private final String statisticalScope;
    private final String byStatus;
    private final String selectEvidence;
    private final String paginateEvidence;
    private final String listRecent;
    private final String findById;
    private final String analysisSelect;
    private final String analysisStats;
    private final String analysisSample;

    DetectionRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        upsertStart = sql.load("alert/upsert-window-alert.sql");
        upsertEnd = sql.load("alert/threshold-and-conflict.sql");
        eventScope = sql.load("event/in-rule-window.sql");
        statisticalScope = sql.load("event/in-statistical-window.sql");
        byStatus = sql.load("event/in-status-range.sql");
        selectEvidence = sql.load("event/list-alert-evidence.sql");
        paginateEvidence = sql.load("event/paginate-evidence.sql");
        listRecent = sql.load("alert/list-recent.sql");
        findById = sql.load("alert/find-by-id.sql");
        analysisSelect = sql.load("event/window-analysis-select.sql");
        analysisStats = sql.load("event/window-analysis-stats.sql");
        analysisSample = sql.load("event/window-analysis-sample.sql");
    }

    public record AlertChange(UUID id, Long previousCount, long currentCount) {
        public boolean created() { return previousCount == null; }
    }

    public Optional<AlertChange> upsert(UUID sourceId, String sourceIp, DetectionRule rule, OffsetDateTime start) {
        return inWindow(upsertStart, upsertEnd, sourceId, sourceIp, rule, start)
                .param("ruleCode", rule.definition().code())
                .param("threshold", rule.definition().threshold())
                .query((r,i) -> new AlertChange(r.getObject(1, UUID.class), r.getObject(2, Long.class), r.getLong(3)))
                .optional();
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
        return inWindow(selectEvidence, paginateEvidence, stored, rule)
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

    public WindowEvidence analyzeWindow(StoredAlert stored, DetectionRule rule, int sampleSize) {
        SecurityAlert alert = stored.alert();
        var stats = inWindow(analysisSelect, analysisStats, stored, rule)
                .query((row, index) -> new WindowEvidence.Statistics(row.getLong("observed_count"),
                        utc(row.getObject("first_event", OffsetDateTime.class)), utc(row.getObject("last_event", OffsetDateTime.class)),
                        counts(row.getArray("minute_counts"), Integer::parseInt),
                        counts(row.getArray("status_counts"), Integer::parseInt),
                        counts(row.getArray("method_counts"), Function.identity()))).single();
        var sample = inWindow(analysisSelect, analysisSample, stored, rule)
                .param("size", sampleSize).query((row, index) -> new WindowEvidence.Sample(row.getObject("id", UUID.class),
                        utc(row.getObject("event_time", OffsetDateTime.class)), row.getObject("http_status", Integer.class))).list();
        return new WindowEvidence(alert, stats, sample);
    }

    private static OffsetDateTime utc(OffsetDateTime value) {
        return value == null ? null : value.withOffsetSameInstant(ZoneOffset.UTC);
    }

    private static <K> Map<K, Long> counts(Array values, Function<String, K> keys) throws SQLException {
        var result = new LinkedHashMap<K, Long>();
        for (String value : (String[]) values.getArray()) {
            int separator = value.lastIndexOf('=');
            result.put(keys.apply(value.substring(0, separator)), Long.parseLong(value.substring(separator + 1)));
        }
        return Collections.unmodifiableMap(result);
    }

    private JdbcClient.StatementSpec inWindow(String select, String suffix, StoredAlert stored, DetectionRule rule) {
        SecurityAlert alert = stored.alert();
        if (alert.signal() == null)
            return inWindow(select, suffix, stored.sourceId(), alert.sourceIp(), rule, alert.windowStart());
        return scoped(select, suffix, statisticalScope, stored.sourceId(), rule, alert.windowStart())
                .param("windowId", alert.signal().windowId());
    }

    private JdbcClient.StatementSpec inWindow(String select, String suffix, UUID sourceId, String ip,
                                              DetectionRule rule, OffsetDateTime start) {
        return scoped(select, suffix, eventScope, sourceId, rule, start).param("sourceIp", ip);
    }

    private JdbcClient.StatementSpec scoped(String select, String suffix, String scopeSql, UUID sourceId,
                                            DetectionRule rule, OffsetDateTime start) {
        DetectionRule.StatusRange range = rule.statusRange();
        String scope = range == null ? scopeSql : scopeSql + "\n" + byStatus;
        var statement = jdbc.sql(String.join("\n", select, scope, suffix))
                .param("sourceId", sourceId)
                .param("eventType", rule.eventType().name())
                .param("windowStart", start)
                .param("windowEnd", start.plusMinutes(rule.definition().windowMinutes()));
        return range == null ? statement : statement.param("statusFrom", range.from()).param("statusTo", range.to());
    }

    public record StoredAlert(UUID sourceId, SecurityAlert alert) { }
}
