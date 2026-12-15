package com.aisecurityloganalyzer.analysis.repository;

import com.aisecurityloganalyzer.analysis.model.AnalysisPolicy;
import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import com.aisecurityloganalyzer.common.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AutomationRepository {
    private final JdbcClient jdbc;
    private final SqlLoader sql;

    public AutomationRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.sql = sql;
    }

    public record Intent(long id, UUID alertId, long hits, long policyVersion, String ruleCode, long hitCount, int failures, long waitMs) {}
    public record Member(UUID id, String ruleCode, long hitCount) {}
    public record Previous(String groupRevision, String modelVersion, String promptVersion,
                           OffsetDateTime eligibleAt, boolean cooling, UUID alertId, long hitCount) {}

    private JdbcClient.StatementSpec statement(String key) {
        return jdbc.sql(sql.load("analysis/" + key + ".sql"));
    }

    public AnalysisPolicy current() {
        return jdbc.sql("""
                SELECT version,enabled,ssh,requests,errors,minimum_severity,cooldown_seconds,
                       min_hit_increase,per_minute,daily_limit,provider
                FROM analysis_policy JOIN analysis_policy_revision USING(version) WHERE id=1
                """).query(AnalysisPolicy.class).single();
    }

    public boolean admin(AccountPrincipal actor) {
        return jdbc.sql(sql.load("detection/authorize.sql")).params(actor.id(), actor.version(), true)
                .query(UUID.class).optional().isPresent();
    }

    public boolean lockVersion(long expected) {
        return jdbc.sql("SELECT version FROM analysis_policy WHERE id=1 AND version=? FOR UPDATE")
                .param(expected).query(Long.class).optional().isPresent();
    }

    public void revise(AnalysisPolicy p, AccountPrincipal actor) {
        long version = p.version() + 1;
        requireOne(jdbc.sql("""
                INSERT INTO analysis_policy_revision(version,enabled,ssh,requests,errors,minimum_severity,
                    cooldown_seconds,min_hit_increase,per_minute,daily_limit,changed_by,provider,owner_version)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
                """).params(version,p.enabled(),p.ssh(),p.requests(),p.errors(),p.minimumSeverity(),
                p.cooldownSeconds(),p.minHitIncrease(),p.perMinute(),p.dailyLimit(),actor.id(),p.provider().name(),actor.version()).update());
        requireOne(jdbc.sql("UPDATE analysis_policy SET version=? WHERE id=1 AND version=?")
                .params(version,p.version()).update());
    }

    public Optional<Intent> next() {
        return statement("next-intent").query(Intent.class).optional();
    }

    public Optional<UUID> sharedSignal(Intent intent, String model, String prompt) {
        return statement("shared-signal").param("alert",intent.alertId()).param("version",intent.policyVersion())
                .param("model",model).param("prompt",prompt).query(UUID.class).optional();
    }

    public List<Member> group(Intent intent, boolean combine) {
        return statement("group").param("alert",intent.alertId()).param("version",intent.policyVersion())
                .param("combine",combine).query(Member.class).list();
    }

    public List<Previous> previous(UUID primary, int cooldown) {
        return statement("previous").param("primary", primary).param("cooldown", cooldown)
                .query(Previous.class).list();
    }

    public Optional<UUID> enqueue(List<Member> members, long version, String revision, String snapshot,
                                  String fingerprint, String model, String prompt) {
        var job = statement("auto-enqueue").param("primary",members.getFirst().id()).param("version",version)
                .param("revision",revision).param("snapshot",snapshot).param("fingerprint",fingerprint)
                .param("model",model).param("prompt",prompt).query(UUID.class).optional();
        job.ifPresent(id -> members.forEach(member -> requireOne(jdbc.sql("""
                INSERT INTO analysis_member(analysis_id,alert_id,hit_count) VALUES (?,?,?)
                """).params(id,member.id(),member.hitCount()).update())));
        return job;
    }

    public void finish(Intent intent, UUID job, String reason) {
        requireOne(jdbc.sql("""
                UPDATE analysis_intent SET state=?,analysis_id=?,reason=? WHERE id=? AND state='PENDING'
                """).params(job == null ? "SKIPPED" : "QUEUED",job,reason,intent.id()).update());
    }

    public void defer(Intent intent, OffsetDateTime until) {
        requireOne(jdbc.sql("""
                UPDATE analysis_intent SET available_at=?,reason='COOLDOWN' WHERE id=? AND state='PENDING'
                """).params(until,intent.id()).update());
    }

    public void failed(long id) {
        // After rollback a different dispatcher may have consumed the row.
        jdbc.sql("""
                UPDATE analysis_intent SET failures=failures+1,reason='DISPATCH_ERROR',
                    state=CASE WHEN failures>=2 THEN 'FAILED' ELSE 'PENDING' END,
                    available_at=clock_timestamp()+interval '2 seconds'
                WHERE id=? AND state='PENDING' AND available_at<=clock_timestamp()
                """).param(id).update();
    }

    private static void requireOne(int count) {
        if (count != 1) throw new IllegalStateException("Unexpected automation write count");
    }
}
