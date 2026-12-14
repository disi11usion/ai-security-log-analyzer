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

/** Independent of Spring, the ledger and the network. Live and replay share the same response path. */
public final class CloudflareChatProbe {
    private CloudflareChatProbe() {}

    public static final class Rejected extends RuntimeException {
        public final String stage;
        public final String code;
        public final List<String> missing;
        public final int extraCount;
        public final boolean templateWrapper;

        Rejected(String stage, String code) { this(stage, code, null); }
        Rejected(String stage, String code, AnalysisOutputValidator.FieldMismatch fields) {
            this.stage = stage;
            this.code = code;
            this.missing = fields == null ? List.of() : fields.missing();
            this.extraCount = fields == null ? 0 : fields.extraCount();
            this.templateWrapper = fields != null && fields.templateWrapper();
        }
    }

    static Snapshot snapshot() { return snapshot(Scenario.ANALYSIS); }

    static Snapshot snapshot(Scenario trial) {
        var window = trial.window;
        if (window == null) throw new IllegalArgumentException("Not an analysis");
        var start = OffsetDateTime.parse("2026-12-01T00:00:00Z");
        var events = IntStream.rangeClosed(1, window.samples()).mapToObj(i ->
                new Event("E" + i, new UUID(0, i), start.plusSeconds(i), null)).toList();
        return new Snapshot(2, DetectionRule.SSH_FAILURES.definition().code(), "HIGH", start,
                window.minutes(), 5, window.observed(), window.samples() < window.observed(), events, null);
    }

    static AnalysisModel.Input context(Snapshot snapshot) {
        return AnalysisContextBuilder.prepare(snapshot, List.of(), hit -> false).input();
    }

    public static SshReview run(Scenario trial, Function<byte[], byte[]> exchange) {
        if (trial != Scenario.PING && trial.window == null) throw new IllegalArgumentException();
        if (trial.window != null && !GlmAnalysisPrompt.VERSION.equals(Scenario.ANALYSIS.prompt)) {
            throw new IllegalStateException("Prompt revision mismatch");
        }
        var prompt = trial == Scenario.PING
                ? new Prompt(new SystemMessage("Return only a JSON object with ok set to true."),
                        new UserMessage("{\"test\":1}"))
                : GlmAnalysisPrompt.build(context(snapshot(trial)));
        var chat = new CompatibleChatModel(exchange, trial.model(), trial.output);
        try {
            return validate(trial.prompt, chat.call(prompt).getResult().getOutput().getText());
        } catch (AnalysisOutputValidator.InvalidOutput invalid) {
            throw new Rejected("RESPONSE", "INVALID_RESPONSE");
        }
    }

    public static SshReview replay(String version, byte[] body) {
        try {
            return validate(version, CompatibleChatModel.parseContent(Scenario.GLM, body));
        } catch (AnalysisOutputValidator.InvalidOutput invalid) {
            throw new Rejected("RESPONSE", "INVALID_RESPONSE");
        }
    }

    private static SshReview validate(String version, String content) {
        if ("ping-v1".equals(version)) {
            if (!content.matches("\\s*\\{\\s*\"ok\"\\s*:\\s*true\\s*}\\s*")) throw new Rejected("PING", "INVALID_SHAPE");
            return null;
        }
        var trial = Scenario.forAnalysisVersion(version);
        try {
            if (trial != null) {
                var snapshot = snapshot(trial);
                var input = context(snapshot);
                var assessment = ModelAssessmentValidator.validate(content, input);
                var assembled = AnalysisAssembler.assemble(assessment, snapshot, input);
                new AnalysisOutputValidator().validate(new JsonMapper().writeValueAsString(assembled), snapshot, input);
                return SshReview.from(assessment);
            } else if ("chat-evidence-v1".equals(version) || "glm-ssh-template-v2".equals(version)) {
                validateLegacy(version, content);
                return null;
            } else {
                throw new Rejected("VERSION", "UNSUPPORTED_VERSION");
            }
        } catch (AnalysisOutputValidator.InvalidOutput invalid) {
            throw new Rejected("BUSINESS", "BUSINESS_VALIDATION_FAILED_" + invalid.check, invalid.fields);
        }
    }

    static void validateLegacy(String version, String content) {
        var snapshot = snapshot();
        var output = new AnalysisOutputValidator().validate(content, snapshot, context(snapshot));
        if ("glm-ssh-template-v2".equals(version)) {
            var input = context(snapshot);
            if (!output.limitations().equals(input.limitations())) {
                throw new AnalysisOutputValidator.InvalidOutput(AnalysisOutputValidator.Check.LIMITATIONS);
            }
            if (output.evidence().size() != 1 || output.alternativeExplanations().size() != 1
                    || output.falsePositiveConsiderations().size() != 1 || output.recommendedInvestigationSteps().size() != 1
                    || output.recommendedMitigations().size() != 1) {
                throw new AnalysisOutputValidator.InvalidOutput(AnalysisOutputValidator.Check.SHAPE);
            }
        }
    }
}
