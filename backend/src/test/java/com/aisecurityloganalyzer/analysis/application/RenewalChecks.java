package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.repository.AnalysisRenewal;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Disposable REV-004 database only. No ordinary connection is available to the heartbeat. */
public final class RenewalChecks {
    public static void verify(HikariDataSource primary, AnalysisRenewal renewal) throws Exception {
        if (primary.getMaximumPoolSize() != 9 || primary.getDataSourceProperties().containsKey("socketTimeout"))
            throw new AssertionError("Unexpected Web pool budget or shared driver properties");
        var db = new JdbcTemplate(primary);
        db.execute("""
                INSERT INTO app_user(username,password_hash) VALUES ('lease-test','disabled');
                INSERT INTO log_source(source_key) VALUES ('renewal');
                INSERT INTO security_alert(source_id,source_ip,rule_code,window_start,hit_count)
                  SELECT id,'192.0.2.1','RULE-SSH-001',now(),5 FROM log_source;
                INSERT INTO alert_analysis(alert_id,requested_by,authorization_version,request_key,evidence_snapshot,
                    evidence_fingerprint,model_version,prompt_version,status,lease_id,lease_until,attempt_deadline,attempt)
                  SELECT a.id,u.id,u.auth_version,gen_random_uuid(),'{}',repeat('a',64),'mock','fixture',
                    'RUNNING',gen_random_uuid(),clock_timestamp()+interval '20 seconds',
                    clock_timestamp()+interval '120 seconds',1 FROM security_alert a CROSS JOIN app_user u
                """);
        var id = db.queryForObject("SELECT id FROM alert_analysis", UUID.class);
        var token = db.queryForObject("SELECT lease_id FROM alert_analysis", UUID.class);
        var held = new ArrayList<Connection>();
        var renewed = new CountDownLatch(1);
        var virtual = new AtomicBoolean();
        try {
            for (int i = 0; i < 9; i++) held.add(primary.getConnection());
            var pulse = new LeasePulse(() -> {
                virtual.set(Thread.currentThread().isVirtual());
                boolean ok = renewal.renew(id, token);
                if (ok) renewed.countDown();
                return ok;
            }, 25);
            try (pulse) {
                if (!renewed.await(4, TimeUnit.SECONDS) || !virtual.get()) throw new AssertionError("Starved renewal");
                pulse.finish();
            }
            if (pulse.alive()) throw new AssertionError("Heartbeat leaked");
        } finally {
            for (var connection : held) connection.close();
        }
        // A real blocked statement must time out, roll back, and leave the renewal pool reusable.
        try (var blocker = primary.getConnection(); var statement = blocker.createStatement()) {
            blocker.setAutoCommit(false);
            statement.execute("SELECT id FROM alert_analysis FOR UPDATE");
            try {
                renewal.renew(id, token);
                throw new AssertionError("Expected statement timeout");
            } catch (DataAccessException expected) {
                if (!(expected.getMostSpecificCause() instanceof java.sql.SQLException sql)
                        || !"57014".equals(sql.getSQLState())) throw expected;
            } finally {
                blocker.rollback();
            }
        }
        if (!renewal.renew(id, token)) throw new AssertionError("Renewal pool did not recover");
        if (renewal.renew(id, UUID.randomUUID())) throw new AssertionError("Stale lease");
        db.update("UPDATE alert_analysis SET attempt_deadline=clock_timestamp()");
        if (renewal.renew(id, token)) throw new AssertionError("Renewed beyond deadline");
        db.update("UPDATE alert_analysis SET lease_until=clock_timestamp()-interval '1 second',"
                + "attempt_deadline=clock_timestamp()+interval '1 minute'");
        if (renewal.renew(id, token)) throw new AssertionError("Revived expired lease");
    }
}
