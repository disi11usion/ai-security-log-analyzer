package com.aisecurityloganalyzer.detection.application;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.detection.repository.DetectionRepository;
import com.aisecurityloganalyzer.log.model.SecurityEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.UUID;
import java.util.concurrent.atomic.LongAdder;

@Service
public class DetectionQueue {
    private static final Logger LOG = LoggerFactory.getLogger(DetectionQueue.class);
    private final LongAdder lost = new LongAdder();
    private final JdbcTemplate db;
    private final SqlLoader sql;
    private final DetectionRepository alerts;

    public DetectionQueue(JdbcTemplate db, SqlLoader sql, DetectionRepository alerts) {
        this.db = db;
        this.sql = sql;
        this.alerts = alerts;
    }

    public record Lease(UUID task, UUID source, UUID batch, UUID token, int attempt, String version, long waitMs) {}
    private record State(long completed, OffsetDateTime watermark) {}
    private record Window(DetectionRule rule, String ip, OffsetDateTime start) {}
    private record Event(UUID id, OffsetDateTime time, OffsetDateTime received, String ip,
                         SecurityEvent.Type type, Integer status) {}
    public record Result(int counted, int late, int future, int alertsUpdated) {}
    public static final class LeaseLost extends RuntimeException {}

    private String query(String name) { return sql.load("detection/" + name + ".sql"); }

    @Transactional(timeout=5)
    public Lease claim() {
        var head = db.query(query("head"), (r,i) -> new Lease(r.getObject(1, UUID.class),
                r.getObject(2, UUID.class), r.getObject(3, UUID.class), UUID.randomUUID(),
                r.getInt(4)+1, r.getString(5), r.getLong(6)));
        if (head.isEmpty()) return null;
        var job = head.getFirst();
        if (job.attempt() > 3) {
            // The third worker died. The locked, expired head cannot run a fourth time.
            check(job, db.update("""
                    UPDATE detection_task SET status='FAILED',error_code='LEASE_EXPIRED',completed_at=clock_timestamp(),
                    lease_id=NULL,lease_until=NULL WHERE id=? AND lease_until<=clock_timestamp() AND attempt_count=3
                    """, job.task()));
            block(job);
            return null;
        }
        check(job, db.update(query("claim"), job.token(), job.task()));
        return job;
    }

    private void check(Lease job, int rows) {
        if (rows != 1) {
            lost.increment();
            LOG.warn("LEASE_LOST task={} batch={} attempt={} total={}", job.task(), job.batch(), job.attempt(), lost.sum());
            throw new LeaseLost();
        }
    }

    private State guard(Lease job) {
        var state = db.query(query("lock"), (r,i) -> new State(r.getLong(1), r.getObject(2, OffsetDateTime.class)),
                job.source());
        check(job, state.size());
        check(job, db.queryForList(query("guard"), UUID.class, job.task(), job.source(), job.batch(),
                state.getFirst().completed()+1, job.version(), job.attempt(), job.token()).size());
        return state.getFirst();
    }

    // Called inside the completion transaction too. The row lock fences reclaim until commit or rollback.
    @Transactional(timeout=5)
    public void renew(Lease job) {
        check(job, db.update(query("renew"), job.task(), job.token()));
    }

    @Transactional(timeout=60)
    public Result complete(Lease job) {
        var state = guard(job);
        renew(job);
        if (!DetectionRule.VERSION.equals(job.version())) throw new IllegalStateException("Unknown rule snapshot");
        var events = db.query(query("events"), (r,i) -> new Event(r.getObject(1, UUID.class),
                r.getObject(2, OffsetDateTime.class), r.getObject(3, OffsetDateTime.class), r.getString(4),
                SecurityEvent.Type.valueOf(r.getString(5)), r.getObject(6, Integer.class)), job.batch(), job.source());
        if (events.size() != db.queryForObject("SELECT accepted_count FROM ingest_batch WHERE id=?",
                Integer.class, job.batch())) throw new IllegalStateException("Incomplete batch");
        var changes = new ArrayList<Object[]>();
        var windows = new LinkedHashSet<Window>();
        var next = state.watermark();
        int late = 0, future = 0;
        for (var e : events) {
            var outcome = DetectionPolicy.classify(e.time(), e.received(), state.watermark());
            changes.add(new Object[]{outcome.name(), e.id()});
            switch (outcome) {
                case TOO_LATE -> late++;
                case FUTURE_EVENT_TIME -> future++;
                case COUNTED -> {
                    next = DetectionPolicy.advance(next, e.time());
                    for (var rule : DetectionRule.values()) {
                        if (rule.matches(e.type(), e.status()))
                            windows.add(new Window(rule, e.ip(), rule.windowStart(e.time())));
                    }
                }
            }
        }
        if (!changes.isEmpty()) {
            for (int rows : db.batchUpdate("UPDATE security_event SET detection_status=? WHERE id=? AND detection_status='PENDING'", changes))
                if (rows != 1) throw new IllegalStateException("Event changed");
        }
        int updated = 0, index = 0;
        for (var window : windows) {
            if (Thread.currentThread().isInterrupted()) throw new IllegalStateException("Cancelled");
            if (++index % 16 == 0) renew(job);
            var change = alerts.upsert(job.source(), window.ip(), window.rule(), window.start());
            // AI-003: use AlertChange.id and previous/current counts to enqueue the outbox intent here.
            if (change.isPresent()) updated++;
        }
        check(job, db.update("""
                UPDATE source_detection_state SET last_completed_seq=last_completed_seq+1,
                watermark=?,updated_at=clock_timestamp() WHERE source_id=? AND last_completed_seq=? AND NOT blocked
                """, next, job.source(), state.completed()));
        int counted = events.size()-late-future;
        check(job, db.update(query("complete"), updated, counted, late, future, job.task(), job.token()));
        return new Result(counted, late, future, updated);
    }

    @Transactional(timeout=5)
    public void fail(Lease job) {
        guard(job);
        var failure = DetectionPolicy.failure(job.attempt());
        check(job, db.update(query("fail"), failure.status(), "DETECTION_ERROR", failure.delaySeconds(),
                job.task(), job.token()));
        if ("FAILED".equals(failure.status())) block(job);
    }

    private void block(Lease job) {
        check(job, db.update("UPDATE source_detection_state SET blocked=true,updated_at=clock_timestamp() WHERE source_id=?",
                job.source()));
        LOG.warn("SOURCE_BLOCKED task={} source={}", job.task(), job.source());
    }
}
