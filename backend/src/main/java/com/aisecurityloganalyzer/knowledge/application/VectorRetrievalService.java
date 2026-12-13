package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.common.LoopbackFixture;
import com.aisecurityloganalyzer.model.FixturePrivacy;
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
    private final SecurityTerminology terminology;

    VectorRetrievalService(VectorIndexRepository indexes, VectorSearchSnapshot snapshot, EmbeddingInvoker embedding,
                           SecurityTerminology terminology) {
        this.indexes = indexes;
        this.snapshot = snapshot;
        this.embedding = embedding;
        this.terminology = terminology;
    }

    @Override
    public Result search(Subject subject, Purpose purpose, String query, Category category, int topK, SearchOptions options) {
        if (query == null || query.isBlank() || query.length() > 2000 || query.indexOf('\0') >= 0 || topK < 1 || topK > 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "查询最多 2000 字符，Top-K 范围为 1–10");
        }
        if (options == null || options.mode() == null || options.sourceLimit() < 0 || options.sourceLimit() > 2
                || options.minimumTerms() < 0 || options.minimumTerms() > 4 || options.rrfK() < 1 || options.rrfK() > 100
                || options.candidateLimit() < 10 || options.candidateLimit() > 60
                || (options.mode() == Mode.VECTOR && options.minimumTerms() > 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "无效的检索参数");
        }
        if (subject.audience() == Audience.AUTOMATION && purpose != Purpose.ALERT_ANALYSIS) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (!snapshot.authorized(subject)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        var active = indexes.activeSpace();
        if (active.isEmpty()) {
            return new Result(Outcome.NO_ACTIVE_INDEX, null, List.of(), options.mode());
        }
        var space = active.get();
        if (options.mode() != Mode.LEXICAL && !embedding.supports(space)) {
            return new Result(Outcome.EMBEDDING_DISABLED, space, List.of(), options.mode());
        }
        if (!indexes.hasVisibleIndex(space.id(), subject.audience() == Audience.ADMIN)) {
            return new Result(Outcome.NO_ACTIVE_INDEX, space, List.of(), options.mode());
        }
        var normalized = terminology.normalize(query, options.enhanced());
        if (options.mode() == Mode.LEXICAL) {
            return snapshot.search(subject, space, category, topK, null, normalized, options);
        }
        // Term extraction can remove delimiters from sensitive values. Check before and after.
        if (space.modelRevision().equals("fixture-v1") && FixturePrivacy.sensitive(query)) {
            return new Result(Outcome.DEPENDENCY_UNAVAILABLE, space, List.of(), options.mode());
        }
        float[] vector;
        try {
            var input = List.of(normalized.vector());
            try {
                vector = embedding.embed(space, input, EmbeddingPort.Purpose.QUERY).getFirst();
            } catch (LoopbackFixture.RetryableQuery limited) {
                Thread.sleep(100);
                if (!snapshot.authorized(subject) || indexes.activeSpace().filter(s -> s.id().equals(space.id())).isEmpty()
                        || !indexes.hasVisibleIndex(space.id(), subject.audience() == Audience.ADMIN)) {
                    return new Result(Outcome.DEPENDENCY_UNAVAILABLE, space, List.of(), options.mode());
                }
                vector = embedding.embed(space, input, EmbeddingPort.Purpose.QUERY).getFirst();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return new Result(Outcome.DEPENDENCY_UNAVAILABLE, space, List.of(), options.mode());
        } catch (EmbeddingPort.BudgetDenied denied) {
            return new Result(Outcome.BUDGET_DENIED, space, List.of(), options.mode());
        } catch (RuntimeException unavailable) {
            return new Result(Outcome.DEPENDENCY_UNAVAILABLE, space, List.of(), options.mode());
        }
        return snapshot.search(subject, space, category, topK, vector, normalized, options);
    }
}
