package com.aisecurityloganalyzer.demo;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
class SshDemoService {

    private static final int WINDOW_MINUTES = 5;
    private static final int FAILURE_THRESHOLD = 5;
    private static final String RULE_CODE = "RULE-SSH-001";
    private static final String ALERT_SELECT = """
            SELECT alert.id, source.source_key, host(alert.source_ip) AS source_ip,
                   alert.rule_code, alert.window_start, alert.hit_count
            FROM security_alert AS alert
            JOIN log_source AS source ON source.id = alert.source_id
            """;
    private static final RowMapper<Alert> ALERT_MAPPER = (row, index) -> new Alert(
            row.getObject("id", UUID.class),
            row.getString("source_key"),
            row.getString("source_ip"),
            row.getString("rule_code"),
            row.getObject("window_start", OffsetDateTime.class),
            row.getLong("hit_count")
    );

    private final JdbcClient jdbc;

    SshDemoService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public ImportResult importEvents(String sourceKey, List<SshEvent> events) {
        if (events.isEmpty()) {
            return new ImportResult(0, 0, 0);
        }
        jdbc.sql("INSERT INTO log_source (source_key) VALUES (:key) ON CONFLICT DO NOTHING")
                .param("key", sourceKey)
                .update();

        // Serialize imports for one source so concurrent batches evaluate committed, complete counts.
        UUID sourceId = jdbc.sql("SELECT id FROM log_source WHERE source_key = :key FOR UPDATE")
                .param("key", sourceKey)
                .query(UUID.class)
                .single();

        var windows = new LinkedHashSet<Window>();
        int accepted = 0;
        for (SshEvent event : events) {
            Optional<Window> window = jdbc.sql("""
                    INSERT INTO security_event (source_id, external_event_id, event_time, source_ip, event_type)
                    VALUES (:sourceId, :externalId, :eventTime, CAST(:sourceIp AS inet), :eventType)
                    ON CONFLICT (source_id, external_event_id) DO NOTHING
                    RETURNING host(source_ip) AS source_ip,
                              date_bin(make_interval(mins => :minutes), event_time, TIMESTAMPTZ 'epoch') AS window_start
                    """)
                    .param("sourceId", sourceId)
                    .param("externalId", event.externalEventId(), Types.VARCHAR)
                    .param("eventTime", event.eventTime())
                    .param("sourceIp", event.sourceIp())
                    .param("eventType", event.type().name())
                    .param("minutes", WINDOW_MINUTES)
                    .query((row, index) -> new Window(
                            row.getString("source_ip"), row.getObject("window_start", OffsetDateTime.class)))
                    .optional();

            if (window.isPresent()) {
                accepted++;
                if (event.type() == SshEvent.Type.AUTH_FAILURE) {
                    windows.add(window.get());
                }
            }
        }

        int alertsUpdated = 0;
        for (Window window : windows) {
            alertsUpdated += updateAlert(sourceId, window);
        }
        return new ImportResult(accepted, events.size() - accepted, alertsUpdated);
    }

    List<Alert> alerts() {
        return jdbc.sql(ALERT_SELECT + "ORDER BY alert.window_start DESC, alert.id DESC LIMIT 100")
                .query(ALERT_MAPPER)
                .list();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<AlertDetails> alert(UUID alertId) {
        return jdbc.sql(ALERT_SELECT + "WHERE alert.id = :id")
                .param("id", alertId)
                .query(ALERT_MAPPER)
                .optional()
                .map(alert -> new AlertDetails(alert, evidence(alert)));
    }

    private int updateAlert(UUID sourceId, Window window) {
        return jdbc.sql("""
                INSERT INTO security_alert (source_id, source_ip, rule_code, window_start, hit_count)
                SELECT :sourceId, CAST(:sourceIp AS inet), :ruleCode, :windowStart, count(*)
                FROM security_event
                WHERE source_id = :sourceId AND source_ip = CAST(:sourceIp AS inet) AND event_type = :eventType
                  AND event_time >= :windowStart AND event_time < :windowEnd
                HAVING count(*) >= :threshold
                ON CONFLICT (source_id, source_ip, rule_code, window_start)
                DO UPDATE SET hit_count = EXCLUDED.hit_count
                """)
                .param("sourceId", sourceId)
                .param("sourceIp", window.sourceIp())
                .param("ruleCode", RULE_CODE)
                .param("eventType", SshEvent.Type.AUTH_FAILURE.name())
                .param("windowStart", window.start())
                .param("windowEnd", window.start().plusMinutes(WINDOW_MINUTES))
                .param("threshold", FAILURE_THRESHOLD)
                .update();
    }

    private List<Evidence> evidence(Alert alert) {
        return jdbc.sql("""
                SELECT event.id, event.external_event_id, event.event_time
                FROM security_event AS event
                JOIN log_source AS source ON source.id = event.source_id
                WHERE source.source_key = :sourceKey AND event.source_ip = CAST(:sourceIp AS inet)
                  AND event.event_type = :eventType
                  AND event.event_time >= :windowStart AND event.event_time < :windowEnd
                ORDER BY event.event_time, event.id
                LIMIT 100
                """)
                .param("sourceKey", alert.sourceKey())
                .param("sourceIp", alert.sourceIp())
                .param("eventType", SshEvent.Type.AUTH_FAILURE.name())
                .param("windowStart", alert.windowStart())
                .param("windowEnd", alert.windowStart().plusMinutes(WINDOW_MINUTES))
                .query((row, index) -> new Evidence(
                        row.getObject("id", UUID.class),
                        row.getString("external_event_id"),
                        row.getObject("event_time", OffsetDateTime.class)))
                .list();
    }

    record ImportResult(int accepted, int duplicate, int alertsUpdated) { }
    record Alert(UUID id, String sourceKey, String sourceIp, String ruleCode, OffsetDateTime windowStart, long hitCount) { }
    record Evidence(UUID id, String externalEventId, OffsetDateTime eventTime) { }
    record AlertDetails(Alert alert, List<Evidence> evidence) { }
    private record Window(String sourceIp, OffsetDateTime start) { }
}
