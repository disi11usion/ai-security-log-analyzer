package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Severity;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.knowledge.model.Retrieval;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AnalysisOutputValidatorTest {
    private final AnalysisOutputValidator validator = new AnalysisOutputValidator();
    private final MockAnalysisModel model = new MockAnalysisModel(JsonMapper.builder().build());
    private final String valid = model.analyze(new AnalysisModel.Input(DetectionRule.SSH_FAILURES, 5, 5,
            List.of(new AnalysisModel.ObservedEvent("E1", null)),
            List.of(new AnalysisModel.KnowledgeHint("K1", Retrieval.Category.PLAYBOOK)), false));

    @Test
    void validatesMockOutputAndDistinguishesNoKnowledge() {
        var result = validator.validate(valid, Set.of("E1"), Set.of("K1"));
        assertEquals(Severity.MEDIUM, result.assessedSeverity());
        assertEquals("K1", result.knowledgeReferences().getFirst().alias());
        String noKnowledge = model.analyze(new AnalysisModel.Input(DetectionRule.HTTP_CLIENT_ERRORS, 20, 5,
                List.of(new AnalysisModel.ObservedEvent("E1", 4)), List.of(), false));
        var fallback = validator.validate(noKnowledge, Set.of("E1"), Set.of());
        assertTrue(fallback.knowledgeReferences().isEmpty());
        assertTrue(fallback.limitations().stream().anyMatch(line -> line.contains("仅使用告警证据")));
    }

    @Test
    void rejectsForgedDuplicateAndCrossTypeReferences() {
        reject(valid.replace("\"E1\"", "\"E200\""));
        reject(valid.replace("\"K1\"", "\"E1\""));
        reject(valid.replaceFirst("(\\{\"alias\":\"E1\",\"reason\":\"[^\"]+\"\\})", "$1,$1"));
        assertThrows(AnalysisOutputValidator.InvalidOutput.class,
                () -> validator.validate(valid, Set.of("E1"), Set.of()));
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

    private void reject(String raw) {
        assertThrows(AnalysisOutputValidator.InvalidOutput.class,
                () -> validator.validate(raw, Set.of("E1"), Set.of("K1")));
    }
}
