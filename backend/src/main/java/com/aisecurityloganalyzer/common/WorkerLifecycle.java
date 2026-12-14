package com.aisecurityloganalyzer.common;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Metrics;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/** One admission boundary across workloads. Shutdown never waits while holding that boundary. */
@Component
@ConditionalOnWebApplication
final class WorkerLifecycle implements SmartLifecycle {
    private static final Logger LOG = LoggerFactory.getLogger(WorkerLifecycle.class);
    private static final long CANCEL_NANOS = TimeUnit.SECONDS.toNanos(12);
    private enum Phase { NEW, RUNNING, DRAINING, STOPPED, INCOMPLETE }

    @Autowired private MeterRegistry registry = Metrics.globalRegistry;
    private final List<WorkerPool> pools;
    private final List<WorkerPool.Slot> slots = new ArrayList<>();
    private final CountDownLatch closing = new CountDownLatch(1);
    private final Object drainLock = new Object();
    private volatile Phase phase = Phase.NEW;
    private long closedAt;

    WorkerLifecycle(List<WorkerPool> pools) {
        this.pools = pools.stream().sorted(Comparator.comparingLong(pool -> pool.graceNanos)).toList();
    }

    @Override public boolean isAutoStartup() { return false; }
    @Override public boolean isPauseable() { return false; }
    @Override public int getPhase() { return WebServerApplicationContext.GRACEFUL_SHUTDOWN_PHASE; }

    @Override public boolean isRunning() {
        return phase == Phase.RUNNING || phase == Phase.DRAINING;
    }

    @Override
    @EventListener(ApplicationReadyEvent.class)
    public synchronized void start() {
        if (phase != Phase.NEW) return;
        phase = Phase.RUNNING;
        try {
            for (var pool : pools) {
                for (int i = 0; i < pool.consumers; i++) {
                    var slot = pool.new Slot(this, i);
                    slots.add(slot);
                    slot.driver.start();
                }
            }
        } catch (RuntimeException | Error failure) {
            // No poll can pass accepting() until every driver has started.
            closeAdmission();
            throw failure;
        }
    }

    synchronized boolean accepting() {
        return phase == Phase.RUNNING;
    }

    boolean awaitClose(int delayMillis) throws InterruptedException {
        return closing.await(delayMillis, TimeUnit.MILLISECONDS);
    }

    @EventListener(ContextClosedEvent.class)
    synchronized void closeAdmission() {
        if (phase != Phase.NEW && phase != Phase.RUNNING) return;
        closedAt = System.nanoTime();
        phase = Phase.DRAINING;
        closing.countDown();
    }

    @Override public void stop(Runnable callback) {
        closeAdmission();
        // Let Tomcat begin graceful shutdown in this same lifecycle phase.
        Runnable drain = () -> {
            try {
                stop();
            } finally {
                callback.run();
            }
        };
        try {
            Thread.ofVirtual().name("worker-drain").inheritInheritableThreadLocals(false).start(drain);
        } catch (RejectedExecutionException rejected) {
            LOG.warn("DRAIN_START_REJECTED");
            drain.run();
        }
    }

    @Override
    @PreDestroy
    public void stop() {
        closeAdmission();
        synchronized (drainLock) {
            if (phase != Phase.DRAINING) return;
            boolean interrupted = false;
            long forcedAfter = Long.MAX_VALUE;
            // Slots are sorted by grace. Cancel all due work before waiting for cleanup.
            for (var slot : slots) {
                try {
                    if (!interrupted && exitedBy(slot, slot.graceNanos())) continue;
                } catch (InterruptedException signal) {
                    interrupted = true;
                    forcedAfter = System.nanoTime() - closedAt;
                }
                slot.cancel();
            }

            int remaining = 0;
            for (var slot : slots) {
                long deadline = Math.min(slot.graceNanos(), forcedAfter) + CANCEL_NANOS;
                while (slot.driver.isAlive()) {
                    try {
                        if (!exitedBy(slot, deadline)) remaining++;
                        break;
                    } catch (InterruptedException signal) {
                        interrupted = true; // Keep the original deadline even on repeated interruption.
                    }
                }
            }
            phase = remaining == 0 ? Phase.STOPPED : Phase.INCOMPLETE;
            long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - closedAt);
            registry.timer("worker.shutdown", "outcome", remaining == 0 ? "complete" : "incomplete")
                    .record(millis, TimeUnit.MILLISECONDS);
            if (remaining != 0) LOG.warn("DRAIN_TIMEOUT remaining={} durationMs={}", remaining, millis);
            else LOG.info("WORKERS_STOPPED slots={} durationMs={}", slots.size(), millis);
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private boolean exitedBy(WorkerPool.Slot slot, long budget) throws InterruptedException {
        long left = budget - (System.nanoTime() - closedAt);
        return !slot.driver.isAlive() || (left > 0 && slot.driver.join(Duration.ofNanos(left)));
    }
}
