package com.aisecurityloganalyzer.anomaly;

import com.aisecurityloganalyzer.anomaly.CountWindow.CountedEvent;
import com.aisecurityloganalyzer.anomaly.CountWindow.Metric;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;

import static com.aisecurityloganalyzer.anomaly.BaselinePolicy.DEFAULT;
import static com.aisecurityloganalyzer.anomaly.ZScore.Outcome.*;
import static com.aisecurityloganalyzer.log.model.SecurityEvent.Type.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class AnomalyReplayTest {
    @Test void replaySyntheticWindows() {
        UUID source = new UUID(0, 1);
        Instant target = Instant.parse("2026-12-15T00:00:00Z");
        var windows = new ArrayList<CountWindow>();
        for (int i = 0; i <= 30; i++) {
            var start = target.minusSeconds((30 - i) * 300L);
            var end = start.plusSeconds(300);
            var events = new ArrayList<CountedEvent>();
            int ssh = i == 30 ? 8 : 2 + i % 3;
            int requests = 20 + i % 3;
            for (int j = 0; j < requests + ssh; j++) {
                var id = new UUID(i, j);
                events.add(j < requests
                        ? new CountedEvent(source, id, start, end, HTTP_REQUEST, j == 0 ? 404 : 200)
                        : new CountedEvent(source, id, start, end, AUTH_FAILURE, null));
            }
            windows.add(CountWindow.complete(source, DEFAULT, start, 1, end, events));
        }
        for (var metric : Metric.values()) {
            var r = ZScore.evaluate(source, metric, DEFAULT, target, target.plusSeconds(300), windows);
            assertEquals(30, r.samples());
            var expected = switch (metric) {
                case SSH_FAILURES -> ANOMALY;
                case HTTP_REQUESTS -> NORMAL;
                case HTTP_4XX -> ZERO_VARIANCE;
            };
            assertEquals(expected, r.outcome());
            System.out.printf(Locale.ROOT, "%s n=%d observed=%d mean=%.3f sd=%.3f z=%s %s%n",
                    metric, r.samples(), r.current().counts().value(metric), r.mean(), r.sampleDeviation(),
                    r.score() == null ? "N/A" : String.format(Locale.ROOT, "%.3f", r.score()), r.outcome());
        }
    }
}
