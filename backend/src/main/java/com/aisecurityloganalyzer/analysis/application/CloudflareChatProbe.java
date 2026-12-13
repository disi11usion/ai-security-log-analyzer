package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Event;
import com.aisecurityloganalyzer.analysis.model.Analysis.Snapshot;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;

/** No arguments from an alert, database, user prompt or file can enter either trial. */
public final class CloudflareChatProbe {
    private static final Logger LOG = LoggerFactory.getLogger(CloudflareChatProbe.class);
    private CloudflareChatProbe() {}

    public static void run(Scenario trial, Function<byte[], byte[]> exchange) {
        var chat = new CompatibleChatModel(exchange, trial.model(), trial.output);
        if (trial == Scenario.PING) {
            var prompt = new Prompt(new SystemMessage("Return only a JSON object with ok set to true."),
                    new UserMessage("{\"test\":1}"));
            var text = chat.call(prompt).getResult().getOutput().getText();
            if (!text.matches("\\s*\\{\\s*\"ok\"\\s*:\\s*true\\s*}\\s*")) throw new AnalysisOutputValidator.InvalidOutput();
            return;
        }
        if (trial != Scenario.ANALYSIS) throw new IllegalArgumentException();
        var start = OffsetDateTime.parse("2026-12-01T00:00:00Z");
        var events = IntStream.rangeClosed(1, 5).mapToObj(i ->
                new Event("E" + i, new UUID(0, i), start.plusSeconds(i), null)).toList();
        var snapshot = new Snapshot(2, DetectionRule.SSH_FAILURES.definition().code(), "HIGH", start,
                5, 5, 5, false, events, null);
        var input = AnalysisContextBuilder.prepare(snapshot, List.of(), hit -> false).input();
        if (!GlmAnalysisPrompt.VERSION.equals(trial.prompt)) throw new IllegalStateException("Prompt revision mismatch");
        String content = chat.call(GlmAnalysisPrompt.build(input)).getResult().getOutput().getText();
        try {
            var output = new AnalysisOutputValidator().validate(content, snapshot, input);
            if (!output.limitations().equals(input.limitations())) {
                throw new AnalysisOutputValidator.InvalidOutput(AnalysisOutputValidator.Check.LIMITATIONS);
            }
            if (output.evidence().size() != 1 || output.alternativeExplanations().size() != 1
                    || output.falsePositiveConsiderations().size() != 1 || output.recommendedInvestigationSteps().size() != 1
                    || output.recommendedMitigations().size() != 1) {
                throw new AnalysisOutputValidator.InvalidOutput(AnalysisOutputValidator.Check.SHAPE);
            }
            LOG.info("GLM prompt={} validated evidenceCount={} knowledgeCount={} limitationsCount={}",
                    trial.prompt, output.evidence().size(), output.knowledgeReferences().size(), output.limitations().size());
        } catch (AnalysisOutputValidator.InvalidOutput invalid) {
            LOG.warn("Cloudflare analysis rejected check={} fields={}", invalid.check, invalid.fields);
            throw invalid;
        }
    }
}
