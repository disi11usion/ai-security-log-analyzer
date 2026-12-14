package com.aisecurityloganalyzer.analysis.repository;

import com.aisecurityloganalyzer.analysis.model.Analysis;
import com.aisecurityloganalyzer.common.SqlLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Run in the isolated REV-003 database after the first restored alert. */
public final class AnalysisLeaseChecks {
    public static void verify(JdbcTemplate db, SqlLoader sql, TransactionTemplate tx) {
        db.update("""
            INSERT INTO alert_analysis(alert_id,requested_by,authorization_version,request_key,
                evidence_snapshot,evidence_fingerprint,model_version,prompt_version)
            SELECT a.id,u.id,u.auth_version,gen_random_uuid(),'{"version":1,"ruleCode":"RULE-SSH-001","ruleSeverity":"HIGH",
                "windowStart":"2026-01-01T00:00:00Z","windowMinutes":5,"threshold":5,
                "hitCount":5,"sampled":true,"events":[]}',
                repeat('a',64),'mock','fixture' FROM security_alert a CROSS JOIN app_user u
            """);
        var first = new AnalysisRepository(JdbcClient.create(db), sql, new JsonMapper());
        var second = new AnalysisRepository(JdbcClient.create(db), sql, new JsonMapper());
        try (var pool = Executors.newSingleThreadExecutor()) {
            var work = tx.execute(status -> {
                var claim = first.claim().orElseThrow();
                // Separate transactions on separate connections, while the first holds the row.
                try {
                    if (pool.submit(() -> tx.execute(other -> second.claim())).get(2, TimeUnit.SECONDS).isPresent())
                        throw new AssertionError("duplicate claim");
                } catch (Exception e) { throw new AssertionError(e); }
                return claim;
            });
            if (!tx.execute(status -> first.renew(work))) throw new AssertionError("renew");
            db.update("UPDATE app_user SET enabled=false WHERE id=?", work.requestedBy());
            tx.executeWithoutResult(status -> first.complete(work, Analysis.Status.SUCCEEDED, null,
                    new Analysis.Result("NO_MATCH", null, java.util.List.of(), null, null, null)));
            if (!db.queryForObject("""
                SELECT status='SKIPPED' AND reason_code='REQUESTER_REVOKED' AND analysis_result IS NULL
                FROM alert_analysis WHERE id=?
                """, Boolean.class, work.id())) throw new AssertionError("revoked result persisted");
        }
    }
}
