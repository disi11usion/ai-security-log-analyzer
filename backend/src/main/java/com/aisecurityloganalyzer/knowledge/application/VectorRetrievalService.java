package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.knowledge.embedding.EmbeddingPort;
import com.aisecurityloganalyzer.knowledge.embedding.EmbeddingInvoker;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.*;
import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
class VectorRetrievalService implements KnowledgeRetrieval {
    private final VectorIndexRepository indexes;
    private final VectorSearchSnapshot snapshot;
    private final EmbeddingInvoker embedding;

    VectorRetrievalService(VectorIndexRepository indexes, VectorSearchSnapshot snapshot, EmbeddingInvoker embedding) {
        this.indexes = indexes;
        this.snapshot = snapshot;
        this.embedding = embedding;
    }

    @Override
    public Result search(Subject subject, Purpose purpose, String query, Category category, int topK) {
        if (query == null || query.isBlank() || query.length() > 2000 || query.indexOf('\0') >= 0 || topK < 1 || topK > 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "查询最多 2000 字符，Top-K 范围为 1–10");
        }
        if (subject.audience() == Audience.AUTOMATION && purpose != Purpose.ALERT_ANALYSIS) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        var active = indexes.activeSpace();
        if (active.isEmpty()) {
            return new Result(Outcome.NO_ACTIVE_INDEX, null, List.of());
        }
        var space = active.get();
        if (!embedding.supports(space)) {
            return new Result(Outcome.EMBEDDING_DISABLED, space, List.of());
        }
        if (!indexes.hasVisibleIndex(space.id(), subject.audience() == Audience.ADMIN)) {
            return new Result(Outcome.NO_ACTIVE_INDEX, space, List.of());
        }
        float[] vector;
        try {
            vector = embedding.embed(space, List.of(query.strip())).getFirst();
        } catch (EmbeddingPort.BudgetDenied denied) {
            return new Result(Outcome.BUDGET_DENIED, space, List.of());
        } catch (RuntimeException unavailable) {
            return new Result(Outcome.DEPENDENCY_UNAVAILABLE, space, List.of());
        }
        return snapshot.search(subject, space, category, topK, vector);
    }
}
