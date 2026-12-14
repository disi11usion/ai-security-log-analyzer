package com.aisecurityloganalyzer.detection.model;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SecurityAlert(UUID id, String sourceKey, String sourceIp, String ruleCode, OffsetDateTime windowStart,
                            long hitCount,
                            @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
                            Signal signal) {
    public record Signal(UUID resultId, long windowId, int revision, String metric, int samples,
                         double mean, double deviation, double score, double threshold, String algorithm,
                         String policyVersion, DetectionRule.Definition rule) {}
}
