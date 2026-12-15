package com.aisecurityloganalyzer.detection.model;

import com.aisecurityloganalyzer.log.model.SecurityEvent;
import com.aisecurityloganalyzer.log.model.SecurityEvent.Type;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;

public enum DetectionRule {
    SSH_FAILURES("RULE-SSH-001", "SSH 登录失败", "HIGH", 5, 5, Type.AUTH_FAILURE, null),
    HTTP_REQUESTS("RULE-HTTP-001", "HTTP 请求频率", "MEDIUM", 1, 120, Type.HTTP_REQUEST, null),
    HTTP_CLIENT_ERRORS("RULE-HTTP-002", "HTTP 4xx 响应", "MEDIUM", 5, 20, Type.HTTP_REQUEST, new StatusRange(400, 499)),
    SSH_SPIKE("ANO-SSH-001", "SSH 失败量异常", "HIGH", 5, 3, Type.AUTH_FAILURE, null),
    REQUEST_SPIKE("ANO-HTTP-001", "HTTP 请求量异常", "MEDIUM", 5, 3, Type.HTTP_REQUEST, null),
    ERROR_SPIKE("ANO-HTTP-002", "HTTP 4xx 量异常", "MEDIUM", 5, 3, Type.HTTP_REQUEST, new StatusRange(400, 499));

    public static final java.util.List<DetectionRule> FIXED = java.util.List.of(SSH_FAILURES, HTTP_REQUESTS, HTTP_CLIENT_ERRORS);

    public boolean statistical() { return !FIXED.contains(this); }

    public static final String VERSION = "fixed-v1";
    private final Definition definition;
    private final Type eventType;
    private final StatusRange statusRange;

    DetectionRule(String code, String name, String severity, int windowMinutes, int threshold, Type eventType,
                  StatusRange statusRange) {
        definition = new Definition(code, name, severity, windowMinutes, threshold);
        this.eventType = eventType;
        this.statusRange = statusRange;
    }

    public Definition definition() {
        return definition;
    }

    public Type eventType() {
        return eventType;
    }

    public StatusRange statusRange() {
        return statusRange;
    }

    public boolean matches(SecurityEvent event) {
        return matches(event.type(), event.http() == null ? null : event.http().status());
    }

    public boolean matches(Type type, Integer status) {
        return type == eventType && (statusRange == null || status != null && statusRange.contains(status));
    }

    public OffsetDateTime windowStart(OffsetDateTime eventTime) {
        long secondsPerWindow = definition.windowMinutes() * 60L;
        long start = Math.floorDiv(eventTime.toEpochSecond(), secondsPerWindow) * secondsPerWindow;
        return OffsetDateTime.ofInstant(java.time.Instant.ofEpochSecond(start), ZoneOffset.UTC);
    }

    public static DetectionRule fromCode(String code) {
        return Arrays.stream(values()).filter(rule -> rule.definition.code().equals(code)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Unknown stored detection rule"));
    }

    public record Definition(String code, String name, String severity, int windowMinutes, int threshold) { }

    public record StatusRange(int from, int to) {
        boolean contains(int status) {
            return status >= from && status <= to;
        }
    }
}
