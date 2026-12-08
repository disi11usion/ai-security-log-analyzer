package com.aisecurityloganalyzer.log.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.log.model.SecurityEvent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public class SecurityEventRepository {

    private final JdbcClient jdbc;
    private final String insertEvent;

    SecurityEventRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        insertEvent = sql.load("event/insert-event.sql");
    }

    public Optional<InsertedEvent> insert(UUID sourceId, SecurityEvent event) {
        SecurityEvent.HttpRequest http = event.http();
        return jdbc.sql(insertEvent)
                .param("sourceId", sourceId)
                .param("externalId", event.externalEventId(), Types.VARCHAR)
                .param("eventTime", event.eventTime())
                .param("sourceIp", event.sourceIp())
                .param("eventType", event.type().name())
                .param("httpMethod", http == null ? null : http.method(), Types.VARCHAR)
                .param("requestPath", http == null ? null : http.path(), Types.VARCHAR)
                .param("httpStatus", http == null ? null : http.status(), Types.SMALLINT)
                .query((row, index) -> new InsertedEvent(row.getString("source_ip"),
                        row.getObject("event_time", OffsetDateTime.class)))
                .optional();
    }

    public record InsertedEvent(String sourceIp, OffsetDateTime eventTime) { }
}
