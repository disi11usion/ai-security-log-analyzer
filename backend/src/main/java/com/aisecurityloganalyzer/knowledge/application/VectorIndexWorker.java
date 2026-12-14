package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.common.WorkerPool;
import com.aisecurityloganalyzer.knowledge.embedding.EmbeddingInvoker;
import com.aisecurityloganalyzer.knowledge.embedding.EmbeddingPort;
import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository.ChunkInput;
import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository.Claimed;
import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;


@Component
@ConditionalOnWebApplication
@ConditionalOnProperty(name = "knowledge.embedding.enabled", havingValue = "true", matchIfMissing = true)
class VectorIndexWorker extends WorkerPool {
    private static final int BATCH_SIZE = 24;
    private static final Logger LOGGER = LoggerFactory.getLogger(VectorIndexWorker.class);
    private final VectorIndexRepository indexes;
    private final IndexTransactions transactions;
    private final EmbeddingInvoker embedding;

    VectorIndexWorker(VectorIndexRepository indexes, IndexTransactions transactions, EmbeddingInvoker embedding, Environment env) {
        super("vector-index",1,500,env);
        this.indexes = indexes;
        this.transactions = transactions;
        this.embedding = embedding;
    }

    @Override protected void runOne() {
        indexes.claim().ifPresent(job -> claimed(job.waitMs(), job.attempts() > 1, () -> build(job)));
    }

    private void fail(Claimed job, String reason, boolean retry) {
        record(indexes.fail(job, reason, retry) ? Outcome.FAILED : Outcome.LOST);
    }

    private void build(Claimed job) {
        try {
            if (!embedding.supports(job.space())) {
                fail(job, "EMBEDDING_DISABLED", false);
                return;
            }
            while (transactions.isCurrent(job)) {
                if (Thread.currentThread().isInterrupted()) return;
                var batch = indexes.pendingChunks(job, BATCH_SIZE);
                if (Thread.currentThread().isInterrupted()) return;
                if (batch.isEmpty()) {
                    record(switch (transactions.publish(job)) {
                        case READY -> Outcome.COMPLETED;
                        case STALE -> Outcome.FAILED;
                        case LOST -> Outcome.LOST;
                    });
                    return;
                }
                var vectors = embedding.embed(job.space(), batch.stream().map(ChunkInput::text).toList(),
                        EmbeddingPort.Purpose.INDEX);
                if (Thread.currentThread().isInterrupted()) return;
                if (!transactions.save(job, batch, vectors)) {
                    record(Outcome.LOST);
                    return; // A later worker owns this attempt.
                }
            }
            fail(job, "STALE_DOCUMENT", false);
        } catch (EmbeddingPort.BudgetDenied denied) {
            fail(job, "BUDGET_DENIED", false);
        } catch (RuntimeException error) {
            if (Thread.currentThread().isInterrupted()) return;
            LOGGER.warn("Knowledge indexing attempt failed for {} ({})", job.id(), error.getClass().getSimpleName());
            fail(job, "INDEXING_FAILED", true);
        }
    }
}
