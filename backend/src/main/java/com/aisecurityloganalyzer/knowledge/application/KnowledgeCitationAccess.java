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

    KnowledgeCitationAccess(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.sharedCitations = sql.load("knowledge-index/shared-citations.sql");
    }

    public Set<UUID> sharedChunks(UUID indexId, List<UUID> chunks) {
        if (chunks.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(jdbc.sql(sharedCitations).param("indexId", indexId).param("chunks", chunks)
                .query(UUID.class).list());
    }
}
