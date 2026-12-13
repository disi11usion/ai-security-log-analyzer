package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.Category;
import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class GlmAnalysisPromptTest {
    private final JsonMapper json = new JsonMapper();

    @Test
    void neverIncludesKnowledgeInTheSshTrial() {
        var input = new AnalysisModel.Input(DetectionRule.SSH_FAILURES, 5, 5,
                List.of(new AnalysisModel.ObservedEvent("E1", null)),
                List.of(new AnalysisModel.KnowledgeExcerpt("K1", Category.CUSTOM, "test", List.of(), "private")),
                false, null, List.of("limit"));
        assertThrows(IllegalArgumentException.class, () -> GlmAnalysisPrompt.build(input));
    }

    @Test
    void validatesTheReturnedObjectWithoutFillingOrRepairingIt() {
        probe(output -> {});
        rejected(output -> output.put("summary", ""), AnalysisOutputValidator.Check.SHAPE);
        rejected(output -> output.withArray("limitations").add("extra"), AnalysisOutputValidator.Check.LIMITATIONS);
        rejected(output -> output.withArray("recommendedMitigations").add("extra"), AnalysisOutputValidator.Check.SHAPE);
        rejected(output -> ((ObjectNode) output.at("/claims/observed")).put("alertHits", 7),
                AnalysisOutputValidator.Check.OBSERVED);
        rejected(output -> ((ObjectNode) output.at("/evidence/0")).put("alias", "E9"),
                AnalysisOutputValidator.Check.REFERENCE);
        rejected(output -> ((ObjectNode) output.at("/evidence/0")).put("alias", "E3"),
                AnalysisOutputValidator.Check.ALIAS_MATCH);
        rejected(output -> output.put("extra", true), AnalysisOutputValidator.Check.FIELDS);
    }

    private void rejected(Consumer<ObjectNode> mutate, AnalysisOutputValidator.Check check) {
        var failure = assertThrows(AnalysisOutputValidator.InvalidOutput.class, () -> probe(mutate));
        assertEquals(check, failure.check);
    }

    private void probe(Consumer<ObjectNode> mutate) {
        var calls = new AtomicInteger();
        var model = new CompatibleChatModel(body -> {
            assertEquals(1, calls.incrementAndGet());
            assertTrue(body.length + 64 <= 3072); // historical v2 envelope
            var request = json.readTree(body);
            assertEquals(768, request.path("max_completion_tokens").asInt());
            var data = json.readTree(request.at("/messages/1/content").asString());
            var output = (ObjectNode) data.path("template");
            output.put("summary", "合成告警").put("suspectedThreatType", "异常登录").put("assessedSeverity", "LOW");
            for (String key : List.of("alternativeExplanations", "falsePositiveConsiderations",
                    "recommendedInvestigationSteps", "recommendedMitigations")) {
                output.putArray(key).add("核查维护记录。");
            }
            ((ObjectNode) output.at("/evidence/0")).put("alias", "E1").put("reason", "失败样本");
            ((ObjectNode) output.at("/claims/hypothesis")).put("description", "未确认").putArray("logAliases").add("E1");
            mutate.accept(output);
            return json.writeValueAsBytes(Map.of("model", Scenario.GLM, "choices", List.of(
                    Map.of("finish_reason", "stop", "message", Map.of("role", "assistant",
                            "content", json.writeValueAsString(output))))));
        }, Scenario.GLM, 768);
        var prompt = GlmV2Prompt.build(CloudflareChatProbe.context(CloudflareChatProbe.snapshot()));
        CloudflareChatProbe.validateLegacy(GlmV2Prompt.VERSION, model.call(prompt).getResult().getOutput().getText());
        assertEquals(1, calls.get());
    }
}
