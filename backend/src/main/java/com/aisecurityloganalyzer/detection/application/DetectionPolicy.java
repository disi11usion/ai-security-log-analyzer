package com.aisecurityloganalyzer.detection.application;

import java.time.OffsetDateTime;

final class DetectionPolicy {
    enum Outcome { COUNTED, TOO_LATE, FUTURE_EVENT_TIME }

    static Outcome classify(OffsetDateTime event, OffsetDateTime received, OffsetDateTime previous) {
        if (event.isAfter(received.plusMinutes(5))) return Outcome.FUTURE_EVENT_TIME;
        if (previous != null && event.isBefore(previous.minusMinutes(5))) return Outcome.TOO_LATE;
        return Outcome.COUNTED;
    }

    static OffsetDateTime advance(OffsetDateTime previous, OffsetDateTime counted, OffsetDateTime received) {
        // Clock skew must not shorten the next batch's lateness allowance.
        var candidate = counted.isAfter(received) ? received : counted;
        return previous == null || candidate.isAfter(previous) ? candidate : previous;
    }

    record Failure(String status, int delaySeconds) {}
    static Failure failure(int attempt) {
        return switch (attempt) {
            case 1 -> new Failure("PENDING", 1);
            case 2 -> new Failure("PENDING", 4);
            case 3 -> new Failure("FAILED", 0);
            default -> throw new IllegalArgumentException();
        };
    }
}
