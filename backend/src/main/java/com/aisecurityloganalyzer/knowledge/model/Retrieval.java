package com.aisecurityloganalyzer.knowledge.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class Retrieval {
    private Retrieval() { }

    public enum Category { ACADEMIC, STANDARD, PLAYBOOK, CUSTOM }
    public enum Audience { ADMIN, ANALYST, AUTOMATION }
    public enum Purpose { MANUAL_SEARCH, ALERT_ANALYSIS }
    public enum Outcome { FOUND, NO_MATCHES, LOW_RELEVANCE, NO_ACTIVE_INDEX, SPACE_CHANGED, EMBEDDING_DISABLED, BUDGET_DENIED, DEPENDENCY_UNAVAILABLE }
    public enum Mode { VECTOR, LEXICAL, HYBRID }

    public record SearchOptions(Mode mode, boolean enhanced, int sourceLimit, int minimumTerms, int candidateLimit, int rrfK) {
        public static final SearchOptions BASELINE = new SearchOptions(Mode.VECTOR, false, 0, 0, 20, 60);
        public static final SearchOptions QA_DEFAULT = new SearchOptions(Mode.HYBRID, true, 1, 2, 40, 60);
    }

    public enum JobStatus { PENDING, INDEXING, READY, FAILED }

    public record Space(UUID id, String provider, String model, String modelRevision, int dimensions,
                        String preprocessor, boolean active) { }

    public record Job(UUID id, UUID documentId, UUID versionId, UUID spaceId, JobStatus status,
                      int attempts, String failureCode, int chunkCount, int processed, OffsetDateTime updatedAt) { }

    public record Hit(String sourceId, Category category, UUID documentId, UUID versionId, int versionNumber,
                      UUID chunkId, UUID indexId, long publicationRevision, String title, String source, String license,
                      List<String> headingPath, String content, int sourceStart, int sourceEnd, Double distance, Ranking ranking) {
        public Hit withRanking(Double vectorDistance, Ranking newRanking) {
            return new Hit(sourceId, category, documentId, versionId, versionNumber, chunkId, indexId, publicationRevision,
                    title, source, license, headingPath, content, sourceStart, sourceEnd, vectorDistance, newRanking);
        }
    }

    public record Ranking(Integer vectorRank, Integer lexicalRank, Double fusionScore, Integer matchedTerms) { }
    public record LexicalHit(Hit hit, int matchedTerms) { }

    public record Result(Outcome outcome, Space space, List<Hit> items, Mode mode) {
        public Result(Outcome outcome, Space space, List<Hit> items) {
            this(outcome, space, items, Mode.VECTOR);
        }
    }
}
