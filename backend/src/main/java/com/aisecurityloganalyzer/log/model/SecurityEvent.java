package com.aisecurityloganalyzer.log.model;

import java.time.OffsetDateTime;

public record SecurityEvent(String externalEventId, OffsetDateTime eventTime, String sourceIp, Type type,
                            HttpRequest http) {

    public SecurityEvent(String externalEventId, OffsetDateTime eventTime, String sourceIp, Type type) {
        this(externalEventId, eventTime, sourceIp, type, null);
    }

    public enum Type {
        AUTH_FAILURE, AUTH_SUCCESS, HTTP_REQUEST
    }

    public record HttpRequest(String method, String path, int status) { }
}
