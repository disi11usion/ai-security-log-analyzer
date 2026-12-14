package com.aisecurityloganalyzer.common;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class WorkerPoolTest {
    private static StandardEnvironment settings() {
        var env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test",
                Map.of("slow.worker.grace-ms", "100", "slow.worker.threads", "99")));
        return env;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(4, TimeUnit.SECONDS)) throw new AssertionError("Gate timed out");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test void duplicateStartAndForcedInterruption() {
        var gate = new CountDownLatch(1);
        var entered = new CountDownLatch(1);
        var interrupted = new AtomicBoolean();
        var calls = new AtomicInteger();
        var pool = new WorkerPool("slow", 1, 100, settings()) {
            protected void runOne() {
                calls.incrementAndGet();
                entered.countDown();
                await(gate);
                interrupted.set(Thread.currentThread().isInterrupted());
            }
        };
        var workers = new WorkerLifecycle(List.of(pool));
        workers.start();
        workers.start();
        await(entered);
        workers.stop();
        assertTrue(interrupted.get());
        assertEquals(1, calls.get());
        assertFalse(workers.isRunning());
    }

    @Test void stopBeforeStartCannotResurrect() {
        var created = new AtomicInteger();
        var pool = new WorkerPool("idle", 1, 500, settings()) {
            @Override Thread newDriver(int index, Runnable work) {
                created.incrementAndGet();
                return super.newDriver(index, work);
            }
            protected void runOne() { fail(); }
        };
        var workers = new WorkerLifecycle(List.of(pool));
        workers.stop();
        workers.start();
        assertEquals(0, created.get());
        assertFalse(workers.isRunning());
    }

    @Test void gracefulAndResilient() {
        var attempts = new AtomicInteger();
        var completed = new AtomicBoolean();
        var started = new CountDownLatch(1);
        var drain = new CountDownLatch(1);
        var pool = new WorkerPool("grace", 1, 100, settings()) {
            protected void runOne() {
                if (attempts.incrementAndGet() == 1) throw new IllegalStateException();
                started.countDown();
                await(drain);
                completed.set(!Thread.currentThread().isInterrupted());
            }
        };
        var workers = new WorkerLifecycle(List.of(pool));
        workers.start();
        await(started);
        var stopped = new CountDownLatch(1);
        workers.stop(stopped::countDown);
        assertFalse(workers.accepting());
        assertEquals(1, stopped.getCount());
        drain.countDown();
        await(stopped);
        assertTrue(completed.get());
        assertEquals(2, attempts.get());
    }

    @Test void admissionIsBoundedAndWorkloadsAreIsolated() {
        var entered = new CountDownLatch(2);
        var other = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var claims = new AtomicInteger();
        var virtual = new AtomicBoolean(true);
        var full = new WorkerPool("slow", 2, 100, settings()) {
            protected void runOne() {
                if (!Thread.currentThread().isVirtual()) virtual.set(false);
                claims.incrementAndGet();
                entered.countDown();
                await(release);
            }
        };
        var independent = new WorkerPool("fast", 1, 100, settings()) {
            protected void runOne() {
                if (entered.getCount() == 0) other.countDown();
            }
        };
        var workers = new WorkerLifecycle(List.of(full, independent));
        workers.start();
        try {
            await(other);
            assertTrue(virtual.get());
            assertEquals(2, claims.get());
        } finally {
            workers.closeAdmission();
            release.countDown();
            workers.stop();
        }
        assertEquals(2, claims.get());
    }

    @Test void freshVirtualPollAfterInterruptionAndFixedDelay() {
        var inherited = new InheritableThreadLocal<String>();
        var first = new AtomicReference<Thread>();
        var finished = new AtomicLong();
        var elapsed = new AtomicLong();
        var clean = new AtomicBoolean();
        var next = new CountDownLatch(1);
        var pool = new WorkerPool("renew", 1, 100, settings()) {
            protected void runOne() {
                Thread owner = Thread.currentThread();
                if (first.compareAndSet(null, owner)) {
                    owner.interrupt();
                    finished.set(System.nanoTime());
                } else {
                    elapsed.set(System.nanoTime() - finished.get());
                    clean.set(owner.isVirtual() && !first.get().isAlive() && !owner.isInterrupted()
                            && owner.getContextClassLoader() == WorkerPool.class.getClassLoader()
                            && inherited.get() == null);
                    next.countDown();
                }
            }
        };
        var workers = new WorkerLifecycle(List.of(pool));
        inherited.set("request");
        try {
            workers.start();
            await(next);
        } finally {
            inherited.remove();
            workers.stop();
        }
        assertTrue(clean.get());
        assertTrue(elapsed.get() >= TimeUnit.MILLISECONDS.toNanos(100));
    }

    @Test void rejectedStartRetriesWithoutClaiming() {
        var starts = new AtomicInteger();
        var claimedOn = new AtomicInteger();
        var claimed = new CountDownLatch(1);
        var pool = new WorkerPool("reject", 1, 100, settings()) {
            @Override Thread newPoll(Runnable work) {
                if (starts.incrementAndGet() == 1) throw new RejectedExecutionException();
                return super.newPoll(work);
            }
            protected void runOne() {
                claimedOn.compareAndSet(0, starts.get());
                claimed.countDown();
            }
        };
        var workers = new WorkerLifecycle(List.of(pool));
        workers.start();
        await(claimed);
        workers.stop();
        assertEquals(2, claimedOn.get());
    }

    @Test void stopFencesStartedButNotYetAdmittedPoll() {
        var started = new CountDownLatch(1);
        var admit = new CountDownLatch(1);
        var claims = new AtomicInteger();
        var pool = new WorkerPool("race", 1, 100, settings()) {
            @Override Thread newPoll(Runnable work) {
                return super.newPoll(() -> {
                    started.countDown();
                    await(admit);
                    work.run();
                });
            }
            protected void runOne() { claims.incrementAndGet(); }
        };
        var workers = new WorkerLifecycle(List.of(pool));
        workers.start();
        await(started);
        workers.closeAdmission();
        admit.countDown();
        workers.stop();
        assertEquals(0, claims.get());
    }

    @Test void shorterGraceCancelsOnlyItsOwnGroup() {
        var active = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var cancelled = new CountDownLatch(1);
        var completed = new AtomicBoolean();
        var longer = new WorkerPool("grace", 1, 10000, settings()) {
            protected void runOne() {
                active.countDown();
                await(release);
                completed.set(!Thread.currentThread().isInterrupted());
            }
        };
        var shorter = new WorkerPool("slow", 1, 10000, settings()) {
            protected void runOne() {
                active.countDown();
                await(release);
                if (Thread.currentThread().isInterrupted()) cancelled.countDown();
            }
        };
        var workers = new WorkerLifecycle(List.of(longer, shorter));
        workers.start();
        await(active);
        var stopped = new CountDownLatch(1);
        workers.stop(stopped::countDown);
        try {
            await(cancelled);
            assertEquals(1, stopped.getCount());
        } finally {
            release.countDown();
        }
        await(stopped);
        assertTrue(completed.get());
    }

    @Test void interruptedCoordinatorWaitsForExitAndRestoresInterrupt() throws Exception {
        var entered = new CountDownLatch(1);
        var cancelled = new CountDownLatch(1);
        var cleanup = new CountDownLatch(1);
        var restored = new AtomicBoolean();
        var pool = new WorkerPool("grace", 1, 100, settings()) {
            protected void runOne() {
                entered.countDown();
                try {
                    cleanup.await();
                } catch (InterruptedException signal) {
                    cancelled.countDown();
                    await(cleanup);
                    Thread.currentThread().interrupt();
                }
            }
        };
        var workers = new WorkerLifecycle(List.of(pool));
        workers.start();
        await(entered);
        var drain = Thread.startVirtualThread(() -> {
            Thread.currentThread().interrupt();
            workers.stop();
            restored.set(Thread.currentThread().isInterrupted());
        });
        try {
            await(cancelled);
            assertTrue(drain.isAlive());
        } finally {
            cleanup.countDown();
        }
        assertTrue(drain.join(Duration.ofSeconds(2)));
        assertTrue(restored.get());
        assertFalse(workers.isRunning());
    }

    @Test void partialStartupFailureClosesEverySlotBeforeFirstClaim() {
        var first = new AtomicReference<Thread>();
        var claims = new AtomicInteger();
        var pool = new WorkerPool("broken", 2, 100, settings()) {
            @Override Thread newDriver(int index, Runnable work) {
                if (index == 1) throw new RejectedExecutionException();
                first.set(super.newDriver(index, work));
                return first.get();
            }
            protected void runOne() { claims.incrementAndGet(); }
        };
        var workers = new WorkerLifecycle(List.of(pool));
        assertThrows(RejectedExecutionException.class, workers::start);
        workers.stop();
        assertFalse(first.get().isAlive());
        assertEquals(0, claims.get());
    }

    @Test void concurrentStartAndStopCannotReopenOrLeak() throws Exception {
        var race = new CountDownLatch(1);
        var latest = new AtomicReference<Thread>();
        var pool = new WorkerPool("race", 1, 10000, settings()) {
            protected void runOne() { latest.set(Thread.currentThread()); }
        };
        var workers = new WorkerLifecycle(List.of(pool));
        var start = Thread.startVirtualThread(() -> { await(race); workers.start(); });
        var stop = Thread.startVirtualThread(() -> { await(race); workers.stop(); });
        race.countDown();
        assertTrue(start.join(Duration.ofSeconds(2)));
        assertTrue(stop.join(Duration.ofSeconds(2)));
        workers.start();
        assertFalse(workers.isRunning());
        assertTrue(latest.get() == null || !latest.get().isAlive());
    }

    @Test void metricsDistinguishOccupiedCapacityFromFinishedWork() {
        var entered = new CountDownLatch(1);
        var finish = new CountDownLatch(1);
        var meters = new SimpleMeterRegistry();
        try {
            var group = new WorkerPool("test", 1, 10000, settings()) {
                protected void runOne() {
                    claimed(17, true, () -> {
                        entered.countDown();
                        await(finish);
                        record(Outcome.COMPLETED);
                    });
                }
            };
            group.bindMeters(meters);
            var workers = new WorkerLifecycle(List.of(group));
            workers.start();
            try {
                await(entered);
                assertEquals(1, meters.get("worker.active").gauge().value());
                assertEquals(0, meters.get("worker.available").gauge().value());
                assertEquals(1, meters.get("worker.events").tag("outcome", "RETRIED").counter().count());
            } finally {
                workers.closeAdmission();
                finish.countDown();
                workers.stop();
            }
            assertEquals(1, meters.get("worker.available").gauge().value());
            assertEquals(1, meters.get("worker.execution").timer().count());
            assertEquals(17, meters.get("worker.queue.wait").timer().totalTime(TimeUnit.MILLISECONDS));
            assertEquals(1, meters.get("worker.events").tag("outcome", "COMPLETED").counter().count());
        } finally {
            meters.close();
        }
    }
}
