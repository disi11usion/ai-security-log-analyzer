package com.aisecurityloganalyzer.anomaly;

import java.time.Instant;
import java.util.Objects;

public record BaselinePolicy(String version, int windowMinutes, int lookbackDays, int minSamples,
                             double threshold, double deviationTolerance) {
    public static final BaselinePolicy DEFAULT = new BaselinePolicy("counts-v1", 5, 7, 30, 3, 1e-9);

    public BaselinePolicy {
        if (version == null || version.isBlank() || windowMinutes <= 0 || 1440 % windowMinutes != 0
                || lookbackDays <= 0 || minSamples < 2 || minSamples > lookbackDays * 1440L / windowMinutes
                || !Double.isFinite(threshold) || threshold <= 0
                || !Double.isFinite(deviationTolerance) || deviationTolerance < 0) {
            throw new IllegalArgumentException("Invalid count baseline policy");
        }
    }

    public Instant windowStart(Instant time) {
        long seconds = windowMinutes * 60L;
        return Instant.ofEpochSecond(Math.floorDiv(time.getEpochSecond(), seconds) * seconds);
    }

    Instant end(Instant start) {
        if (!windowStart(Objects.requireNonNull(start)).equals(start)) {
            throw new IllegalArgumentException("Window must start on a UTC boundary");
        }
        return start.plusSeconds(windowMinutes * 60L);
    }
}
