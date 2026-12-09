package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.knowledge.model.Retrieval.Category;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Component
final class CorpusProvenance {
    private final Map<String, Source> byHash;

    CorpusProvenance() throws IOException {
        var entries = new HashMap<String, Source>();
        try (var manifest = new ClassPathResource("knowledge-corpus/manifest.json").getInputStream()) {
            for (var source : JsonMapper.builder().build().readTree(manifest).path("sources")) {
                Category category = switch (source.path("publication_type").asText()) {
                    case "academic_article" -> Category.ACADEMIC;
                    case "technical_guideline" -> Category.STANDARD;
                    case "project_playbook" -> Category.PLAYBOOK;
                    default -> null;
                };
                if (category == null) {
                    continue;
                }
                var provenance = new Source(source.path("source_id").asText(), category);
                for (var file : source.path("import_files")) {
                    Source existing = entries.putIfAbsent(file.path("sha256").asText(), provenance);
                    if (existing != null && !existing.equals(provenance)) {
                        throw new IllegalStateException("Conflicting corpus source for content hash");
                    }
                }
            }
        }
        byHash = Map.copyOf(entries);
    }

    Source resolve(String hash, UUID documentId) {
        return byHash.getOrDefault(hash, new Source("DOC-" + documentId, Category.CUSTOM));
    }

    record Source(String id, Category category) { }
}
