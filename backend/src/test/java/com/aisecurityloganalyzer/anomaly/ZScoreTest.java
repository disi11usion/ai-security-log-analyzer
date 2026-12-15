package com.aisecurityloganalyzer.anomaly;

import com.aisecurityloganalyzer.anomaly.CountWindow.Counts;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.aisecurityloganalyzer.anomaly.BaselinePolicy.DEFAULT;
import static com.aisecurityloganalyzer.anomaly.CountWindow.Coverage.COMPLETE;
import static com.aisecurityloganalyzer.anomaly.CountWindow.Metric.*;
import static com.aisecurityloganalyzer.anomaly.ZScore.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

class ZScoreTest {
    private static final UUID SOURCE = new UUID(1, 1);
    private static final Instant START = Instant.parse("2026-12-15T00:00:00Z");
    private static final Instant END = START.plusSeconds(300);
    private static final BaselinePolicy SMALL = new BaselinePolicy("test", 5, 1, 3, 3, 0);

    private CountWindow window(int offset, long count) {
        return window(SMALL, offset, count);
    }

    private CountWindow window(BaselinePolicy policy, int offset, long count) {
        Instant start = START.plusSeconds(offset * 300L);
        return new CountWindow(SOURCE, policy, start, 1, start.plusSeconds(300), COMPLETE,
                new Counts(count, 10 + offset % 3, 2));
    }

    private ZScore.Result score(List<CountWindow> data) {
        return ZScore.evaluate(SOURCE, SSH_FAILURES, SMALL, START, END, data);
    }

    @Test void sampleDeviationInclusiveThresholdAndIndependentMetrics() {
        var data = List.of(window(-1, 11), window(-3, 9), window(-2, 10), window(0, 13));
        var result = score(data);
        assertEquals(3, result.samples());
        assertEquals(10, result.mean());
        assertEquals(1, result.sampleDeviation());
        assertEquals(3, result.delta());
        assertEquals(3, result.score());
        assertEquals(ANOMALY, result.outcome());
        assertEquals("count-z-v1", result.algorithm());
        assertEquals("test", result.policy().version());
        assertEquals(1, ZScore.evaluate(SOURCE, HTTP_REQUESTS, SMALL, START, END, data).score());
        assertEquals(ZERO_VARIANCE, ZScore.evaluate(SOURCE, HTTP_4XX, SMALL, START, END, data).outcome());
        assertEquals(NORMAL, score(List.of(window(-3, 9), window(-2, 10), window(-1, 11), window(0, 12))).outcome());
        var drop = score(List.of(window(-3, 9), window(-2, 10), window(-1, 11), window(0, 0)));
        assertEquals(-10, drop.score());
        assertEquals(NORMAL, drop.outcome());
    }

    @Test void defaultWarmupUsesThirtyCompleteWindowsWithinSevenDays() {
        var data = new ArrayList<CountWindow>();
        data.add(window(DEFAULT, 0, 15));
        for (int i = 1; i <= 29; i++) data.add(window(DEFAULT, -i, 3 + i % 2));
        data.add(window(DEFAULT, -2017, 900));
        var cold = ZScore.evaluate(SOURCE, SSH_FAILURES, DEFAULT, START, END, data);
        assertEquals(29, cold.samples());
        assertEquals(INSUFFICIENT_HISTORY, cold.outcome());
        assertNull(cold.score());
        data.add(window(DEFAULT, -2016, 3));
        var warm = ZScore.evaluate(SOURCE, SSH_FAILURES, DEFAULT, START, END, data);
        assertEquals(30, warm.samples());
        assertEquals(3.5, warm.mean());
        assertEquals(Math.sqrt(7.5 / 29), warm.sampleDeviation(), 1e-12);
        assertEquals(ANOMALY, warm.outcome());
    }

    @Test void noHistoryAndConstantBaselineNeverEmitAScoreEvenForASpike() {
        var cold = score(List.of(window(0, 1000)));
        assertNull(cold.mean());
        assertNull(cold.sampleDeviation());
        assertNull(cold.delta());
        assertEquals(INSUFFICIENT_HISTORY, cold.outcome());
        var constant = score(List.of(window(-3, 2), window(-2, 2), window(-1, 2), window(0, 1000)));
        assertEquals(998, constant.delta());
        assertEquals(0, constant.sampleDeviation());
        assertEquals(ZERO_VARIANCE, constant.outcome());
        assertNull(constant.score());
    }

    @Test void missingOrUnclosedCurrentNeverScoresAndOnlyConfirmedZeroEntersHistory() {
        var data = new ArrayList<>(List.of(window(-1, 4), window(-2, 2)));
        var empty = CountWindow.complete(SOURCE, SMALL, START.minusSeconds(900), 1, START, List.of());
        data.add(empty);
        data.add(new CountWindow(SOURCE, SMALL, START.minusSeconds(1200), 1, START,
                CountWindow.Coverage.MISSING, null));
        data.add(new CountWindow(SOURCE, SMALL, START.minusSeconds(1500), 1, START,
                CountWindow.Coverage.INCOMPLETE, null));
        assertEquals(ZScore.Outcome.MISSING, score(data).outcome());
        data.add(new CountWindow(SOURCE, SMALL, START, 1, START, CountWindow.Coverage.INCOMPLETE, null));
        assertEquals(ZScore.Outcome.INCOMPLETE, score(data).outcome());
        data.add(new CountWindow(SOURCE, SMALL, START, 2, END, CountWindow.Coverage.MISSING, null));
        assertEquals(ZScore.Outcome.MISSING, score(data).outcome());
        data.add(CountWindow.complete(SOURCE, SMALL, START, 3, END, List.of()));
        var open = ZScore.evaluate(SOURCE, SSH_FAILURES, SMALL, START, END.minusNanos(1), data);
        assertEquals(ZScore.Outcome.INCOMPLETE, open.outcome());
        assertNull(open.score());
        var closed = score(data);
        assertEquals(3, closed.samples());
        assertEquals(2, closed.mean());
        assertEquals(-1, closed.score());
    }

    @Test void filtersForeignSourcesPoliciesAndFutureWindowsEvenDuringReplay() {
        var data = new ArrayList<>(List.of(window(-3, 1), window(-2, 2), window(-1, 3), window(0, 5)));
        var expected = score(data);
        data.add(window(DEFAULT, -1, 999));
        data.add(window(new BaselinePolicy("test", 5, 1, 3, 4, 0), -1, 888));
        data.add(new CountWindow(new UUID(2, 1), SMALL, START.minusSeconds(300), 1, END,
                COMPLETE, new Counts(999, 0, 0)));
        data.add(window(1, 1000));
        data.add(window(-1, 3));
        assertEquals(expected, score(data.reversed()));
        assertEquals(expected.history(), ZScore.evaluate(SOURCE, SSH_FAILURES, SMALL, START, END.plusSeconds(600), data).history());
        assertThrows(UnsupportedOperationException.class, () -> expected.history().clear());
        data.add(window(-1, 900));
        assertThrows(IllegalArgumentException.class, () -> score(data));
    }

    @Test void selectsLatestVisibleRevisionBeforeFilteringCoverage() {
        var data = new ArrayList<>(List.of(window(-3, 1), window(-2, 2), window(-1, 3), window(0, 5)));
        var original = score(data);
        var correction = new CountWindow(SOURCE, SMALL, START.minusSeconds(300), 2, END.plusSeconds(1),
                COMPLETE, new Counts(30, 0, 0));
        data.add(correction);
        data.add(new CountWindow(SOURCE, SMALL, START.minusSeconds(300), 3, END.plusSeconds(2),
                CountWindow.Coverage.INCOMPLETE, null));
        assertEquals(original, score(data));
        var revised = ZScore.evaluate(SOURCE, SSH_FAILURES, SMALL, START, END.plusSeconds(1), data.reversed());
        assertEquals(11, revised.mean());
        assertEquals(correction, revised.history().getLast());
        var withdrawn = ZScore.evaluate(SOURCE, SSH_FAILURES, SMALL, START, END.plusSeconds(2), data);
        assertEquals(2, withdrawn.samples());
        assertEquals(INSUFFICIENT_HISTORY, withdrawn.outcome());
        assertEquals(2, original.mean());
    }

    @Test void adjacentExtremeCountsPreserveUnitVarianceAndDelta() {
        long max = Long.MAX_VALUE;
        var result = score(List.of(window(-3, max - 4), window(-2, max - 3), window(-1, max - 2), window(0, max)));
        assertEquals(1, result.sampleDeviation());
        assertEquals(3, result.score());
        assertEquals(ANOMALY, result.outcome());
    }

    @Test void configurableToleranceAndInvalidPolicies() {
        var policy = new BaselinePolicy("quiet", 5, 7, 2, 3, 1);
        var result = ZScore.evaluate(SOURCE, SSH_FAILURES, policy, START, END,
                List.of(window(policy, -2, 0), window(policy, -1, 1), window(policy, 0, 10)));
        assertEquals(ZERO_VARIANCE, result.outcome());
        assertNull(result.score());
        assertThrows(IllegalArgumentException.class, () -> new BaselinePolicy("a", 5, 1, 1, 3, 0));
        assertThrows(IllegalArgumentException.class, () -> new BaselinePolicy("a", 5, 1, 289, 3, 0));
        assertThrows(IllegalArgumentException.class, () -> new BaselinePolicy("a", 0, 1, 2, 3, 0));
        assertThrows(IllegalArgumentException.class, () -> new BaselinePolicy("a", 5, 1, 2, Double.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> new BaselinePolicy("a", 5, 1, 2, 3, Double.POSITIVE_INFINITY));
    }
}
