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
                        String fingerprint, String model, String prompt, UUID parent) {
        return request("enqueue", alertId, actor, request).param("authVersion", authVersion)
                .param("snapshot", snapshot).param("fingerprint", fingerprint).param("model", model).param("prompt", prompt).param("parent", parent)
                .query(UUID.class).optional().orElseGet(() -> findRequest(alertId, actor, request).orElseThrow());
    }

    public boolean belongsTo(UUID parent, UUID alert) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT FROM alert_analysis WHERE id=? AND alert_id=?
                    UNION ALL SELECT FROM analysis_member WHERE analysis_id=? AND alert_id=?)
                """).params(parent,alert,parent,alert).query(Boolean.class).single();
    }

    public Optional<Decision> decision(UUID alert) {
        return jdbc.sql("""
                SELECT state,reason,policy_version,analysis_id,available_at
                FROM analysis_intent WHERE alert_id=? ORDER BY id DESC LIMIT 1
                """).param(alert).query(Decision.class).optional();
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
        // Serialize the single global analysis slot across application instances.
        if (!jdbc.sql("SELECT pg_try_advisory_xact_lock(1003001)").query(Boolean.class).single())
            return Optional.empty();
        statement("expire").update();
        return statement("claim").query((row, index) -> new Work(row.getObject("id", UUID.class),
                row.getObject("lease_id", UUID.class), row.getObject("requested_by", UUID.class),
                row.getLong("authorization_version"), snapshot(row), row.getString("model_version"),
                row.getString("prompt_version"),row.getObject("policy_version",Long.class))).optional();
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
        if (status == Status.SUCCEEDED && work.automatic() && !policyActive(work)) {
            status = Status.SKIPPED;
            reason = "POLICY_CHANGED";
            result = null;
        }
        if (status == Status.SUCCEEDED && !work.automatic() && jdbc.sql("""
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

    public boolean policyActive(Work work) {
        return jdbc.sql("""
                SELECT p.version FROM analysis_policy p JOIN analysis_policy_revision r USING(version)
                WHERE p.id=1 AND p.version=? AND r.enabled FOR SHARE OF p
                """).param(work.policyVersion()).query(Long.class).optional().isPresent();
    }

    @Transactional(timeout=3)
    public String admit(Work work) {
        jdbc.sql("SELECT pg_advisory_xact_lock(1003002)").query((rs,n) -> true).single();
        int rate = 60, daily = 0;
        if (work.automatic()) {
            if (!policyActive(work)) return "POLICY_CHANGED";
            var limits = jdbc.sql("SELECT per_minute,daily_limit FROM analysis_policy_revision WHERE version=?")
                    .param(work.policyVersion()).query((r,n) -> new int[]{r.getInt(1),r.getInt(2)}).single();
            rate = limits[0];
            daily = limits[1];
        }
        String verdict = statement("admit").param("actor",work.requestedBy()).param("automatic",work.automatic())
                .param("rate",rate).param("daily",daily).query(String.class).single();
        if (!verdict.equals("ALLOWED")) return verdict;
        int rows = jdbc.sql("""
                INSERT INTO analysis_admission(lease_id,analysis_id,actor_id)
                SELECT lease_id,id,requested_by FROM alert_analysis
                WHERE id=? AND lease_id=? AND status='RUNNING' AND lease_until>clock_timestamp()
                  AND attempt_deadline>clock_timestamp()
                ON CONFLICT (lease_id) DO NOTHING
                """).params(work.id(),work.leaseId()).update();
        return rows == 1 ? "ALLOWED" : "LEASE_LOST";
    }

    private Snapshot snapshot(ResultSet row) throws SQLException {
        return json.readValue(row.getString("evidence_snapshot"), Snapshot.class);
    }

    private static Summary summary(ResultSet row) throws SQLException {
        return new Summary(row.getObject("id", UUID.class), row.getObject("alert_id", UUID.class),
                Status.valueOf(row.getString("status")), row.getString("reason_code"),
                row.getString("evidence_fingerprint"), row.getString("model_version"), row.getString("prompt_version"),
                row.getObject("created_at", OffsetDateTime.class), row.getObject("completed_at", OffsetDateTime.class),
                row.getString("trigger_kind"),row.getObject("policy_version",Long.class),row.getObject("parent_id",UUID.class),
                row.getObject("group_id",UUID.class),row.getInt("member_count"));
    }

    private JdbcClient.StatementSpec request(String name, UUID alertId, UUID actor, UUID key) {
        return statement(name).param("alert", alertId).param("actor", actor).param("request", key);
    }

    private JdbcClient.StatementSpec statement(String name) {
        return jdbc.sql(sql.load("analysis/" + name + ".sql"));
    }
}
