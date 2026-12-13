package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.knowledge.embedding.EmbeddingPort;
import com.aisecurityloganalyzer.knowledge.embedding.EmbeddingInvoker;
import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository;
import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository.ChunkInput;
import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository.Claimed;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnWebApplication
@ConditionalOnProperty(name = "knowledge.embedding.enabled", havingValue = "true", matchIfMissing = true)
class VectorIndexWorker {
    private static final int BATCH_SIZE = 24;
    private static final Logger LOGGER = LoggerFactory.getLogger(VectorIndexWorker.class);
    private final VectorIndexRepository indexes;
    private final IndexTransactions transactions;
    private final EmbeddingInvoker embedding;

    VectorIndexWorker(VectorIndexRepository indexes, IndexTransactions transactions, EmbeddingInvoker embedding) {
        this.indexes = indexes;
        this.transactions = transactions;
        this.embedding = embedding;
    }

    @Scheduled(fixedDelay = 500)
    void runOne() {
        indexes.claim().ifPresent(this::build);
    }

    private void build(Claimed job) {
        try {
            if (!embedding.supports(job.space())) {
                indexes.fail(job, "EMBEDDING_DISABLED", false);
                return;
            }
            while (transactions.isCurrent(job)) {
                var batch = indexes.pendingChunks(job, BATCH_SIZE);
                if (batch.isEmpty()) {
                    transactions.publish(job);
                    return;
                }
                var vectors = embedding.embed(job.space(), batch.stream().map(ChunkInput::text).toList(),
                        EmbeddingPort.Purpose.INDEX);
                if (!transactions.save(job, batch, vectors)) {
                    return; // A later worker owns this attempt.
                }
            }
            indexes.fail(job, "STALE_DOCUMENT", false);
        } catch (EmbeddingPort.BudgetDenied denied) {
            indexes.fail(job, "BUDGET_DENIED", false);
        } catch (RuntimeException error) {
            LOGGER.warn("Knowledge indexing attempt failed for {} ({})", job.id(), error.getClass().getSimpleName());
            indexes.fail(job, "INDEXING_FAILED", true);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    static class Scheduling { }
}
