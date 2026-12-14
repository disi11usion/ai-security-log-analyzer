package com.aisecurityloganalyzer.common;

import jakarta.annotation.PreDestroy;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** One pool per workload. Only permanent fixed-delay consumers may be scheduled. */
public abstract class WorkerPool {
    private enum Phase { NEW, RUNNING, STOP_ACCEPTING_WORK, DRAINING, STOPPED }
    private final ScheduledExecutorService pool;
    private final int consumers, delay, grace;
    private volatile Phase phase = Phase.NEW;

    protected WorkerPool(String name, int defaults, int interval, Environment env) {
        String prefix = name + ".worker.";
        consumers = Math.clamp(env.getProperty(prefix+"threads", Integer.class, defaults), 1, defaults);
        delay = Math.clamp(env.getProperty(prefix+"delay-ms", Integer.class, interval), 100, 10000);
        grace = Math.clamp(env.getProperty(prefix+"grace-ms", Integer.class, 10000), 100, 30000);
        pool = Executors.newScheduledThreadPool(consumers, Thread.ofPlatform().name(name+"-",0).factory());
    }

    @EventListener(ApplicationReadyEvent.class)
    public synchronized void start() {
        if (phase != Phase.NEW) return;
        phase = Phase.RUNNING;
        for (int i=0; i<consumers; i++) pool.scheduleWithFixedDelay(() -> {
            if (phase != Phase.RUNNING) return;
            try { runOne(); }
            catch (RuntimeException error) {
                LoggerFactory.getLogger(getClass()).warn("POLL_ERROR cause={}",error.getClass().getSimpleName());
            }
        }, i*delay/consumers, delay, TimeUnit.MILLISECONDS);
    }

    protected abstract void runOne();

    @PreDestroy
    public synchronized void stop() {
        phase = Phase.STOP_ACCEPTING_WORK;
        pool.shutdown();
        phase = Phase.DRAINING;
        try {
            if (!pool.awaitTermination(grace,TimeUnit.MILLISECONDS)) {
                pool.shutdownNow();
                if (!pool.awaitTermination(12000,TimeUnit.MILLISECONDS))
                    LoggerFactory.getLogger(getClass()).warn("DRAIN_TIMEOUT");
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        } finally {
            phase = Phase.STOPPED;
        }
    }
}
