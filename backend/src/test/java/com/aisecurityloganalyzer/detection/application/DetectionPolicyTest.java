package com.aisecurityloganalyzer.detection.application;

import com.aisecurityloganalyzer.demo.repository.IngestBatchRepository.Receipt;
import com.aisecurityloganalyzer.demo.application.ImportRequest;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.UUID;

import static com.aisecurityloganalyzer.detection.application.DetectionPolicy.*;
import static com.aisecurityloganalyzer.detection.application.DetectionPolicy.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

class DetectionPolicyTest {
    @Test void distinguishTimeoutsAndCancellation() {
        assertEquals(DetectionQueue.Reason.LOCK_TIMEOUT,
                DetectionQueue.reason(new RuntimeException(new java.sql.SQLException("lock", "55P03"))));
        assertEquals(DetectionQueue.Reason.STATEMENT_TIMEOUT,
                DetectionQueue.reason(new java.sql.SQLException("timeout", "57014")));
        assertEquals(DetectionQueue.Reason.DETECTION_ERROR,
                DetectionQueue.reason(new java.sql.SQLException("constraint", "23505")));
        assertEquals(DetectionQueue.Reason.SHUTDOWN_CANCELLED, DetectionQueue.reason(new DetectionQueue.Cancelled()));
    }

    @Test void digestAndScope() {
        var key = UUID.randomUUID().toString();
        var request = ImportRequest.of("ssh-text", key, 2026, "UTC", "abc");
        assertEquals(request, ImportRequest.of("ssh-text", key.toUpperCase(), 2026, "UTC", "abc"));
        assertNotEquals(request.digest(), ImportRequest.of("ssh-text", key, 2026, "UT", "Cabc").digest());
        assertNotEquals(request.digest(), ImportRequest.of("ssh-text", key, 2025, "UTC", "abc").digest());
        assertThrows(ResponseStatusException.class, () -> ImportRequest.of("ssh-text", "1-2-3-4-5", ""));
        assertThrows(ResponseStatusException.class, () -> ImportRequest.of("ssh-text", "", ""));
        assertThrows(IllegalArgumentException.class, () -> new Receipt(null, 3,2,1,1,"PENDING",null,null,null,null,null,null,false));
    }

    @Test void fixedBoundaries() {
        var t = OffsetDateTime.parse("2026-01-01T00:00:00Z");
        assertEquals(COUNTED, classify(t.minusDays(1), t, null));
        assertEquals(COUNTED, classify(t.minusMinutes(5), t, t));
        assertEquals(TOO_LATE, classify(t.minusMinutes(5).minusSeconds(1), t, t));
        assertEquals(COUNTED, classify(t.plusMinutes(5), t, null));
        assertEquals(FUTURE_EVENT_TIME, classify(t.plusMinutes(5).plusSeconds(1), t, null));
        assertEquals(t, advance(advance(null,t,t),t.minusDays(1),t));
    }

    @Test void retryBudget() {
        assertEquals(new Failure("PENDING",1), failure(1));
        assertEquals(new Failure("PENDING",4), failure(2));
        assertEquals(new Failure("FAILED",0), failure(3));
        assertThrows(IllegalArgumentException.class, () -> failure(4));
    }

    @Test void skewedHostCannotShortenAnotherHostsLatenessAllowance() {
        var received = OffsetDateTime.parse("2026-01-01T00:00:00Z");
        var slightlyAhead = received.plusSeconds(299);
        assertEquals(COUNTED,classify(slightlyAhead,received,null));
        var capped = advance(null, slightlyAhead, received);
        assertEquals(received, capped);
        var secondHost = received.minusSeconds(2);
        assertEquals(TOO_LATE,classify(secondHost,received,slightlyAhead));
        assertEquals(COUNTED,classify(secondHost,received,capped));
    }

    @Test void capEachEventBeforeTakingTheMaximum() {
        var t = OffsetDateTime.parse("2026-01-01T00:00:00Z");
        var ahead = t.plusMinutes(5);
        var normal = t.plusSeconds(2);
        var laterReceipt = t.plusMinutes(6);
        assertEquals(t, advance(null, ahead, t));
        assertEquals(normal, advance(advance(null, ahead, t), normal, laterReceipt));
        assertEquals(normal, advance(advance(null, normal, laterReceipt), ahead, t));
        assertEquals(normal, advance(normal, ahead, t));
    }
}
