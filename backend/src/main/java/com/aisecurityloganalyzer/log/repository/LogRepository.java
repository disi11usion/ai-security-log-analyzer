package com.aisecurityloganalyzer.log.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.log.model.LogFilter;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.UUID;

@Repository
public class LogRepository {

    private static final RowMapper<LogEntry> ENTRY_MAPPER = (row, index) -> new LogEntry(
            row.getObject("id", UUID.class), row.getString("source_key"),
            row.getString("source_ip"), row.getString("event_type"),
            row.getObject("event_time", OffsetDateTime.class).withOffsetSameInstant(ZoneOffset.UTC),
            row.getObject("ingested_at", OffsetDateTime.class).withOffsetSameInstant(ZoneOffset.UTC),
            row.getString("external_event_id"), row.getString("http_method"), row.getString("request_path"),
            row.getObject("http_status", Integer.class), row.getString("detection_status"));

    private final JdbcClient jdbc;
    private final String selectEvents;
    private final String paginate;
    private final String findById;
    private final String listSources;
    private final String bySource;
    private final String byIp;
    private final String byType;
    private final String byHttpMethod;
    private final String byHttpStatus;
    private final String byRequestPath;
    private final String fromTime;
    private final String beforeTime;

    LogRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        selectEvents = sql.load("log/select-events.sql");
        paginate = sql.load("log/paginate.sql");
        findById = sql.load("log/by-id.sql");
        listSources = sql.load("log/list-sources.sql");
        bySource = sql.load("log/by-source.sql");
        byIp = sql.load("log/by-ip.sql");
        byType = sql.load("log/by-type.sql");
        byHttpMethod = sql.load("log/by-http-method.sql");
        byHttpStatus = sql.load("log/by-http-status.sql");
        byRequestPath = sql.load("log/by-request-path.sql");
        fromTime = sql.load("log/from-time.sql");
        beforeTime = sql.load("log/before-time.sql");
    }

    public List<LogEntry> list(LogFilter filter, int limit, long offset) {
        var query = new StringJoiner("\n").add(selectEvents);
        var values = new LinkedHashMap<String, Object>();
        addFilter(query, values, bySource, "sourceKey", filter.sourceKey());
        addFilter(query, values, byIp, "sourceIp", filter.sourceIp());
        addFilter(query, values, byType, "eventType", filter.eventType());
        addFilter(query, values, byHttpMethod, "httpMethod", filter.httpMethod());
        addFilter(query, values, byHttpStatus, "httpStatus", filter.httpStatus());
        addFilter(query, values, byRequestPath, "requestPath", filter.requestPath());
        addFilter(query, values, fromTime, "fromTime", filter.from());
        addFilter(query, values, beforeTime, "toTime", filter.to());

        return jdbc.sql(query.add(paginate).toString())
                .params(values)
                .param("pageLimit", limit)
                .param("pageOffset", offset)
                .query(ENTRY_MAPPER)
                .list();
    }

    public Optional<LogEntry> find(UUID id) {
        return jdbc.sql(selectEvents + "\n" + findById).param("id", id).query(ENTRY_MAPPER).optional();
    }

    public List<LogSource> listSources() {
        return jdbc.sql(listSources)
                .query((row, index) -> new LogSource(row.getObject("id", UUID.class), row.getString("source_key")))
                .list();
    }

    private static void addFilter(StringJoiner query, Map<String, Object> values, String clause,
                                  String parameter, Object value) {
        if (value != null) {
            query.add(clause);
            values.put(parameter, value);
        }
    }

    public record LogEntry(UUID id, String sourceKey, String sourceIp, String eventType, OffsetDateTime eventTime,
                    OffsetDateTime ingestedAt, String externalEventId,
                           @JsonInclude(JsonInclude.Include.NON_NULL) String httpMethod,
                           @JsonInclude(JsonInclude.Include.NON_NULL) String requestPath,
                           @JsonInclude(JsonInclude.Include.NON_NULL) Integer httpStatus, String detectionStatus) { }
    public record LogSource(UUID id, String sourceKey) { }
}
