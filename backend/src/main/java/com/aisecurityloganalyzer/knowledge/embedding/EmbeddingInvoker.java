package com.aisecurityloganalyzer.knowledge.embedding;

import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class EmbeddingInvoker {
    private final EmbeddingPort port;
    private final ExecutorService calls;
    private final Semaphore capacity = new Semaphore(4);
    private final Set<FutureTask<?>> active = new HashSet<>();
    private final long timeoutMillis;

    @Autowired
    EmbeddingInvoker(EmbeddingPort port) {
        this(port, Thread.ofVirtual().name("knowledge-embedding-", 0)
                .inheritInheritableThreadLocals(false).factory(), 5000);
    }

    EmbeddingInvoker(EmbeddingPort port, ThreadFactory factory, long timeoutMillis) {
        this.port = port;
        this.timeoutMillis = timeoutMillis;
        calls = Executors.newThreadPerTaskExecutor(task -> {
            Thread thread = factory.newThread(task);
            thread.setContextClassLoader(EmbeddingInvoker.class.getClassLoader());
            return thread;
        });
    }

    public boolean supports(Space space) { return port.supports(space); }

    public List<float[]> embed(Space space, List<String> texts, EmbeddingPort.Purpose purpose) {
        if (Thread.currentThread().isInterrupted()) throw new IllegalStateException("Embedding interrupted");
        var call = new FutureTask<>(() -> port.embed(space, texts, purpose));
        submit(call);
        try {
            return call.get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeout) {
            call.cancel(true);
            throw new IllegalStateException("Embedding timed out", timeout);
        } catch (InterruptedException interrupted) {
            call.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Embedding interrupted", interrupted);
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof RuntimeException rejected) throw rejected;
            throw new IllegalStateException("Embedding failed", failure);
        }
    }

    private synchronized void submit(FutureTask<?> call) {
        if (calls.isShutdown() || !capacity.tryAcquire()) throw new RejectedExecutionException("Embedding unavailable");
        active.add(call);
        try {
            // Cancelling the inner future must never skip the outer release or free capacity early.
            calls.execute(() -> {
                try {
                    call.run();
                } finally {
                    release(call);
                }
            });
        } catch (RuntimeException | Error rejected) {
            release(call);
            throw rejected;
        }
    }

    private synchronized void release(FutureTask<?> call) {
        if (active.remove(call)) capacity.release();
    }

    @Autowired(required = false)
    void bindMeters(MeterRegistry registry) {
        Gauge.builder("provider.active", this, e -> 4 - e.available()).tag("kind", "embedding").register(registry);
    }

    int available() { return capacity.availablePermits(); }

    @PreDestroy
    void stop() {
        synchronized (this) {
            calls.shutdown();
            active.forEach(call -> call.cancel(true));
        }
        boolean interrupted = false;
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!calls.isTerminated()) {
            long left = end - System.nanoTime();
            if (left <= 0) {
                LoggerFactory.getLogger(getClass()).warn("EMBEDDING_DRAIN_TIMEOUT active={}", 4 - available());
                break;
            }
            try {
                calls.awaitTermination(left, TimeUnit.NANOSECONDS);
            } catch (InterruptedException signal) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }
}
