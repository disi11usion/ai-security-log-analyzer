package com.aisecurityloganalyzer.detection.application;

import com.aisecurityloganalyzer.anomaly.AnomalyDetector;
import com.aisecurityloganalyzer.detection.repository.DetectionTaskRepository;
import com.aisecurityloganalyzer.detection.repository.DetectionTaskRepository.Lease;
import com.aisecurityloganalyzer.detection.repository.DetectionTaskRepository.State;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.detection.repository.DetectionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.sql.SQLException;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.UUID;
import java.util.concurrent.atomic.LongAdder;

@Service
public class DetectionQueue {
    private static final Logger LOG = LoggerFactory.getLogger(DetectionQueue.class);
    private final LongAdder lost = new LongAdder();
    private final DetectionTaskRepository tasks;
    private final DetectionRepository alerts;

    private final AnomalyDetector anomalies;

    public DetectionQueue(DetectionTaskRepository tasks, DetectionRepository alerts, AnomalyDetector anomalies) {
        this.anomalies = anomalies;
        this.tasks = tasks;
        this.alerts = alerts;
    }

    private record Window(DetectionRule rule, String ip, OffsetDateTime start) {}
    public record Result(int counted, int late, int future, int alertsUpdated) {}
    public static final class LeaseLost extends RuntimeException {}


    @Transactional(timeout=5)
    public Lease claim() {
        tasks.limits();
        var job = tasks.lockHead().orElse(null);
        if (job == null) return null;
        if (job.attempt() > 3) {
            // The third worker died. The locked, expired head cannot run a fourth time.
            check(job, tasks.expire(job));
            block(job);
            return null;
        }
        check(job, tasks.claim(job));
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
        var state = tasks.lockState(job.source());
        check(job, state.isPresent() ? 1 : 0);
        check(job, tasks.guard(job,state.orElseThrow().completed()+1));
        return state.orElseThrow();
    }

    // Called inside the completion transaction too. The row lock fences reclaim until commit or rollback.
    @Transactional(timeout=5)
    public void renew(Lease job) {
        check(job, tasks.renew(job));
    }

    @Transactional(timeout=60)
    public Result complete(Lease job) {
        return complete(job,new Attempt());
    }

    public static final class Cancelled extends RuntimeException {}
    public static final class Attempt implements TransactionSynchronization {
        private UUID token;
        private boolean rolledBack;
        public boolean rolledBack() { return rolledBack; }
        @Override public void afterCompletion(int status) { rolledBack = status == STATUS_ROLLED_BACK; }
        @Override public void beforeCommit(boolean readOnly) { checkCancellation(); }
    }

    private static void checkCancellation() {
        if (Thread.currentThread().isInterrupted()) throw new Cancelled();
    }

    @Transactional(timeout=60)
    public Result complete(Lease job, Attempt attempt) {
        if (attempt.token != null) throw new IllegalArgumentException();
        attempt.token = job.token();
        TransactionSynchronizationManager.registerSynchronization(attempt);
        checkCancellation();
        tasks.limits();
        var state = guard(job);
        renew(job);
        if (!DetectionRule.VERSION.equals(job.version())) throw new IllegalStateException("Unknown rule snapshot");
        var events = tasks.events(job);
        if (events.size() != tasks.accepted(job.batch())) throw new IllegalStateException("Incomplete batch");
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
                    next = DetectionPolicy.advance(next, e.time(), e.received());
                    for (var rule : DetectionRule.FIXED) {
                        if (rule.matches(e.type(), e.status()))
                            windows.add(new Window(rule, e.ip(), rule.windowStart(e.time())));
                    }
                }
            }
        }
        if (!changes.isEmpty()) {
            for (int rows : tasks.classify(changes))
                if (rows != 1) throw new IllegalStateException("Event changed");
        }
        int updated = 0, index = 0;
        for (var window : windows) {
            checkCancellation();
            if (++index % 16 == 0) renew(job);
            var change = alerts.upsert(job.source(), window.ip(), window.rule(), window.start());
            if (change.isPresent()) {
                if (tasks.recordIntent(job.batch(),change.get()) != 1)
                    throw new IllegalStateException("Missing analysis intent");
                updated++;
            }
        }
        int counted = events.size()-late-future;
        // A duplicate-only or rejected batch cannot advance the watermark or revise evidence.
        if (counted > 0) {
            var signals = anomalies.detect(job.source(), job.batch(), next, () -> {
                checkCancellation();
                renew(job);
            });
            for (var signal : signals) {
                var change = new DetectionRepository.AlertChange(signal.alert(),signal.previous(),signal.hits());
                if (tasks.recordIntent(job.batch(),change) != 1)
                    throw new IllegalStateException("Missing statistical analysis intent");
                updated++;
            }
        }
        check(job, tasks.advance(job.source(),state,next));
        checkCancellation();
        check(job, tasks.complete(job,updated,counted,late,future));
        return new Result(counted, late, future, updated);
    }

    public enum Reason { SHUTDOWN_CANCELLED, LOCK_TIMEOUT, STATEMENT_TIMEOUT, DETECTION_ERROR }

    public static Reason reason(Throwable error) {
        for (Throwable e=error; e!=null; e=e.getCause()) {
            if (e instanceof Cancelled) return Reason.SHUTDOWN_CANCELLED;
            if (e instanceof SQLException sql) {
                if ("55P03".equals(sql.getSQLState())) return Reason.LOCK_TIMEOUT;
                if ("57014".equals(sql.getSQLState())) return Reason.STATEMENT_TIMEOUT;
            }
        }
        return Reason.DETECTION_ERROR;
    }

    @Transactional(timeout=5)
    public void recover(Lease job, Attempt attempt, Reason reason) {
        if (!attempt.rolledBack() || !job.token().equals(attempt.token)) throw new IllegalArgumentException();
        tasks.limits();
        boolean shutdown = reason == Reason.SHUTDOWN_CANCELLED;
        if ((shutdown || reason == Reason.LOCK_TIMEOUT) && !tasks.refunded(job, shutdown)) {
            // This path locks only the task. Never acquire state after the task, even on CAS failure.
            check(job, tasks.release(job, reason.name(), shutdown));
        } else {
            fail(job, reason);
        }
    }

    @Transactional(timeout=5)
    public void fail(Lease job) {
        tasks.limits();
        fail(job,Reason.DETECTION_ERROR);
    }

    private void fail(Lease job, Reason reason) {
        guard(job);
        var failure = DetectionPolicy.failure(job.attempt());
        check(job, tasks.fail(job,failure.status(),reason.name(),failure.delaySeconds()));
        if ("FAILED".equals(failure.status())) block(job);
    }

    private void block(Lease job) {
        check(job, tasks.block(job.source()));
        LOG.warn("SOURCE_BLOCKED task={} source={}", job.task(), job.source());
    }
}
