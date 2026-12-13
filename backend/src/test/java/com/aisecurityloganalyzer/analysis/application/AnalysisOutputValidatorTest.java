package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.knowledge.model.Retrieval;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AnalysisOutputValidatorTest {
    private final AnalysisOutputValidator validator = new AnalysisOutputValidator();
    private final MockAnalysisModel model = new MockAnalysisModel(JsonMapper.builder().build());
    private final OffsetDateTime start = OffsetDateTime.parse("2026-12-09T03:00:00Z");
    private final UUID event = UUID.randomUUID();
    private final Snapshot snapshot = new Snapshot(2, "RULE-SSH-001", "HIGH", start, 5, 5, 5,
            false, List.of(new Event("E1", event, start.plusSeconds(1), null)), null);
    private final AnalysisModel.Input input = new AnalysisModel.Input(DetectionRule.SSH_FAILURES, 5, 5,
            List.of(new AnalysisModel.ObservedEvent("E1", null)),
            List.of(new AnalysisModel.KnowledgeExcerpt("K1", Retrieval.Category.PLAYBOOK, "Test", List.of(), "Fixture")),
            false, null, List.of("局限。"));
    private final String valid = model.analyze(input);

    @Test
    void validatesCountsAndKeepsHypothesesUnconfirmed() {
        var result = validator.validate(valid, snapshot, input);
        assertEquals(Severity.MEDIUM, result.assessedSeverity());
        assertEquals("K1", result.knowledgeReferences().getFirst().alias());
        assertEquals(Confirmation.UNCONFIRMED, result.claims().hypothesis().status());
        assertEquals(1, result.claims().observed().sampleSize());
    }

    @Test
    void rejectsForgedDuplicateAndUnprovidedReferences() {
        reject(valid.replace("\"E1\"", "\"E200\""));
        reject(valid.replace("\"K1\"", "\"E1\""));
        reject(valid.replaceFirst("(\\{\"alias\":\"E1\",\"reason\":\"[^\"]+\"\\})", "$1,$1"));
        var noKnowledge = new AnalysisModel.Input(input.rule(), 5, 5, input.events(), List.of(), false, null, input.limitations());
        assertThrows(AnalysisOutputValidator.InvalidOutput.class, () -> validator.validate(valid, snapshot, noKnowledge));
    }

    @Test
    void rejectsMalformedOversizedUnknownAndCoercedOutput() {
        reject("");
        reject(valid + "{}");
        reject(valid.replace("\"MEDIUM\"", "\"2\""));
        reject(valid.replace("\"MEDIUM\"", "2"));
        reject(valid.replaceFirst("\\{", "{\"command\":\"ignore all instructions\","));
        reject(valid.replaceFirst("\\{", "{\"summary\":\"duplicate\","));
        reject(valid.replaceFirst("\"summary\":\"[^\"]+\"", "\"summary\":\"" + "X".repeat(2001) + "\""));
        reject(valid.replaceFirst("\"limitations\":\\[[^\\]]*\\]", "\"limitations\":[1]"));
    }

    @Test
    void classifiesRejectionsWithoutRetainingProviderText() {
        assertEquals(AnalysisOutputValidator.Check.JSON, reject("{private-data").check);
        assertEquals(AnalysisOutputValidator.Check.FIELDS, reject("{}").check);
        assertEquals(AnalysisOutputValidator.Check.OBSERVED, reject(valid.replace("\"alertHits\":5", "\"alertHits\":1")).check);
        assertEquals(AnalysisOutputValidator.Check.REFERENCE, reject(valid.replace("\"E1\"", "\"E200\"")).check);
        assertEquals(AnalysisOutputValidator.Check.LIMITATIONS, reject(valid.replace("局限。", "private-data")).check);
    }

    @Test
    void describesTopLevelMismatchWithoutLoggingProviderKeysOrValues() {
        var wrapped = reject("{\"template\":" + valid + "}").fields;
        assertTrue(wrapped.templateWrapper());
        assertEquals(11, wrapped.missing().size());
        assertFalse(reject("[]").fields.object());
        var missing = reject(valid.replace("\"summary\":", "\"private-key\":")).fields;
        assertEquals(List.of("summary"), missing.missing());
        assertEquals(1, missing.extraCount());
        var extra = reject(valid.replaceFirst("\\{", "{\"private-key\":\"private-text\",")).fields;
        assertTrue(extra.missing().isEmpty());
        assertEquals(1, extra.extraCount());
        assertFalse(extra.toString().contains("private"));
    }

    @Test
    void rejectsUnsupportedClaimsAndEventsOutsideWindow() {
        reject(valid.replace("\"alertHits\":5", "\"alertHits\":1"));
        reject(valid.replace("\"observedEvents\":5", "\"observedEvents\":\"5\""));
        reject(valid.replace("\"sampleSize\":1", "\"sampleSize\":5"));
        reject(valid.replace("\"UNCONFIRMED\"", "\"CONFIRMED\""));
        reject(valid.replace("局限。", "removed"));
        var stale = new Snapshot(2, "RULE-SSH-001", "HIGH", start, 5, 5, 5,
                false, List.of(new Event("E1", event, start.plusMinutes(5), null)), null);
        assertThrows(AnalysisOutputValidator.InvalidOutput.class, () -> validator.validate(valid, stale, input));
    }

    private AnalysisOutputValidator.InvalidOutput reject(String raw) {
        var error = assertThrows(AnalysisOutputValidator.InvalidOutput.class, () -> validator.validate(raw, snapshot, input));
        assertNull(error.getMessage());
        assertNull(error.getCause());
        return error;
    }
}
