package com.aisecurityloganalyzer.detection.application;

import com.aisecurityloganalyzer.common.WorkerPool;
import com.aisecurityloganalyzer.detection.repository.DetectionTaskRepository.Lease;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;


@Component
@ConditionalOnWebApplication
@ConditionalOnProperty(name="detection.worker.enabled", matchIfMissing=true)
class DetectionWorker extends WorkerPool {
    private static final Logger LOG = LoggerFactory.getLogger(DetectionWorker.class);
    private final DetectionQueue queue;

    DetectionWorker(DetectionQueue queue, Environment env) {
        super("detection",2,250,env);
        this.queue = queue;
    }

    @Override protected void runOne() {
        var job = queue.claim();
        if (job == null) return;
        claimed(job.waitMs(), job.attempt() > 1, () -> detect(job));
    }

    private void detect(Lease job) {
        long start = System.nanoTime();
        LOG.info("RUNNING task={} batch={} source={} attempt={} waitMs={}",
                job.task(), job.batch(), job.source(), job.attempt(), job.waitMs());
        var attempt = new DetectionQueue.Attempt();
        try {
            var result = queue.complete(job, attempt);
            record(Outcome.COMPLETED);
            LOG.info("SUCCEEDED task={} durationMs={} {}", job.task(), (System.nanoTime()-start)/1_000_000, result);
        } catch (DetectionQueue.LeaseLost ignored) {
            record(Outcome.LOST);
        } catch (RuntimeException error) {
            record(Outcome.FAILED);
            boolean interrupted = Thread.interrupted();
            try {
                var reason = DetectionQueue.reason(error);
                LOG.warn("{} task={} attempt={}",reason,job.task(),job.attempt());
                if (attempt.rolledBack()) queue.recover(job,attempt,reason);
                else LOG.warn("RECOVERY_UNCONFIRMED task={}",job.task());
            } finally {
                if (interrupted) Thread.currentThread().interrupt();
            }
        }
    }
}
