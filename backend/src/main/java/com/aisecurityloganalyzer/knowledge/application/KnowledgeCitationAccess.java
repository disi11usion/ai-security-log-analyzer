package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.common.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class KnowledgeCitationAccess {
    private final JdbcClient jdbc;
    private final String sharedCitations;
    private final String cloudChunk;
    private final String currentCitations;

    KnowledgeCitationAccess(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        cloudChunk = sql.load("knowledge-index/cloud-chunk.sql");
        this.sharedCitations = sql.load("knowledge-index/shared-citations.sql");
        currentCitations = sql.load("knowledge-index/current-citations.sql");
    }

    public boolean approved(com.aisecurityloganalyzer.knowledge.model.Retrieval.Hit hit, Set<String> hashes) {
        return !hashes.isEmpty() && jdbc.sql(cloudChunk).param("approved",hashes).param("index",hit.indexId())
                .param("chunk",hit.chunkId()).param("content",hit.content()).query(Boolean.class).single();
    }

    public Set<UUID> sharedChunks(UUID indexId, List<UUID> chunks) {
        return query(sharedCitations, indexId, chunks);
    }

    public Set<UUID> currentChunks(UUID indexId, List<UUID> chunks) {
        return query(currentCitations, indexId, chunks);
    }

    private Set<UUID> query(String statement, UUID indexId, List<UUID> chunks) {
        if (chunks.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(jdbc.sql(statement).param("indexId", indexId).param("chunks", chunks)
                .query(UUID.class).list());
    }
}
