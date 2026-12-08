package com.aisecurityloganalyzer.log.model;

import java.time.OffsetDateTime;

public record LogFilter(String sourceKey, String sourceIp, String eventType, OffsetDateTime from, OffsetDateTime to) {
}
