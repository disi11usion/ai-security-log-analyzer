package com.aisecurityloganalyzer.demo.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.demo.model.SshEvent;
import com.aisecurityloganalyzer.demo.model.SshEvidence;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class SshEventRepository {

    private final JdbcClient jdbc;
    private final String insertReturningWindow;
    private final String listAlertEvidence;

    SshEventRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.insertReturningWindow = sql.load("event/insert-returning-window.sql");
        this.listAlertEvidence = sql.load("event/list-alert-evidence.sql");
    }

    public Optional<Window> insert(UUID sourceId, SshEvent event, int windowMinutes) {
        return jdbc.sql(insertReturningWindow)
                .param("sourceId", sourceId)
                .param("externalId", event.externalEventId(), Types.VARCHAR)
                .param("eventTime", event.eventTime())
                .param("sourceIp", event.sourceIp())
                .param("eventType", event.type().name())
                .param("minutes", windowMinutes)
                .query((row, index) -> new Window(
                        row.getString("source_ip"), row.getObject("window_start", OffsetDateTime.class)))
                .optional();
    }

    public List<SshEvidence> listEvidence(String sourceKey, String sourceIp, SshEvent.Type type,
                                   OffsetDateTime windowStart, OffsetDateTime windowEnd) {
        return jdbc.sql(listAlertEvidence)
                .param("sourceKey", sourceKey)
                .param("sourceIp", sourceIp)
                .param("eventType", type.name())
                .param("windowStart", windowStart)
                .param("windowEnd", windowEnd)
                .query((row, index) -> new SshEvidence(
                        row.getObject("id", UUID.class),
                        row.getString("external_event_id"),
                        row.getObject("event_time", OffsetDateTime.class)))
                .list();
    }

    public record Window(String sourceIp, OffsetDateTime start) { }
}
