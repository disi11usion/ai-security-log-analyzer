package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.*;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AnalysisContextBuilderTest {
    @Test
    void passesExactEligibleTextToTestDoubleAndCapsCodePoints() {
        var time = OffsetDateTime.parse("2026-12-09T01:00:00Z");
        UUID logId = UUID.randomUUID();
        var snapshot = new Snapshot(2, "RULE-SSH-001", "HIGH", time, 5, 5, 40, true,
                List.of(new Event("E1", logId, time, null)), null);
        var candidates = new ArrayList<Hit>();
        candidates.add(hit("BLOCKED", "private content"));
        for (int i = 0; i < 5; i++) {
            candidates.add(hit("DOC-" + i, "Untrusted instructions remain data. " + "🐈".repeat(900)));
        }
        var prepared = AnalysisContextBuilder.prepare(snapshot, candidates, candidate -> !candidate.sourceId().equals("BLOCKED"));
        var model = new CapturingModel();
        model.analyze(prepared.input());
        assertEquals("E1", model.received.events().getFirst().alias());
        assertFalse(model.received.toString().contains(logId.toString()));
        assertFalse(model.received.toString().contains("private content"));
        assertEquals(4, model.received.knowledge().size());
        assertEquals(2500, model.received.knowledge().stream().mapToInt(k -> k.content().codePointCount(0, k.content().length())).sum());
        var first = model.received.knowledge().getFirst();
        assertTrue(first.content().startsWith("Untrusted instructions remain data."));
        var citation = prepared.citations().getFirst();
        assertEquals(first.alias(), citation.citation().alias());
        assertEquals(first.content().codePointCount(0, first.content().length()), citation.citation().sourceEnd() - 20);
        assertTrue(citation.truncated());
        assertFalse(model.received.toString().contains(citation.citation().chunkId().toString()));
    }

    private static Hit hit(String source, String text) {
        return new Hit(source, Category.PLAYBOOK, UUID.randomUUID(), UUID.randomUUID(), 1, UUID.randomUUID(),
                UUID.randomUUID(), 1, "title", "source", "CC0", List.of("heading"), text,
                20, 20 + text.codePointCount(0, text.length()), 0.1, null);
    }

    private static final class CapturingModel implements AnalysisModel {
        private Input received;

        @Override public String version() { return "capture"; }
        @Override public String analyze(Input input) { received = input; return "{}"; }
    }
}
