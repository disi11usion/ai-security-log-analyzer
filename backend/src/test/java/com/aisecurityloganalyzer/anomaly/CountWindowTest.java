package com.aisecurityloganalyzer.anomaly;

import com.aisecurityloganalyzer.anomaly.CountWindow.CountedEvent;
import com.aisecurityloganalyzer.anomaly.CountWindow.Counts;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.aisecurityloganalyzer.anomaly.BaselinePolicy.DEFAULT;
import static com.aisecurityloganalyzer.anomaly.CountWindow.Coverage.*;
import static com.aisecurityloganalyzer.log.model.SecurityEvent.Type.*;
import static org.junit.jupiter.api.Assertions.*;

class CountWindowTest {
    private static final UUID SOURCE = new UUID(1, 1);
    private static final Instant START = Instant.parse("2026-12-15T00:00:00Z");
    private static final Instant END = START.plusSeconds(300);

    private CountedEvent http(int id, int status) {
        return new CountedEvent(SOURCE, new UUID(0, id), START, END, HTTP_REQUEST, status);
    }

    @Test void countsBySourceAndHalfOpenUtcWindowWithDeduplicatedEventIds() {
        var first = http(1, 400);
        var events = List.of(first, first, http(2, 399), http(3, 499), http(4, 500),
                new CountedEvent(SOURCE, new UUID(0, 5), END.minusNanos(1), END, AUTH_FAILURE, null),
                new CountedEvent(SOURCE, new UUID(0, 6), START, END, AUTH_SUCCESS, null),
                new CountedEvent(SOURCE, new UUID(0, 7), END, END, AUTH_FAILURE, null),
                new CountedEvent(SOURCE, new UUID(0, 8), START.minusNanos(1), END, AUTH_FAILURE, null),
                new CountedEvent(SOURCE, new UUID(0, 9), START, END.plusNanos(1), AUTH_FAILURE, null),
                new CountedEvent(new UUID(1, 2), first.id(), START, END, HTTP_REQUEST, 403));
        var original = CountWindow.complete(SOURCE, DEFAULT, START, 1, END, events);
        assertEquals(COMPLETE, original.coverage());
        assertEquals(new Counts(1, 4, 2), original.counts());
        assertEquals(new Counts(2, 4, 2),
                CountWindow.complete(SOURCE, DEFAULT, START, 2, END.plusSeconds(1), events).counts());
        assertEquals(START, DEFAULT.windowStart(END.minusNanos(1)));
        assertEquals(END, DEFAULT.windowStart(END));
        assertEquals(Instant.ofEpochSecond(-300), DEFAULT.windowStart(Instant.EPOCH.minusNanos(1)));
    }

    @Test void onlyClosedConfirmedEmptyWindowsAreCompleteZero() {
        var empty = CountWindow.complete(SOURCE, DEFAULT, START, 1, END, List.of());
        assertEquals(COMPLETE_ZERO, empty.coverage());
        assertEquals(new Counts(0, 0, 0), empty.counts());
        var success = new CountedEvent(SOURCE, new UUID(0, 1), START, END, AUTH_SUCCESS, null);
        var quiet = CountWindow.complete(SOURCE, DEFAULT, START, 1, END, List.of(success));
        assertEquals(COMPLETE, quiet.coverage());
        assertEquals(empty.counts(), quiet.counts());
        assertThrows(IllegalArgumentException.class, () -> CountWindow.complete(SOURCE, DEFAULT, START, 1,
                END.minusNanos(1), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new CountWindow(SOURCE, DEFAULT, START, 1,
                END, INCOMPLETE, empty.counts()));
        assertThrows(IllegalArgumentException.class, () -> new CountWindow(SOURCE, DEFAULT, START, 1,
                END, COMPLETE_ZERO, new Counts(0, 1, 0)));
    }

    @Test void failsClosedOnConflictsAndMalformedInputs() {
        assertThrows(IllegalArgumentException.class, () -> CountWindow.complete(SOURCE, DEFAULT, START, 1,
                END, List.of(http(1, 200), http(1, 401))));
        assertThrows(IllegalArgumentException.class, () -> http(1, 600));
        assertThrows(IllegalArgumentException.class, () -> http(1, 99));
        assertThrows(IllegalArgumentException.class, () -> new CountedEvent(SOURCE, SOURCE, START, END, HTTP_REQUEST, null));
        assertThrows(IllegalArgumentException.class, () -> new CountedEvent(SOURCE, SOURCE, START, END, AUTH_SUCCESS, 200));
        assertThrows(IllegalArgumentException.class, () -> new Counts(-1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Counts(0, 3, 4));
        assertThrows(IllegalArgumentException.class, () -> new CountWindow(SOURCE, DEFAULT,
                START.plusNanos(1), 1, END, MISSING, null));
        assertThrows(IllegalArgumentException.class, () -> new CountWindow(SOURCE, DEFAULT,
                START, 0, END, COMPLETE, null));
    }
}
