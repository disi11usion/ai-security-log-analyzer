package com.aisecurityloganalyzer.knowledge.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class Retrieval {
    private Retrieval() { }

    public enum Category { ACADEMIC, STANDARD, PLAYBOOK, CUSTOM }
    public enum Audience { ADMIN, ANALYST, AUTOMATION }
    public enum Purpose { MANUAL_SEARCH, ALERT_ANALYSIS }
    public enum Outcome { FOUND, NO_MATCHES, NO_ACTIVE_INDEX, SPACE_CHANGED, EMBEDDING_DISABLED, BUDGET_DENIED, DEPENDENCY_UNAVAILABLE }
    public enum JobStatus { PENDING, INDEXING, READY, FAILED }

    public record Space(UUID id, String provider, String model, String modelRevision, int dimensions,
                        String preprocessor, boolean active) { }

    public record Job(UUID id, UUID documentId, UUID versionId, UUID spaceId, JobStatus status,
                      int attempts, String failureCode, int chunkCount, int processed, OffsetDateTime updatedAt) { }

    public record Hit(String sourceId, Category category, UUID documentId, UUID versionId, int versionNumber,
                      UUID chunkId, UUID indexId, long publicationRevision, String title, String source, String license,
                      List<String> headingPath, String content, int sourceStart, int sourceEnd, double distance) { }

    public record Result(Outcome outcome, Space space, List<Hit> items) { }
}
