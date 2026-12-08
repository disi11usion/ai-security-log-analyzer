package com.aisecurityloganalyzer.demo.model;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SshEvidence(UUID id, String externalEventId, OffsetDateTime eventTime) {
}
