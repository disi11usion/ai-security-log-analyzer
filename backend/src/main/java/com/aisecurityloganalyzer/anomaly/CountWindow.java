package com.aisecurityloganalyzer.anomaly;

import com.aisecurityloganalyzer.log.model.SecurityEvent.Type;

import java.time.Instant;
import java.util.HashMap;
import java.util.Objects;
import java.util.UUID;

/** One immutable source revision. Coverage is supplied by the caller, never inferred from traffic. */
public record CountWindow(UUID source, BaselinePolicy policy, Instant start, int revision, Instant availableAt,
                          Coverage coverage, Counts counts) {
    public enum Coverage { COMPLETE, COMPLETE_ZERO, INCOMPLETE, MISSING }
    public enum Metric { SSH_FAILURES, HTTP_REQUESTS, HTTP_4XX }

    public record Counts(long sshFailures, long httpRequests, long http4xx) {
        public Counts {
            if (sshFailures < 0 || httpRequests < 0 || http4xx < 0 || http4xx > httpRequests) {
                throw new IllegalArgumentException("Invalid event counts");
            }
        }

        public long value(Metric metric) {
            return switch (metric) {
                case SSH_FAILURES -> sshFailures;
                case HTTP_REQUESTS -> httpRequests;
                case HTTP_4XX -> http4xx;
            };
        }
    }

    /** Projection of a COUNTED event. No log text, IP address, or request path is needed. */
    public record CountedEvent(UUID source, UUID id, Instant time, Instant countedAt, Type type, Integer status) {
        public CountedEvent {
            Objects.requireNonNull(source);
            Objects.requireNonNull(id);
            Objects.requireNonNull(time);
            Objects.requireNonNull(countedAt);
            Objects.requireNonNull(type);
            if (type == Type.HTTP_REQUEST ? status == null || status < 100 || status > 599 : status != null) {
                throw new IllegalArgumentException("Status does not match event type");
            }
        }
    }

    public CountWindow {
        Objects.requireNonNull(source);
        Objects.requireNonNull(availableAt);
        Objects.requireNonNull(coverage);
        Instant end = policy.end(start);
        boolean complete = coverage == Coverage.COMPLETE || coverage == Coverage.COMPLETE_ZERO;
        if (revision < 1 || complete != (counts != null) || complete && availableAt.isBefore(end)
                || coverage == Coverage.COMPLETE_ZERO && (counts.sshFailures != 0 || counts.httpRequests != 0)) {
            throw new IllegalArgumentException("Inconsistent window revision");
        }
    }

    /** Only for a window with confirmed complete coverage and a closed watermark. */
    public static CountWindow complete(UUID source, BaselinePolicy policy, Instant start, int revision,
                                       Instant availableAt, Iterable<CountedEvent> events) {
        Instant end = policy.end(start);
        var seen = new HashMap<UUID, CountedEvent>();
        long ssh = 0, http = 0, errors = 0;
        for (var event : events) {
            if (!event.source.equals(source) || event.time.isBefore(start) || !event.time.isBefore(end)
                    || event.countedAt.isAfter(availableAt)) continue;
            var previous = seen.putIfAbsent(event.id, event);
            if (previous != null) {
                if (!previous.equals(event)) throw new IllegalArgumentException("Conflicting event identity");
                continue;
            }
            switch (event.type) {
                case AUTH_FAILURE -> ssh++;
                case HTTP_REQUEST -> {
                    http++;
                    if (event.status >= 400 && event.status <= 499) errors++;
                }
                case AUTH_SUCCESS -> { }
            }
        }
        return new CountWindow(source, policy, start, revision, availableAt,
                seen.isEmpty() ? Coverage.COMPLETE_ZERO : Coverage.COMPLETE, new Counts(ssh, http, errors));
    }
}
