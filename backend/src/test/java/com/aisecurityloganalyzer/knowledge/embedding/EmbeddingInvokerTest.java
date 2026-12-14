package com.aisecurityloganalyzer.knowledge.embedding;

import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class EmbeddingInvokerTest {
    private static EmbeddingPort port(Runnable action) {
        return new EmbeddingPort() {
            public boolean supports(Space space) { return true; }
            public List<float[]> embed(Space space, List<String> texts, Purpose purpose) {
                action.run();
                return List.of();
            }
        };
    }

    private static void call(EmbeddingInvoker invoker) {
        invoker.embed(null, List.of("fixture"), EmbeddingPort.Purpose.QUERY);
    }

    private static void ignoreInterrupts(CountDownLatch release) {
        boolean interrupted = false;
        while (release.getCount() != 0) {
            try {
                release.await();
            } catch (InterruptedException ignored) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

    @Test void cancelledCallOccupiesItsSlotUntilProviderExits() throws Exception {
        var entered = new CountDownLatch(4);
        var release = new CountDownLatch(1);
        var count = new AtomicInteger();
        var interrupted = new AtomicInteger();
        var invoker = new EmbeddingInvoker(port(() -> {
            if (Thread.currentThread().isVirtual()) count.incrementAndGet();
            entered.countDown();
            ignoreInterrupts(release);
        }));
        var callers = new Thread[4];
        try {
            for (int i = 0; i < callers.length; i++) {
                callers[i] = Thread.startVirtualThread(() -> {
                    try {
                        call(invoker);
                    } catch (IllegalStateException expected) {
                        if (Thread.currentThread().isInterrupted()) interrupted.incrementAndGet();
                    }
                });
            }
            assertTrue(entered.await(3, TimeUnit.SECONDS));
            for (Thread t : callers) t.interrupt();
            for (Thread t : callers) t.join();
            assertEquals(4, interrupted.get());
            assertEquals(0, invoker.available());
            assertThrows(RejectedExecutionException.class, () -> call(invoker));
            assertEquals(4, count.get());
        } finally {
            release.countDown();
            invoker.stop();
        }
        assertEquals(4, invoker.available());
        assertThrows(RejectedExecutionException.class, () -> call(invoker));
    }

    @Test void timeoutBeforeProviderStartsCannotSendOrLeak() {
        var release = new CountDownLatch(1);
        var sent = new AtomicBoolean();
        var invoker = new EmbeddingInvoker(port(() -> sent.set(true)), task ->
                Thread.ofVirtual().unstarted(() -> { ignoreInterrupts(release); task.run(); }), 50);
        try {
            assertInstanceOf(TimeoutException.class,
                    assertThrows(IllegalStateException.class, () -> call(invoker)).getCause());
            assertEquals(3, invoker.available());
        } finally {
            release.countDown();
            invoker.stop();
        }
        assertFalse(sent.get());
        assertEquals(4, invoker.available());
    }

    @Test void rejectionAndProviderFailureReleaseExactlyOnce() {
        var reject = new AtomicBoolean(true);
        var providerThread = new AtomicReference<Thread>();
        var invoker = new EmbeddingInvoker(port(() -> {
            providerThread.set(Thread.currentThread());
            throw new EmbeddingPort.BudgetDenied();
        }), task -> {
            if (reject.getAndSet(false)) throw new RejectedExecutionException();
            return Thread.ofVirtual().unstarted(task);
        }, 2000);
        try {
            assertThrows(RejectedExecutionException.class, () -> call(invoker));
            assertEquals(4, invoker.available());
            assertThrows(EmbeddingPort.BudgetDenied.class, () -> call(invoker));
        } finally {
            invoker.stop();
        }
        assertFalse(providerThread.get().isAlive());
        assertEquals(4, invoker.available());
    }
}
