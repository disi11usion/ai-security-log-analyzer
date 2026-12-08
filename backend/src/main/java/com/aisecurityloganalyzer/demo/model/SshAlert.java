package com.aisecurityloganalyzer.demo.model;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SshAlert(UUID id, String sourceKey, String sourceIp, String ruleCode, OffsetDateTime windowStart, long hitCount) {
}
