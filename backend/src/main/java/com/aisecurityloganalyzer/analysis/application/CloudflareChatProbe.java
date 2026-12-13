package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Event;
import com.aisecurityloganalyzer.analysis.model.Analysis.Snapshot;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;

/** No arguments from an alert, database, user prompt or file can enter either trial. */
public final class CloudflareChatProbe {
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
        var model = new ChatAnalysisModel(chat, new JsonMapper(), trial.model());
        if (!model.promptVersion().equals(trial.prompt)) throw new IllegalStateException("Prompt revision mismatch");
        String content = model.analyze(input);
        new AnalysisOutputValidator().validate(content, snapshot, input);
    }
}
