package com.aisecurityloganalyzer.demo.model;

import java.time.OffsetDateTime;

public record SshEvent(String externalEventId, OffsetDateTime eventTime, String sourceIp, Type type) {
    public enum Type {
        AUTH_FAILURE, AUTH_SUCCESS
    }
}
