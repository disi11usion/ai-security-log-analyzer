package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ModelAssessmentTest {
    private static final String VALID = """
            {"summary":"多次失败","suspectedThreatType":"登录异常","assessedSeverity":"LOW","evidenceAlias":"E2",
             "evidenceReason":"一次失败","alternativeExplanation":"可能是维护","falsePositiveConsideration":"核实计划",
             "investigationStep":"复核会话","mitigation":"建议人工审查","hypothesis":"原因待确认"}
            """;
    private final JsonMapper json = new JsonMapper();
    private final com.aisecurityloganalyzer.analysis.model.Analysis.Snapshot snapshot = CloudflareChatProbe.snapshot();
    private final AnalysisModel.Input input = CloudflareChatProbe.context(snapshot);

    @Test
    void assemblesOnlyVerifiedFactsAndReferences() {
        var assessment = ModelAssessmentValidator.validate(VALID, input);
        var output = AnalysisAssembler.assemble(assessment, snapshot, input);
        var actual = new AnalysisOutputValidator().validate(json.writeValueAsString(output), snapshot, input);
        assertEquals(11, json.valueToTree(actual).size());
        assertEquals(input.limitations(), actual.limitations());
        assertEquals(2, actual.limitations().size());
        assertEquals(new com.aisecurityloganalyzer.analysis.model.Analysis.ObservedFacts(5,5,5,5,"WINDOW"), actual.claims().observed());
        assertEquals(List.of("E2"), actual.claims().hypothesis().logAliases());
        assertTrue(actual.claims().hypothesis().knowledgeAliases().isEmpty());
        assertTrue(actual.knowledgeReferences().isEmpty());
        assertEquals("UNCONFIRMED", actual.claims().hypothesis().status().name());
        assertEquals(List.of(assessment.mitigation()), actual.recommendedMitigations());
        var inconsistent = new AnalysisModel.Input(input.rule(), 6,5,input.events(),List.of(),false,null,input.limitations());
        assertEquals("ASSEMBLY_FAILED", assertThrows(CloudflareChatProbe.Rejected.class,
                () -> AnalysisAssembler.assemble(assessment, snapshot, inconsistent)).code);
    }

    @Test
    void rejectsFaultyModelData() {
        reject(VALID.replace("\"summary\":\"多次失败\",",""), "INVALID_FIELDS");
        reject(VALID.replace("\"summary\"", "\"knowledgeReferences\""), "INVALID_FIELDS");
        reject(VALID.replace("{","{\"claims\":{},"), "INVALID_FIELDS");
        reject("[]", "INVALID_FIELDS");
        reject("{", "INVALID_JSON");
        reject(VALID+"{}", "INVALID_JSON");
        reject(VALID.replace("{","{\"summary\":\"x\","), "INVALID_JSON");
        reject(VALID.replace("LOW","low"), "INVALID_SEVERITY");
        reject(VALID.replace("E2","K1"), "INVALID_REFERENCE");
        for (String text : List.of("null","[]","23","true","\" \"","\""+"a".repeat(501)+"\"")) {
            reject(VALID.replace("\"一次失败\"", text), "INVALID_SHAPE");
        }
        var wrapped = reject("{\"template\":"+VALID+"}", "INVALID_FIELDS");
        assertTrue(wrapped.templateWrapper);
        assertEquals(10, wrapped.missing.size());
        assertEquals(1, wrapped.extraCount);
    }

    private CloudflareChatProbe.Rejected reject(String content, String code) {
        var error = assertThrows(CloudflareChatProbe.Rejected.class, () -> ModelAssessmentValidator.validate(content, input));
        assertEquals(code, error.code);
        assertNull(error.getCause());
        return error;
    }

    @Test
    void measuresFinalRequestAndChecksExampleAgainstContract() {
        CloudflareChatProbe.run(Scenario.ANALYSIS, bytes -> {
            Scenario.ANALYSIS.checkSize(bytes.length);
            var request = json.readTree(bytes);
            var system = request.at("/messages/0/content").asString();
            String example = system.substring(system.indexOf('{')).strip();
            ModelAssessmentValidator.validate(example, input);
            System.out.printf("v3 requestBytes=%d exampleBytes=%d%n", bytes.length,
                    example.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
            return json.writeValueAsBytes(Map.of("model",Scenario.GLM, "choices", List.of(
                    Map.of("finish_reason","stop","message",Map.of("role","assistant","content",VALID)))));
        });
    }
}
