package com.aisecurityloganalyzer.knowledge.embedding;

import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class EmbeddingInvoker {
    private final EmbeddingPort port;
    private final ThreadPoolExecutor calls = new ThreadPoolExecutor(0, 4, 30, TimeUnit.SECONDS,
            new SynchronousQueue<>(), Thread.ofVirtual().name("knowledge-embedding-", 0).factory());

    EmbeddingInvoker(EmbeddingPort port) {
        this.port = port;
    }

    public boolean supports(Space space) {
        return port.supports(space);
    }

    public List<float[]> embed(Space space, List<String> texts, EmbeddingPort.Purpose purpose) {
        var call = calls.submit(() -> port.embed(space, texts, purpose));
        try {
            return call.get(5, TimeUnit.SECONDS);
        } catch (TimeoutException timeout) {
            call.cancel(true);
            throw new IllegalStateException("Embedding timed out", timeout);
        } catch (InterruptedException interrupted) {
            call.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Embedding interrupted", interrupted);
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof RuntimeException rejected) {
                throw rejected;
            }
            throw new IllegalStateException("Embedding failed", failure);
        }
    }

    @PreDestroy
    void stop() {
        calls.shutdownNow();
    }
}
