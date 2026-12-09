package com.aisecurityloganalyzer.analysis.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class Analysis {
    private Analysis() { }

    public enum Status { PENDING, RUNNING, SUCCEEDED, FAILED, SKIPPED }
    public enum Severity { INFO, LOW, MEDIUM, HIGH, CRITICAL }

    public record Snapshot(int version, String ruleCode, String ruleSeverity, OffsetDateTime windowStart,
                           int windowMinutes, int threshold, long hitCount, boolean sampled, List<Event> events) { }

    public record Event(String alias, UUID logId, OffsetDateTime time, Integer statusClass) { }

    public record Citation(String alias, String sourceId, UUID documentId, UUID versionId, UUID chunkId,
                           UUID indexId, long publicationRevision, int sourceStart, int sourceEnd) { }

    public record Reference(String alias, String reason) { }

    public record Output(String summary, String suspectedThreatType, Severity assessedSeverity,
                         List<Reference> evidence, List<Reference> knowledgeReferences,
                         List<String> alternativeExplanations, List<String> falsePositiveConsiderations,
                         List<String> recommendedInvestigationSteps, List<String> recommendedMitigations,
                         List<String> limitations) { }

    public record Result(String retrievalOutcome, UUID embeddingSpaceId, List<Citation> citations, Output output) { }

    public record Summary(UUID id, UUID alertId, Status status, String reasonCode, String evidenceFingerprint,
                          String modelVersion, String promptVersion, OffsetDateTime createdAt, OffsetDateTime completedAt) { }

    public record Detail(Summary summary, Snapshot evidence, Result result, List<String> unavailableKnowledgeAliases) { }

    public record Page(List<Summary> items, int page, int size, boolean hasNext) { }

    public record Work(UUID id, UUID leaseId, UUID requestedBy, long authorizationVersion, Snapshot snapshot,
                       String modelVersion, String promptVersion) { }
}
