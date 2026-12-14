package com.aisecurityloganalyzer.log.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.log.model.SecurityEvent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.UUID;

@Repository
public class SecurityEventRepository {

    private final JdbcClient jdbc;
    private final String insertEvent;

    SecurityEventRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        insertEvent = sql.load("event/insert-event.sql");
    }

    public boolean insert(UUID sourceId, UUID batchId, SecurityEvent event) {
        SecurityEvent.HttpRequest http = event.http();
        return jdbc.sql(insertEvent).param("batchId", batchId)
                .param("sourceId", sourceId)
                .param("externalId", event.externalEventId(), Types.VARCHAR)
                .param("eventTime", event.eventTime())
                .param("sourceIp", event.sourceIp())
                .param("eventType", event.type().name())
                .param("httpMethod", http == null ? null : http.method(), Types.VARCHAR)
                .param("requestPath", http == null ? null : http.path(), Types.VARCHAR)
                .param("httpStatus", http == null ? null : http.status(), Types.SMALLINT)
                .update() == 1;
    }
}
