package com.aisecurityloganalyzer.detection.repository;

import com.aisecurityloganalyzer.anomaly.AnomalyDetector;
import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.detection.application.DetectionQueue;
import org.flywaydb.core.Flyway;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLTransientConnectionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class ReliabilityChecks {
    final DriverManagerDataSource ds = new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:"
            + Integer.parseInt(System.getenv("PGPORT")) + "/auth_test_rev003","engtest",System.getenv("PGPASSWORD"));
    final JdbcTemplate db = new JdbcTemplate(ds);
    final TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
    final SqlLoader sql = new SqlLoader(new DefaultResourceLoader());
    final DetectionQueue q = new DetectionQueue(new DetectionTaskRepository(db,sql),new DetectionRepository(JdbcClient.create(ds),sql),new AnomalyDetector(db,sql));
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    void migrate(String version) { Flyway.configure().dataSource(ds).target(version).load().migrate(); }
    public static void main(String[] args) throws Exception { new ReliabilityChecks().run(); }

    void enqueue() {
        db.execute("""
            WITH seq AS (UPDATE source_detection_state SET last_received_seq=last_received_seq+1
              WHERE source_id=(SELECT id FROM log_source WHERE source_key='future') RETURNING *)
            INSERT INTO ingest_batch(source_id,batch_seq,actor_id,route,request_digest,received_count,
              accepted_count,rejected_count,duplicate_count)
            SELECT source_id,last_received_seq,id,'ssh-failures',repeat('a',64),5,5,0,0 FROM seq,app_user;
            INSERT INTO security_event(source_id,batch_id,event_time,source_ip,event_type)
            SELECT source_id,id,date_trunc('minute',now()),'192.0.2.5','AUTH_FAILURE'
            FROM (SELECT * FROM ingest_batch WHERE source_id=(SELECT id FROM log_source WHERE source_key='future') ORDER BY batch_seq DESC LIMIT 1) b,generate_series(1,5);
            INSERT INTO detection_task(source_id,batch_id,batch_seq,rule_snapshot_version)
            SELECT source_id,id,batch_seq,'fixed-v1' FROM ingest_batch WHERE source_id=(SELECT id FROM log_source WHERE source_key='future') ORDER BY batch_seq DESC LIMIT 1;
            """);
    }
    void run() throws Exception {
        migrate("011");
        db.execute("""
            INSERT INTO app_user(username,password_hash) VALUES ('actor','disabled');
            INSERT INTO log_source(source_key) VALUES ('future'),('past'),('empty'),('healthy');
            INSERT INTO security_event(source_id,event_time,ingested_at,source_ip,event_type)
            SELECT id,'2020-01-01Z','2020-01-01Z','192.0.2.1','AUTH_FAILURE' FROM log_source WHERE source_key<>'empty';
            INSERT INTO security_event(source_id,event_time,ingested_at,source_ip,event_type)
            SELECT id,CASE WHEN source_key='past' THEN '2021-01-01Z'::timestamptz ELSE '2099-01-01Z' END,
                '2020-01-01Z','192.0.2.1','AUTH_FAILURE' FROM log_source WHERE source_key<>'healthy';
            """);
        // One skewed maximum, one equally high maximum corroborated by an on-time event.
        db.execute("""
            INSERT INTO log_source(source_key) VALUES ('skew'),('tie');
            INSERT INTO security_event(source_id,event_time,ingested_at,source_ip,event_type)
            SELECT id,'2020-01-01 00:05Z','2020-01-01Z','192.0.2.8','AUTH_FAILURE'
            FROM log_source WHERE source_key IN ('skew','tie');
            INSERT INTO security_event(source_id,event_time,ingested_at,source_ip,event_type)
            SELECT id,CASE WHEN source_key='tie' THEN '2020-01-01 00:05Z'::timestamptz
                           ELSE '2020-01-01 00:02Z' END,
                   '2020-01-01 00:06Z','192.0.2.9','AUTH_FAILURE'
            FROM log_source WHERE source_key IN ('skew','tie');
            """);
        migrate("012");
        enqueue();
        var job = tx.execute(s -> q.claim());
        var result = tx.execute(s -> q.complete(job));
        System.out.println("V012 " + result);
        check(result.late()==5);
        // V012 kept accepting valid events close to the contaminated maximum.
        db.execute("""
            WITH seq AS (UPDATE source_detection_state SET last_received_seq=1,last_completed_seq=1
                WHERE source_id=(SELECT id FROM log_source WHERE source_key='past') RETURNING source_id),
            batch AS (INSERT INTO ingest_batch(source_id,batch_seq,actor_id,route,request_digest,
                received_count,accepted_count,rejected_count,duplicate_count)
                SELECT source_id,1,id,'ssh-failures',repeat('b',64),2,2,0,0 FROM seq,app_user
                RETURNING id,source_id),
            done AS (INSERT INTO detection_task(source_id,batch_id,batch_seq,rule_snapshot_version,status,
                attempt_count,completed_at,alerts_updated,counted,too_late,future_events)
                SELECT source_id,id,1,'fixed-v1','SUCCEEDED',1,now(),0,1,0,1 FROM batch)
            INSERT INTO security_event(source_id,batch_id,event_time,ingested_at,source_ip,event_type,detection_status)
            SELECT source_id,id,time_value,'2020-12-31 23:59Z','192.0.2.7','AUTH_FAILURE',outcome
            FROM batch CROSS JOIN (VALUES ('2020-12-31 23:59Z'::timestamptz,'COUNTED'),
                                         ('2099-01-01Z'::timestamptz,'FUTURE_EVENT_TIME')) events(time_value,outcome)
            """);
        var impact = db.queryForList(sql.load("detection/impact.sql"));
        check(impact.size()==3);
        var counts = java.util.List.of("invalid_history","excluded_future","possible_false_late","related_alerts","related_snapshots")
                .stream().map(key -> impact.stream().mapToLong(row -> ((Number)row.get(key)).longValue()).sum()).toList();
        check(counts.equals(java.util.List.of(3L,1L,5L,0L,0L)));
        System.out.println("V012 impact sources="+impact.size()+" counts="+counts);
        migrate("014");
        check(db.queryForObject("SELECT count(*) FROM detection_watermark_repair",Integer.class)==3);
        check(db.queryForObject("""
            SELECT count(*) FROM source_detection_state s JOIN log_source l ON l.id=s.source_id
            WHERE (source_key='empty' AND watermark IS NULL)
               OR (source_key='past' AND watermark='2020-12-31 23:59Z')
               OR (source_key IN ('healthy','future') AND watermark='2020-01-01Z')
            """,Integer.class)==4);
        check(db.queryForObject("""
            SELECT count(*) FROM source_detection_state s JOIN log_source l ON l.id=s.source_id
            WHERE source_key IN ('skew','tie') AND watermark='2020-01-01 00:05Z'
            """,Integer.class)==2);
        migrate("015");
        migrate("017");
        check(db.queryForObject("SELECT count(*) FROM detection_watermark_cap",Integer.class)==1);
        check(db.queryForObject("""
            SELECT count(*) FROM source_detection_state s JOIN log_source l ON l.id=s.source_id
            LEFT JOIN detection_watermark_cap c USING(source_id)
            WHERE (source_key='skew' AND watermark='2020-01-01 00:02Z' AND c.capped_watermark=s.watermark
                    AND c.previous_watermark='2020-01-01 00:05Z')
               OR (source_key='tie' AND watermark='2020-01-01 00:05Z')
               OR (source_key='empty' AND watermark IS NULL)
               OR (source_key='past' AND watermark='2020-12-31 23:59Z')
               OR (source_key IN ('healthy','future') AND watermark='2020-01-01Z')
            """,Integer.class)==6);
        try {
            db.update("""
                INSERT INTO detection_watermark_cap(source_id,previous_watermark,capped_watermark)
                SELECT id,now(),now()-interval '301 seconds' FROM log_source WHERE source_key='healthy'
                """);
            throw new AssertionError();
        } catch (org.springframework.dao.DataIntegrityViolationException expected) { }
        System.out.println("V015 capped 1/6 sources, preserved tied and repaired watermarks");
        check(db.queryForObject("SELECT count(*) FROM security_event WHERE detection_status='TOO_LATE'",Integer.class)==5);
        check(db.queryForObject("SELECT last_completed_seq=1 AND last_received_seq=1 FROM source_detection_state WHERE source_id=?",
                Boolean.class,job.source()));
        enqueue();
        var held = claim();
        var attempt = new DetectionQueue.Attempt();
        try (var conn = ds.getConnection()) {
            conn.setAutoCommit(false);
            conn.createStatement().execute("SELECT * FROM source_detection_state FOR NO KEY UPDATE");
            long start = System.nanoTime();
            try {
                tx.execute(s -> q.complete(held,attempt));
                throw new AssertionError();
            } catch (RuntimeException e) {
                check(DetectionQueue.reason(e)==DetectionQueue.Reason.LOCK_TIMEOUT && attempt.rolledBack());
            }
            tx.executeWithoutResult(s -> q.recover(held,attempt,DetectionQueue.Reason.LOCK_TIMEOUT));
            System.out.println("R1 LOCK_TIMEOUT rollback+release ms="+(System.nanoTime()-start)/1000000);
            check(db.queryForObject("SELECT attempt_count=0 AND contention_refunded AND status='PENDING' FROM detection_task WHERE id=?",
                    Boolean.class,held.task()));
            conn.commit();
        }
        db.update("UPDATE detection_task SET attempt_count=2,available_at=now() WHERE id=?",held.task());
        var third = claim();
        check(third.attempt()==3);
        var cancelled = new DetectionQueue.Attempt();
        try {
            tx.executeWithoutResult(s -> {
                q.complete(third,cancelled);
                Thread.currentThread().interrupt(); // cancellation after all writes, before commit
            });
            throw new AssertionError();
        } catch (DetectionQueue.Cancelled expected) {
            check(cancelled.rolledBack());
        } finally {
            Thread.interrupted();
        }
        check(db.queryForObject("SELECT count(*) FROM security_alert",Integer.class)==0);
        var offline = new DriverManagerDataSource() {
            @Override public java.sql.Connection getConnection() throws SQLTransientConnectionException {
                throw new SQLTransientConnectionException("fixture unavailable");
            }
        };
        var disconnected = new DetectionQueue(new DetectionTaskRepository(new JdbcTemplate(offline),sql),
                new DetectionRepository(JdbcClient.create(offline),sql),new AnomalyDetector(new JdbcTemplate(offline),sql));
        try {
            disconnected.recover(third,cancelled,DetectionQueue.Reason.SHUTDOWN_CANCELLED);
            throw new AssertionError();
        } catch (org.springframework.jdbc.CannotGetJdbcConnectionException expected) { }
        check(db.queryForObject("SELECT status='RUNNING' AND attempt_count=3 AND lease_id=? FROM detection_task WHERE id=?",
                Boolean.class,third.token(),third.task()));
        tx.executeWithoutResult(s -> q.recover(third,cancelled,DetectionQueue.Reason.SHUTDOWN_CANCELLED));
        check(db.queryForObject("SELECT attempt_count=2 AND shutdown_refunded AND error_code='SHUTDOWN_CANCELLED' FROM detection_task WHERE id=?",
                Boolean.class,third.task()));
        db.update("UPDATE detection_task SET available_at=now() WHERE id=?",third.task());
        var finalJob = claim();
        try {
            tx.executeWithoutResult(s -> q.recover(third,cancelled,DetectionQueue.Reason.SHUTDOWN_CANCELLED));
            throw new AssertionError();
        } catch (DetectionQueue.LeaseLost expected) { }
        try (var pool=Executors.newSingleThreadExecutor()) {
            var restored = tx.execute(s -> {
                var value = q.complete(finalJob);
                try {
                    check(pool.submit(this::claim).get(2,TimeUnit.SECONDS)==null);
                } catch (Exception e) { throw new AssertionError(e); }
                return value;
            });
            check(restored.counted()==5 && restored.alertsUpdated()==1);
            System.out.println("V013 restored "+restored);
        }
        try {
            db.update("INSERT INTO detection_watermark_repair(source_id,previous_watermark,repaired_watermark) "+
                    "SELECT id,now(),now() FROM log_source WHERE source_key='healthy'");
            throw new AssertionError();
        } catch (org.springframework.dao.DataIntegrityViolationException expected) { }
        com.aisecurityloganalyzer.analysis.repository.AnalysisLeaseChecks.verify(db, sql, tx);
        System.out.println("REV003_PASS");
    }
    DetectionTaskRepository.Lease claim() { return tx.execute(s -> q.claim()); }
}
