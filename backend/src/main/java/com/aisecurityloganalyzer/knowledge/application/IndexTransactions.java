package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository;
import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository.ChunkInput;
import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository.Claimed;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

@Component
class IndexTransactions {
    private final VectorIndexRepository indexes;

    IndexTransactions(VectorIndexRepository indexes) {
        this.indexes = indexes;
    }

    @Transactional
    boolean save(Claimed job, List<ChunkInput> chunks, List<float[]> vectors) {
        if (!indexes.renew(job)) {
            return false;
        }
        for (int i = 0; i < chunks.size(); i++) {
            var chunk = chunks.get(i);
            indexes.insert(job, chunk.id(), hash(chunk.text()), vectors.get(i));
        }
        return true;
    }

    @Transactional
    void publish(Claimed job) {
        indexes.lockCatalog();
        if (!isCurrent(job)) {
            indexes.fail(job, "STALE_DOCUMENT", false);
            return;
        }
        if (indexes.ready(job)) {
            indexes.publish(job);
        }
    }

    boolean isCurrent(Claimed job) {
        return indexes.eligible(job.documentId(), job.versionId())
                .map(candidate -> candidate.revision() == job.revision())
                .orElse(false);
    }

    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Missing SHA-256", impossible);
        }
    }
}
