package com.aisecurityloganalyzer.analysis.application;

import java.util.function.BooleanSupplier;

/** One heartbeat per active analysis. No queued renewals or transaction spanning inference. */
final class LeasePulse implements AutoCloseable {
    static final class Lost extends RuntimeException {}
    private final BooleanSupplier renew;
    private final Thread heartbeat;
    private final Thread owner = Thread.currentThread();
    private boolean closed;
    private boolean lost;

    LeasePulse(BooleanSupplier renew) {
        this(renew, 10_000);
    }

    LeasePulse(BooleanSupplier renew, long intervalMillis) {
        this.renew = renew;
        heartbeat = Thread.ofVirtual().name("analysis-heartbeat").start(() -> {
            try {
                while (true) {
                    Thread.sleep(intervalMillis);
                    synchronized (this) {
                        if (closed) return;
                        if (!extend()) {
                            owner.interrupt();
                            return;
                        }
                    }
                }
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private boolean extend() {
        try { lost = !renew.getAsBoolean(); }
        catch (RuntimeException unavailable) {
            org.slf4j.LoggerFactory.getLogger(LeasePulse.class).warn("ANALYSIS_RENEW_UNAVAILABLE");
            lost = true;
        }
        return !lost;
    }

    synchronized void checkpoint() {
        if (lost || closed || owner.isInterrupted() || !extend()) throw new Lost();
    }

    synchronized void finish() {
        checkpoint();
        close();
    }

    @Override public synchronized void close() {
        closed = true;
        heartbeat.interrupt();
    }
}
