package com.aisecurityloganalyzer.analysis.application;

import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;

/** Serialize renewals, but never make cancellation wait for a JDBC monitor. */
final class LeasePulse implements AutoCloseable {
    static final class Lost extends RuntimeException {}
    private final BooleanSupplier renew;
    private final ReentrantLock renewal = new ReentrantLock();
    private final Thread owner = Thread.currentThread();
    private final Thread heartbeat;
    private boolean closed;
    private boolean lost;
    private boolean closing;

    LeasePulse(BooleanSupplier renew) {
        this(renew, 10_000);
    }

    LeasePulse(BooleanSupplier renew, long intervalMillis) {
        this.renew = renew;
        heartbeat = Thread.ofVirtual().inheritInheritableThreadLocals(false)
                .name("analysis-heartbeat").unstarted(() -> beat(intervalMillis));
        heartbeat.setContextClassLoader(LeasePulse.class.getClassLoader());
        heartbeat.start();
    }

    private void beat(long intervalMillis) {
        try {
            while (true) {
                Thread.sleep(intervalMillis);
                if (!extend(false)) return;
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private boolean extend(boolean last) throws InterruptedException {
        renewal.lockInterruptibly();
        try {
            synchronized (this) {
                if (closed || lost || owner.isInterrupted()) return false;
            }
            boolean ok;
            try {
                ok = renew.getAsBoolean();
            } catch (RuntimeException unavailable) {
                LoggerFactory.getLogger(LeasePulse.class).warn("ANALYSIS_RENEW_UNAVAILABLE");
                ok = false;
            }
            synchronized (this) {
                if (closed) return false;
                lost = !ok;
                if (lost && Thread.currentThread() != owner) owner.interrupt();
                if (last) closed = true;
                return ok && !owner.isInterrupted();
            }
        } finally {
            renewal.unlock();
        }
    }

    void checkpoint() { check(false); }

    private void check(boolean last) {
        try {
            if (extend(last)) return;
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
        }
        throw new Lost();
    }

    void finish() {
        check(true);
        close();
        if (alive() || owner.isInterrupted()) throw new Lost();
    }

    boolean alive() { return heartbeat.isAlive(); }

    @Override public void close() {
        synchronized (this) {
            if (closing) return;
            closing = true;
            closed = true;
        }
        if (!alive()) return;
        heartbeat.interrupt();
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        boolean interrupted = false;
        while (alive()) {
            long left = deadline - System.nanoTime();
            if (left <= 0) {
                LoggerFactory.getLogger(LeasePulse.class).warn("HEARTBEAT_DRAIN_TIMEOUT");
                break;
            }
            try {
                heartbeat.join(Duration.ofNanos(left));
            } catch (InterruptedException cancelled) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }
}
