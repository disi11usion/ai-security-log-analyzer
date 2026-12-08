package com.aisecurityloganalyzer.demo;

import java.time.OffsetDateTime;
import java.util.UUID;

record SshAlert(UUID id, String sourceKey, String sourceIp, String ruleCode, OffsetDateTime windowStart, long hitCount) {
}
