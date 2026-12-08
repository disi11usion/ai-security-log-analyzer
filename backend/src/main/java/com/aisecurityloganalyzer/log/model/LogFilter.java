package com.aisecurityloganalyzer.log.model;

import java.time.OffsetDateTime;

public record LogFilter(String sourceKey, String sourceIp, String eventType, String httpMethod, Integer httpStatus,
                        String requestPath, OffsetDateTime from, OffsetDateTime to) {
}
