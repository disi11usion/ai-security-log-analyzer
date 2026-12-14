package com.aisecurityloganalyzer.detection.application;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnWebApplication
@ConditionalOnProperty(name="detection.worker.enabled", matchIfMissing=true)
class DetectionWorker {
    private static final Logger LOG = LoggerFactory.getLogger(DetectionWorker.class);
    private final DetectionQueue queue;
    private final java.util.concurrent.ScheduledExecutorService workers =
            Executors.newScheduledThreadPool(2, Thread.ofPlatform().name("detection-", 0).factory());

    DetectionWorker(DetectionQueue queue) { this.queue = queue; }

    @EventListener(ApplicationReadyEvent.class)
    void start() {
        // Two permanent consumers. No claimed jobs waiting in an executor queue.
        for (int i=0; i<2; i++) workers.scheduleWithFixedDelay(this::poll, i*125L, 250, TimeUnit.MILLISECONDS);
    }

    private void poll() {
        try {
            var job = queue.claim();
            if (job == null) return;
            long start = System.nanoTime();
            LOG.info("RUNNING task={} batch={} source={} attempt={} waitMs={}",
                    job.task(), job.batch(), job.source(), job.attempt(), job.waitMs());
            try {
                var result = queue.complete(job);
                LOG.info("SUCCEEDED task={} durationMs={} {}", job.task(), (System.nanoTime()-start)/1_000_000, result);
            } catch (DetectionQueue.LeaseLost ignored) {
                // Already recorded at the fence. Never mutate another worker's lease.
            } catch (RuntimeException failure) {
                queue.fail(job);
                LOG.warn("DETECTION_ERROR task={} attempt={} next={} cause={}", job.task(), job.attempt(),
                        DetectionPolicy.failure(job.attempt()), failure.getClass().getSimpleName());
            }
        } catch (RuntimeException failure) {
            LOG.warn("DETECTION_POLL_ERROR cause={}", failure.getClass().getSimpleName());
        }
    }

    @PreDestroy
    void stop() {
        workers.shutdownNow();
        try {
            if (!workers.awaitTermination(10, TimeUnit.SECONDS)) LOG.warn("DETECTION_STOP_TIMEOUT");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
