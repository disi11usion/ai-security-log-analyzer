package com.aisecurityloganalyzer.analysis.model;

import com.aisecurityloganalyzer.detection.model.SecurityAlert.Signal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Analysis {
    private Analysis() { }

    public enum Status { PENDING, RUNNING, SUCCEEDED, FAILED, SKIPPED }
    public enum Severity { INFO, LOW, MEDIUM, HIGH, CRITICAL }

    public record Snapshot(int version, String ruleCode, String ruleSeverity, OffsetDateTime windowStart,
                           int windowMinutes, int threshold, long hitCount, boolean sampled, List<Event> events, Statistics statistics,
                           @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
                           Signal signal) {
        public Snapshot(int version, String ruleCode, String ruleSeverity, OffsetDateTime windowStart,
                        int windowMinutes, int threshold, long hitCount, boolean sampled, List<Event> events,
                        Statistics statistics) {
            this(version,ruleCode,ruleSeverity,windowStart,windowMinutes,threshold,hitCount,sampled,events,statistics,null);
        }
    }

    public record Statistics(String samplingStrategy, int samplingVersion, long observedCount, long omittedCount,
                             OffsetDateTime firstEvent, OffsetDateTime lastEvent, Map<Integer, Long> minuteCounts,
                             Map<Integer, Long> statusCounts, Map<Integer, Long> statusClasses, Map<String, Long> methodCounts) { }

    public record Event(String alias, UUID logId, OffsetDateTime time, Integer statusClass) { }

    public record Citation(String alias, String sourceId, UUID documentId, UUID versionId, UUID chunkId,
                           UUID indexId, long publicationRevision, int sourceStart, int sourceEnd) { }

    public record Reference(String alias, String reason) { }

    public record Output(String summary, String suspectedThreatType, Severity assessedSeverity,
                         List<Reference> evidence, List<Reference> knowledgeReferences,
                         List<String> alternativeExplanations, List<String> falsePositiveConsiderations,
                         List<String> recommendedInvestigationSteps, List<String> recommendedMitigations,
                         List<String> limitations, Claims claims) { }

    public enum Confirmation { UNCONFIRMED }
    public record ObservedFacts(long alertHits, long observedEvents, int sampleSize, int windowMinutes, String evidenceAlias) { }
    public record Hypothesis(String description, Confirmation status, List<String> logAliases, List<String> knowledgeAliases) { }
    public record Claims(ObservedFacts observed, Hypothesis hypothesis) { }

    public record Result(String retrievalOutcome, UUID embeddingSpaceId, List<Citation> citations, Output output,
                         List<ContextCitation> context, List<String> contextLimitations) { }

    public record ContextCitation(Citation citation, int originalEnd, boolean truncated) { }

    public record Summary(UUID id, UUID alertId, Status status, String reasonCode, String evidenceFingerprint,
                          String modelVersion, String promptVersion, OffsetDateTime createdAt, OffsetDateTime completedAt,
                          String triggerKind, Long policyVersion, UUID parentId, UUID groupId, int memberCount) { }

    public record Usage(String purpose, String state, Long inputTokens, Long outputTokens) { }

    public record Detail(Summary summary, Snapshot evidence, Result result, List<String> unavailableKnowledgeAliases,
                         List<Usage> usage) { }

    public record Decision(String state, String reason, long policyVersion, UUID analysisId, OffsetDateTime availableAt) { }
    public record Page(List<Summary> items, int page, int size, boolean hasNext, Decision automation) { }

    public record Work(UUID id, UUID leaseId, UUID requestedBy, long authorizationVersion, Snapshot snapshot,
                       String modelVersion, String promptVersion, Long policyVersion, long waitMs, int attempt) {
        public boolean automatic() { return policyVersion != null; }
    }
}
