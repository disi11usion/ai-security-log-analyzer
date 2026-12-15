package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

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
    void webPromptOmitsDocumentMetadataAndRejectsUntrustedEventFields() {
        var excerpt = new AnalysisModel.KnowledgeExcerpt("K1",
                com.aisecurityloganalyzer.knowledge.model.Retrieval.Category.STANDARD,
                "private-title",List.of("private-heading"),"Review sign-in patterns");
        var context = new AnalysisModel.Input(input.rule(),5,5,input.events(),List.of(excerpt),false,null,input.limitations());
        String payload = CloudAnalysis.prompt(context).getUserMessage().getText();
        assertFalse(payload.contains("private-"));
        assertFalse(payload.contains("logId"));
        assertTrue(payload.contains("Review sign-in patterns"));
        var invalid = new AnalysisModel.Input(input.rule(),5,5,List.of(new AnalysisModel.ObservedEvent(
                "private-address",null)),List.of(),false,null,input.limitations());
        assertThrows(com.aisecurityloganalyzer.evaluation.cloudflare.WebCloud.Denied.class, () -> CloudAnalysis.prompt(invalid));
        assertThrows(AnalysisOutputValidator.InvalidOutput.class, () -> CloudAnalysis.assemble(VALID,snapshot,context));
        assertThrows(AnalysisOutputValidator.InvalidOutput.class, () -> CloudAnalysis.assemble(VALID.replace("E2","E99"),snapshot,input));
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

    @Test
    void allSshCasesKeepTheSamePromptAndBindReplayToTheirOwnWindow() {
        var reference = GlmAnalysisPrompt.build(input).getSystemMessage().getText();
        var sizes = Map.of(Scenario.ANALYSIS, 1458, Scenario.SSH_C2, 1575, Scenario.SSH_C3, 1575,
                Scenario.SSH_C4, 1459, Scenario.SSH_C5, 1466, Scenario.SSH_C6, 1511);
        var versions = new java.util.HashSet<String>();
        for (var trial : Scenario.values()) {
            if (trial.window == null) continue;
            assertTrue(versions.add(trial.prompt));
            assertSame(trial, Scenario.forAnalysisVersion(trial.prompt));
            var source = CloudflareChatProbe.snapshot(trial);
            var context = CloudflareChatProbe.context(source);
            var assessment = ModelAssessmentValidator.validate(VALID, context);
            var output = AnalysisAssembler.assemble(assessment, source, context);
            var facts = output.claims().observed();
            assertEquals(trial.window.observed(), facts.observedEvents());
            assertEquals(trial.window.minutes(), facts.windowMinutes());
            assertEquals(trial.window.samples(), facts.sampleSize());
            assertEquals(trial == Scenario.SSH_C4, source.sampled());
            assertEquals(source.sampled() ? 3 : 2, output.limitations().size());
            CloudflareChatProbe.run(trial, body -> {
                trial.checkSize(body.length);
                var request = json.readTree(body);
                assertEquals(2, request.path("messages").size());
                assertEquals(reference, request.at("/messages/0/content").asString());
                var evidence = json.readTree(request.at("/messages/1/content").asString());
                var aliases = IntStream.rangeClosed(1, trial.window.samples()).mapToObj(i -> "E" + i).toList();
                assertEquals(json.valueToTree(Map.of("ruleCode", input.rule().definition().code(),
                        "windowMinutes", trial.window.minutes(), "observedEvents", trial.window.observed(),
                        "events", aliases)), evidence);
                assertEquals(640, request.path("max_completion_tokens").asInt());
                assertEquals(sizes.get(trial), body.length);
                return reply(VALID);
            });
        }
        assertEquals(6, versions.size());
        assertNull(Scenario.forAnalysisVersion("glm-ssh-assessment-v3-c7"));
        var response = reply(VALID.replace("E2", "E20"));
        var result = CloudflareChatProbe.replay(Scenario.SSH_C2.prompt, response);
        assertEquals("E20", result.event());
        assertTrue(result.failureMention());
        assertTrue(result.maintenance());
        assertFalse(result.toString().contains("正常维护"));
        assertEquals("INVALID_REFERENCE", assertThrows(CloudflareChatProbe.Rejected.class,
                () -> CloudflareChatProbe.replay(Scenario.SSH_C4.prompt, response)).code);
    }

    private byte[] reply(String content) {
        return json.writeValueAsBytes(Map.of("model",Scenario.GLM, "choices", List.of(
                Map.of("finish_reason","stop","message",Map.of("role","assistant","content",content)))));
    }
}
