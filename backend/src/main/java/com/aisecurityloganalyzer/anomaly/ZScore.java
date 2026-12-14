package com.aisecurityloganalyzer.anomaly;

import com.aisecurityloganalyzer.anomaly.CountWindow.Metric;

import java.math.BigInteger;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;

public final class ZScore {
    public static final String ALGORITHM = "count-z-v1";

    public enum Outcome { MISSING, INCOMPLETE, INSUFFICIENT_HISTORY, ZERO_VARIANCE, NORMAL, ANOMALY }

    public record Result(String algorithm, UUID source, Metric metric, BaselinePolicy policy,
                         Instant start, Instant asOf, CountWindow current, List<CountWindow> history,
                         Double mean, Double sampleDeviation, Double delta, Double score, Outcome outcome) {
        public Result {
            history = List.copyOf(history);
        }

        public int samples() { return history.size(); }
    }

    private record Revision(Instant start, int number) {}

    private ZScore() {}

    private static TreeMap<Instant, CountWindow> visibleWindows(UUID source, BaselinePolicy policy, Instant start,
                                                               Instant asOf, Iterable<CountWindow> windows) {
        Instant since = start.minus(policy.lookbackDays(), ChronoUnit.DAYS);
        var revisions = new HashMap<Revision, CountWindow>();
        var latest = new TreeMap<Instant, CountWindow>();
        for (var w : windows) {
            if (!source.equals(w.source()) || !policy.equals(w.policy()) || w.availableAt().isAfter(asOf)
                    || w.start().isBefore(since) || w.start().isAfter(start)) continue;
            var key = new Revision(w.start(), w.revision());
            var previous = revisions.putIfAbsent(key, w);
            if (previous != null && !previous.equals(w)) {
                throw new IllegalArgumentException("Conflicting window revision");
            }
            latest.merge(w.start(), w, (a, b) -> a.revision() > b.revision() ? a : b);
        }
        return latest;
    }

    public static Result evaluate(UUID source, Metric metric, BaselinePolicy policy, Instant start,
                                  Instant asOf, Iterable<CountWindow> windows) {
        Objects.requireNonNull(source);
        Objects.requireNonNull(metric);
        Objects.requireNonNull(asOf);
        Instant end = policy.end(start);
        // Resolve revisions before filtering coverage. A correction may invalidate an older complete window.
        var latest = visibleWindows(source, policy, start, asOf, windows);
        var current = latest.remove(start);
        var history = latest.values().stream().filter(w -> w.counts() != null).toList();
        int n = history.size();
        BigInteger sum = BigInteger.ZERO;
        BigInteger squares = BigInteger.ZERO;
        for (var w : history) {
            var value = BigInteger.valueOf(w.counts().value(metric));
            sum = sum.add(value);
            squares = squares.add(value.multiply(value));
        }
        // Exact integer differences avoid cancellation even for adjacent counts above 2^53.
        var size = BigInteger.valueOf(n);
        Double mean = n == 0 ? null : sum.doubleValue() / n;
        Double deviation = n < 2 ? null : Math.sqrt(squares.multiply(size)
                .subtract(sum.multiply(sum)).doubleValue() / ((double) n * (n - 1)));
        Double delta = null;
        Double score = null;
        Outcome outcome;
        if (asOf.isBefore(end)) {
            outcome = Outcome.INCOMPLETE;
        } else if (current == null || current.coverage() == CountWindow.Coverage.MISSING) {
            outcome = Outcome.MISSING;
        } else if (current.coverage() == CountWindow.Coverage.INCOMPLETE) {
            outcome = Outcome.INCOMPLETE;
        } else {
            if (n > 0) {
                var value = BigInteger.valueOf(current.counts().value(metric));
                delta = value.multiply(size).subtract(sum).doubleValue() / n;
            }
            if (n < policy.minSamples()) {
                outcome = Outcome.INSUFFICIENT_HISTORY;
            } else if (deviation <= policy.deviationTolerance()) {
                outcome = Outcome.ZERO_VARIANCE;
            } else {
                score = delta / deviation;
                outcome = score >= policy.threshold() ? Outcome.ANOMALY : Outcome.NORMAL;
            }
        }
        return new Result(ALGORITHM, source, metric, policy, start, asOf, current, history,
                mean, deviation, delta, score, outcome);
    }
}
