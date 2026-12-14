package com.aisecurityloganalyzer.detection.repository;

import com.aisecurityloganalyzer.anomaly.AnomalyDetector;
import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.detection.application.DetectionQueue;
import com.aisecurityloganalyzer.detection.repository.DetectionTaskRepository.Lease;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import org.flywaydb.core.Flyway;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Standalone deterministic test driver for check-core's disposable cluster. */
public final class DetectionChecks {
    private final DriverManagerDataSource ds = new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:"
            + Integer.parseInt(System.getenv("PGPORT")) + "/auth_test_ai001_detection","engtest",System.getenv("PGPASSWORD"));
    private final JdbcTemplate db = new JdbcTemplate(ds);
    private final TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
    private final SqlLoader loader = new SqlLoader(new DefaultResourceLoader());
    private final DetectionRepository alerts = new DetectionRepository(JdbcClient.create(ds),loader);
    private final DetectionQueue queue = new DetectionQueue(new DetectionTaskRepository(db,loader),alerts,new AnomalyDetector(db,loader));

    public static void main(String[] args) throws Exception {
        var test = new DetectionChecks();
        switch (args[0]) {
            case "history" -> test.history();
            case "race" -> {
                System.out.println(test.claim() == null ? "EMPTY" : "CLAIMED");
                return;
            }
            case "recover" -> test.recover();
            case "exhaust" -> {
                for (int i=1;i<=3;i++) {
                    var job = test.claim();
                    check(job.attempt()==i);
                    test.expire(job);
                }
                check(test.claim()==null);
            }
            case "finish" -> test.finish();
            case "skew" -> {
                for (int i = 0; i < 2; i++) {
                    var batch = test.complete(test.claim());
                    check(batch.counted() == 5 && batch.alertsUpdated() == 1);
                }
                check(test.claim() == null);
            }
            default -> throw new IllegalArgumentException();
        }
        System.out.println("DETECTION_OK");
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError();
    }

    private void history() {
        for (String target : new String[]{"009","011"})
            Flyway.configure().dataSource(ds).target(target).load().migrate();
        db.execute("""
                INSERT INTO app_user(username,password_hash) VALUES ('historical','disabled');
                INSERT INTO log_source(source_key) VALUES ('historical');
                INSERT INTO security_event(source_id,event_time,source_ip,event_type)
                SELECT id,'2025-12-01 00:00Z','192.0.2.1','AUTH_FAILURE' FROM log_source,generate_series(1,5);
                INSERT INTO security_alert(source_id,source_ip,rule_code,window_start,hit_count)
                SELECT id,'192.0.2.1','RULE-SSH-001','2025-12-01 00:00Z',5 FROM log_source;
                INSERT INTO alert_analysis(alert_id,requested_by,authorization_version,request_key,status,
                    evidence_snapshot,evidence_fingerprint,model_version,prompt_version,analysis_result,completed_at)
                SELECT a.id,u.id,1,gen_random_uuid(),'SUCCEEDED',jsonb_build_object(
                    'version',1,'ruleCode',a.rule_code,'ruleSeverity','HIGH','windowStart',a.window_start,
                    'windowMinutes',5,'threshold',5,'hitCount',a.hit_count,'sampled',false,
                    'events',(SELECT jsonb_agg(jsonb_build_object('logId',id,'time',event_time,'alias','E'||n))
                               FROM (SELECT *,row_number() OVER (ORDER BY id) n FROM security_event) ev)),
                    repeat('a',64),'mock-rag-v1','evidence-rag-v1',
                    '{"retrievalOutcome":"NO_MATCH","citations":[],"output":{"summary":"historical",
                    "assessedSeverity":"HIGH","evidence":[{"alias":"E1","reason":"synthetic"}],
                    "knowledgeReferences":[],"alternativeExplanations":[],"falsePositiveConsiderations":[],
                    "recommendedInvestigationSteps":[],"recommendedMitigations":[],"limitations":[]}}',now()
                FROM security_alert a CROSS JOIN app_user u;
                """);
    }

    private Lease claim() { return tx.execute(s -> queue.claim()); }
    private DetectionQueue.Result complete(Lease job) { return tx.execute(s -> queue.complete(job)); }

    private void stale(Runnable action) {
        try { action.run(); throw new AssertionError(); }
        catch (DetectionQueue.LeaseLost expected) { /* fence held */ }
    }

    private void expire(Lease job) {
        check(db.update("UPDATE detection_task SET lease_until=clock_timestamp()-interval '1 second' WHERE id=?",
                job.task()) == 1);
    }

    private void recover() throws Exception {
        // A1 is leased by the winning process, which has exited. No A2 until A1 commits.
        check(claim() == null);
        db.update("UPDATE detection_task SET lease_until=clock_timestamp()-interval '1 second' WHERE status='RUNNING'");
        var first = claim();
        check(first.attempt()==2);
        db.update("UPDATE detection_task SET lease_until=clock_timestamp()+interval '5 seconds' WHERE id=?",first.task());
        tx.executeWithoutResult(s -> queue.renew(first));
        check(db.queryForObject("SELECT lease_until>clock_timestamp()+interval '8 seconds' FROM detection_task WHERE id=?",
                Boolean.class,first.task()));
        expire(first);
        stale(() -> tx.executeWithoutResult(s -> queue.renew(first)));
        var next = claim();
        check(next.attempt()==3 && next.task().equals(first.task()) && !next.token().equals(first.token()));
        stale(() -> complete(first));
        stale(() -> tx.executeWithoutResult(s -> queue.fail(first)));
        // Suppress the very last write after events, alert and watermark have changed.
        stale(() -> tx.executeWithoutResult(s -> {
            db.execute("SET LOCAL test.fence='on'");
            queue.complete(next);
        }));
        check(db.queryForObject("""
                SELECT last_completed_seq=0 AND watermark IS NULL
                  AND NOT EXISTS(SELECT FROM security_alert WHERE source_id=s.source_id)
                  AND NOT EXISTS(SELECT FROM analysis_intent)
                  AND NOT EXISTS(SELECT FROM security_event WHERE source_id=s.source_id AND detection_status<>'PENDING')
                FROM source_detection_state s WHERE source_id=?
                """,Boolean.class,next.source()));
        check(complete(next).counted()==6);
        for (int i=1;i<=3;i++) {
            var head = claim();
            check(head.attempt()==i && head.source().equals(next.source()));
            tx.executeWithoutResult(s -> queue.fail(head));
            check(claim()==null);
            if (i<3) db.update("UPDATE detection_task SET available_at=clock_timestamp() WHERE id=?",head.task());
        }
        check(db.queryForObject("SELECT blocked AND last_completed_seq=1 FROM source_detection_state WHERE source_id=?",
                Boolean.class,next.source()));
    }

    private void finish() throws Exception {
        var a = claim();
        var b = claim();
        check(a != null && b != null && !a.source().equals(b.source()) && claim()==null);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var x = pool.submit(() -> complete(a));
            var y = pool.submit(() -> complete(b));
            var one = x.get(10,TimeUnit.SECONDS);
            var two = y.get(10,TimeUnit.SECONDS);
            check(one.late()+two.late()==1 && one.future()+two.future()==1 && one.counted()+two.counted()==8);
        }
        var last = claim();
        check(complete(last).counted()==0 && claim()==null);
        UUID id = db.queryForObject("""
                SELECT a.id FROM security_alert a JOIN log_source s ON s.id=a.source_id
                WHERE source_key='alpha' AND hit_count=6
                """,UUID.class);
        var stored = alerts.findById(id).orElseThrow();
        check(alerts.listEvidence(stored,DetectionRule.SSH_FAILURES,100,0).size()==6);
        var evidence = alerts.analyzeWindow(stored,DetectionRule.SSH_FAILURES,100);
        check(evidence.statistics().observedCount()==6);
        db.execute("""
                INSERT INTO security_event(source_id,event_time,source_ip,event_type,detection_status)
                SELECT id, '2024-01-01 00:00Z'::timestamptz+n*interval '1 second',
                    '192.0.2.8','AUTH_FAILURE','COUNTED'
                FROM log_source,generate_series(1,20000) n WHERE source_key='historical';
                ANALYZE security_event;
                """);
        var sql = loader.load("detection/head.sql");
        for (var plan : new String[]{sql, """
                SELECT count(*) FROM security_event WHERE source_id=(SELECT id FROM log_source WHERE source_key='alpha')
                AND event_type='AUTH_FAILURE' AND source_ip='192.0.2.4' AND detection_status='COUNTED'
                AND event_time>='2025-01-01 00:00Z' AND event_time<'2025-01-01 00:05Z'
                """}) {
            db.queryForList("EXPLAIN (ANALYZE,BUFFERS) " + plan,String.class).stream()
                    .filter(line -> line.contains("Execution Time") || line.contains("Index Scan") || line.contains("Seq Scan"))
                    .forEach(line -> System.out.println("PLAN " + line.trim()));
        }
    }
}
