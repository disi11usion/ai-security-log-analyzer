package com.aisecurityloganalyzer.common;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class WorkerPoolTest {
    private static StandardEnvironment settings() {
        var env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test",
                Map.of("slow.worker.grace-ms","100","slow.worker.threads","99")));
        return env;
    }

    @Test void drainAndStop() throws Exception {
        var gate = new CountDownLatch(1);
        var entered = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);
        var calls = new AtomicInteger();
        var pool = new WorkerPool("slow",1,100,settings()) {
            protected void runOne() {
                calls.incrementAndGet();
                entered.countDown();
                try { gate.await(3, TimeUnit.SECONDS); }
                catch (InterruptedException e) { interrupted.countDown(); }
            }
        };
        pool.start();
        pool.start();
        assertTrue(entered.await(2,TimeUnit.SECONDS));
        pool.stop();
        assertEquals(0,interrupted.getCount());
        assertEquals(1,calls.get());
        var idle = new WorkerPool("idle",1,500,settings()) {
            protected void runOne() { fail(); }
        };
        idle.stop();
        idle.start();
    }

    @Test void gracefulAndResilient() throws Exception {
        var attempts = new AtomicInteger();
        var completed = new CountDownLatch(1);
        var started = new CountDownLatch(1);
        var drain = new CountDownLatch(1);
        var pool = new WorkerPool("grace",1,100,settings()) {
            protected void runOne() {
                if (attempts.incrementAndGet()==1) throw new IllegalStateException();
                started.countDown();
                try {
                    if (drain.await(2,TimeUnit.SECONDS)) completed.countDown();
                } catch (InterruptedException ignored) { }
            }
        };
        pool.start();
        assertTrue(started.await(2,TimeUnit.SECONDS));
        Thread.ofVirtual().start(drain::countDown);
        pool.stop();
        assertEquals(0,completed.getCount());
        assertEquals(2,attempts.get());
    }
}
