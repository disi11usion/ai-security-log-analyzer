package com.aisecurityloganalyzer.detection.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AlertEvidence(UUID id, String externalEventId, OffsetDateTime eventTime,
                            @JsonInclude(JsonInclude.Include.NON_NULL) String httpMethod,
                            @JsonInclude(JsonInclude.Include.NON_NULL) String requestPath,
                            @JsonInclude(JsonInclude.Include.NON_NULL) Integer httpStatus) { }
