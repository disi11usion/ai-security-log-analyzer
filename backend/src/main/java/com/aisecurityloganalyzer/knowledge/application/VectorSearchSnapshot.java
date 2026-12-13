package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.auth.repository.UserAccountRepository;
import com.aisecurityloganalyzer.knowledge.application.KnowledgeRetrieval.Subject;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.*;
import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Component
class VectorSearchSnapshot {
    private final VectorIndexRepository indexes;
    private final UserAccountRepository accounts;

    VectorSearchSnapshot(VectorIndexRepository indexes, UserAccountRepository accounts) {
        this.indexes = indexes;
        this.accounts = accounts;
    }

    boolean authorized(Subject subject) {
        return subject.audience() == Audience.AUTOMATION
                || accounts.isSessionCurrent(subject.accountId(), subject.authorizationVersion());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    Result search(Subject subject, Space space, Category category, int topK, float[] vector, SecurityTerminology.Query query, SearchOptions options) {
        if (!authorized(subject)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        if (indexes.activeSpace().filter(active -> active.id().equals(space.id())).isEmpty()) {
            return new Result(Outcome.SPACE_CHANGED, null, List.of(), options.mode());
        }
        boolean admin = subject.audience() == Audience.ADMIN;
        if (!indexes.hasVisibleIndex(space.id(), admin)) {
            return new Result(Outcome.NO_ACTIVE_INDEX, space, List.of(), options.mode());
        }
        if (options.equals(SearchOptions.BASELINE)) {
            var hits = indexes.search(space.id(), admin, category, topK, vector);
            return new Result(hits.isEmpty() ? Outcome.NO_MATCHES : Outcome.FOUND, space, hits, options.mode());
        }
        int candidates = Math.max(topK, options.candidateLimit());
        List<Hit> vectorHits = vector == null ? List.of() : indexes.search(space.id(), admin, category, candidates, vector);
        List<LexicalHit> lexicalHits = query.terms().isEmpty() || (options.mode() == Mode.VECTOR && options.minimumTerms() == 0)
                ? List.of() : indexes.searchLexical(space.id(), admin, category, candidates, query.terms(), query.disjunction());
        var hits = RankFusion.select(vectorHits, lexicalHits, options, topK);
        Outcome outcome = !hits.isEmpty() ? Outcome.FOUND : vectorHits.isEmpty() && lexicalHits.isEmpty()
                ? Outcome.NO_MATCHES : Outcome.LOW_RELEVANCE;
        return new Result(outcome, space, hits, options.mode());
    }
}
