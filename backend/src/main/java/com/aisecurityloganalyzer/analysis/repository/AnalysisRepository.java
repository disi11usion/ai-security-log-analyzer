package com.aisecurityloganalyzer.analysis.repository;

import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import com.aisecurityloganalyzer.common.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AnalysisRepository {
    private final JdbcClient jdbc;
    private final SqlLoader sql;
    private final JsonMapper json;

    AnalysisRepository(JdbcClient jdbc, SqlLoader sql, JsonMapper json) {
        this.jdbc = jdbc;
        this.sql = sql;
        this.json = json;
    }

    public Optional<UUID> findRequest(UUID alertId, UUID actor, UUID request) {
        return request("by-request", alertId, actor, request).query(UUID.class).optional();
    }

    public UUID enqueue(UUID alertId, UUID actor, long authVersion, UUID request, String snapshot,
                        String fingerprint, String model, String prompt) {
        return request("enqueue", alertId, actor, request).param("authVersion", authVersion)
                .param("snapshot", snapshot).param("fingerprint", fingerprint).param("model", model).param("prompt", prompt)
                .query(UUID.class).optional().orElseGet(() -> findRequest(alertId, actor, request).orElseThrow());
    }

    public List<Summary> history(UUID alertId, int limit, long offset) {
        return statement("history").param("alert", alertId).param("limit", limit).param("offset", offset)
                .query((row, index) -> summary(row)).list();
    }

    public Optional<Detail> detail(UUID id) {
        return statement("detail").param("id", id).query((row, index) -> {
            String result = row.getString("analysis_result");
            return new Detail(summary(row), snapshot(row), result == null ? null : json.readValue(result, Result.class), List.of());
        }).optional();
    }

    @Transactional(timeout=5)
    public Optional<Work> claim() {
        statement("expire").update();
        return statement("claim").query((row, index) -> new Work(row.getObject("id", UUID.class),
                row.getObject("lease_id", UUID.class), row.getObject("requested_by", UUID.class),
                row.getLong("authorization_version"), snapshot(row), row.getString("model_version"),
                row.getString("prompt_version"))).optional();
    }

    @Transactional(timeout=3)
    public boolean renew(Work work) {
        int rows = statement("renew").param("id",work.id()).param("lease",work.leaseId()).update();
        if (rows != 1) org.slf4j.LoggerFactory.getLogger(AnalysisRepository.class)
                .warn("Analysis renewal rejected id={} outcome=LEASE_LOST", work.id());
        return rows == 1;
    }

    @Transactional(timeout=5)
    public void complete(Work work, Status status, String reason, Result result) {
        if (status == Status.SUCCEEDED && jdbc.sql("""
                SELECT id FROM app_user WHERE id=:actor AND enabled AND auth_version=:version FOR SHARE
                """).param("actor",work.requestedBy()).param("version",work.authorizationVersion())
                .query(UUID.class).optional().isEmpty()) {
            status = Status.SKIPPED;
            reason = "REQUESTER_REVOKED";
            result = null;
        }
        int changed = statement("complete").param("id", work.id()).param("lease", work.leaseId())
                .param("status", status.name()).param("reason", reason)
                .param("result", result == null ? null : json.writeValueAsString(result)).update();
        if (changed != 1) {
            org.slf4j.LoggerFactory.getLogger(AnalysisRepository.class)
                    .warn("Analysis completion rejected id={} outcome=LEASE_LOST", work.id());
        }
    }

    private Snapshot snapshot(ResultSet row) throws SQLException {
        return json.readValue(row.getString("evidence_snapshot"), Snapshot.class);
    }

    private static Summary summary(ResultSet row) throws SQLException {
        return new Summary(row.getObject("id", UUID.class), row.getObject("alert_id", UUID.class),
                Status.valueOf(row.getString("status")), row.getString("reason_code"),
                row.getString("evidence_fingerprint"), row.getString("model_version"), row.getString("prompt_version"),
                row.getObject("created_at", OffsetDateTime.class), row.getObject("completed_at", OffsetDateTime.class));
    }

    private JdbcClient.StatementSpec request(String name, UUID alertId, UUID actor, UUID key) {
        return statement(name).param("alert", alertId).param("actor", actor).param("request", key);
    }

    private JdbcClient.StatementSpec statement(String name) {
        return jdbc.sql(sql.load("analysis/" + name + ".sql"));
    }
}
