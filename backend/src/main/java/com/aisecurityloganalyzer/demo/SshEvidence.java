package com.aisecurityloganalyzer.demo;

import java.time.OffsetDateTime;
import java.util.UUID;

record SshEvidence(UUID id, String externalEventId, OffsetDateTime eventTime) {
}
