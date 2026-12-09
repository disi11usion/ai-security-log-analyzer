package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.knowledge.embedding.EmbeddingInvoker;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.Job;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;
import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class VectorIndexService {
    private final VectorIndexRepository indexes;
    private final CorpusProvenance corpus;
    private final EmbeddingInvoker embedding;

    VectorIndexService(VectorIndexRepository indexes, CorpusProvenance corpus, EmbeddingInvoker embedding) {
        this.indexes = indexes;
        this.corpus = corpus;
        this.embedding = embedding;
    }

    @Transactional
    public Job enqueue(UUID document, UUID version, UUID requestedSpace, UUID actor) {
        if (!indexes.ownsVersion(document, version)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var candidate = indexes.eligible(document, version)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "只能索引有效文档的最新版"));
        var provenance = corpus.resolve(candidate.contentHash(), document);
        Space space = requestedSpace == null ? indexes.activeSpace().orElseThrow(VectorIndexService::unavailable)
                : space(requestedSpace);
        if (!embedding.supports(space)) {
            throw unavailable();
        }
        return job(indexes.enqueue(document, version, candidate, space, provenance.id(), provenance.category(), actor));
    }

    public Job job(UUID id) {
        return indexes.job(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<Space> spaces() {
        return indexes.spaces();
    }

    @Transactional
    public void activate(UUID id) {
        indexes.lockCatalog();
        Space selected = space(id);
        if (!embedding.supports(selected)) {
            throw unavailable();
        }
        if (!selected.active() && !indexes.activate(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "候选空间尚未覆盖当前已发布文档");
        }
    }

    private Space space(UUID id) {
        return indexes.spaces().stream().filter(space -> space.id().equals(id)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Embedding 空间不可用");
    }
}
