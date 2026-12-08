package com.aisecurityloganalyzer.detection.model;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SecurityAlert(UUID id, String sourceKey, String sourceIp, String ruleCode, OffsetDateTime windowStart,
                            long hitCount) { }
