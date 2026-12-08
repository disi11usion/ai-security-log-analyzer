package com.aisecurityloganalyzer.demo;

import java.time.OffsetDateTime;

record SshEvent(String externalEventId, OffsetDateTime eventTime, String sourceIp, Type type) {
    enum Type {
        AUTH_FAILURE, AUTH_SUCCESS
    }
}
