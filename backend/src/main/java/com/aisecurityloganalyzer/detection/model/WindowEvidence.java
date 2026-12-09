package com.aisecurityloganalyzer.detection.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record WindowEvidence(SecurityAlert alert, Statistics statistics, List<Sample> sample) {
    public record Statistics(long observedCount, OffsetDateTime firstEvent, OffsetDateTime lastEvent,
                             Map<Integer, Long> minuteCounts, Map<Integer, Long> statusCounts,
                             Map<String, Long> methodCounts) { }

    public record Sample(UUID id, OffsetDateTime time, Integer status) { }
}
