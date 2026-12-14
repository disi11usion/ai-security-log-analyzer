package com.aisecurityloganalyzer.common;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Metrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** A slot owns at most one poll, including the claim, transaction callbacks and recovery. */
public abstract class WorkerPool {
    protected enum Outcome { CLAIMED, COMPLETED, FAILED, RETRIED, LOST, CANCELLED, POLL_ERROR, REJECTED }
    private MeterRegistry registry = Metrics.globalRegistry;
    private final AtomicInteger busy = new AtomicInteger();
    private final Logger log = LoggerFactory.getLogger(getClass());
    private final ThreadFactory polls;
    private final int delay;
    private final String name;
    final int consumers;
    final long graceNanos;

    protected WorkerPool(String name, int defaults, int interval, Environment env) {
        this.name = name;
        String prefix = name + ".worker.";
        consumers = Math.clamp(env.getProperty(prefix + "threads", Integer.class, defaults), 1, defaults);
        delay = Math.clamp(env.getProperty(prefix + "delay-ms", Integer.class, interval), 100, 10000);
        int grace = Math.clamp(env.getProperty(prefix + "grace-ms", Integer.class, 10000), 100, 30000);
        graceNanos = TimeUnit.MILLISECONDS.toNanos(grace);
        polls = Thread.ofVirtual().inheritInheritableThreadLocals(false).name(name + "-", 0).factory();
    }

    @Autowired
    final void bindMeters(MeterRegistry meters) {
        registry = meters;
        Gauge.builder("worker.active", busy, AtomicInteger::get).tag("workload", name).register(meters);
        Gauge.builder("worker.available", busy, value -> consumers - value.get())
                .tag("workload", name).register(meters);
    }

    protected final void record(Outcome outcome) {
        registry.counter("worker.events", "workload", name, "outcome", outcome.name()).increment();
    }

    protected final void claimed(long waitMs, boolean retry, Runnable action) {
        record(Outcome.CLAIMED);
        if (retry) record(Outcome.RETRIED);
        registry.timer("worker.queue.wait", "workload", name).record(Math.max(0, waitMs), TimeUnit.MILLISECONDS);
        registry.timer("worker.execution", "workload", name).record(action);
    }

    protected abstract void runOne();

    Thread newPoll(Runnable work) {
        Thread poll = polls.newThread(work);
        // Disabling inheritance also resets the context class loader. Boot's nested
        // SQL resources require the application loader, never a request's loader.
        poll.setContextClassLoader(WorkerPool.class.getClassLoader());
        return poll;
    }

    Thread newDriver(int index, Runnable work) {
        return Thread.ofVirtual().inheritInheritableThreadLocals(false)
                .name(name + "-slot-" + index).unstarted(work);
    }

    final class Slot {
        final Thread driver;
        private final WorkerLifecycle lifecycle;
        private volatile Thread task;

        Slot(WorkerLifecycle lifecycle, int index) {
            this.lifecycle = lifecycle;
            driver = newDriver(index, () -> drive(index * delay / consumers));
        }

        private void drive(int initialDelay) {
            try {
                int wait = initialDelay;
                while (!lifecycle.awaitClose(wait)) {
                    try {
                        task = newPoll(this::poll);
                        task.start();
                        awaitExit(task);
                    } catch (RuntimeException rejected) {
                        record(Outcome.REJECTED);
                        log.warn("POLL_START_FAILED cause={}", rejected.getClass().getSimpleName());
                    } finally {
                        task = null;
                    }
                    wait = delay;
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                if (lifecycle.accepting()) log.warn("WORKER_SLOT_LOST workload={}", name);
            }
        }

        private void poll() {
            // Admission linearizes here, after successful start and before the only claim.
            if (!lifecycle.accepting()) return;
            busy.incrementAndGet();
            try {
                runOne();
            } catch (RuntimeException error) {
                record(Outcome.POLL_ERROR);
                log.warn("POLL_ERROR cause={}", error.getClass().getSimpleName());
            } finally {
                busy.decrementAndGet();
                if (Thread.currentThread().isInterrupted()) record(Outcome.CANCELLED);
            }
        }

        private void awaitExit(Thread child) {
            // An interrupted supervisor must not abandon or replace its active poll.
            boolean interrupted = false;
            while (child.isAlive()) {
                try {
                    child.join();
                } catch (InterruptedException signal) {
                    interrupted = true;
                    child.interrupt();
                }
            }
            if (interrupted) Thread.currentThread().interrupt();
        }

        void cancel() {
            Thread current = task;
            if (current != null) current.interrupt();
        }

        long graceNanos() {
            return graceNanos;
        }
    }
}
