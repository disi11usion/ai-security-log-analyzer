package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.analysis.application.CloudflareChatProbe;
import com.aisecurityloganalyzer.model.cloudflare.Scenario;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

/** Standalone entry point: no Spring context, credential lookup, database or transport instance. */
public final class ChatReplay {
    private static final Set<String> LEGACY_VERSIONS = Set.of("ping-v1", "chat-evidence-v1", "glm-ssh-template-v2");

    public static void main(String[] args) {
        int code = run(new CaptureFiles(Path.of("")), args);
        if (code != 0) System.exit(code);
    }

    static int run(CaptureFiles files, String... args) {
        try {
            boolean diagnose = args.length == 2 && "--diagnose-v3".equals(args[1]);
            if (args.length != 1 && !diagnose) throw new IllegalArgumentException();
            UUID id = UUID.fromString(args[0]);
            if (!id.toString().equals(args[0])) throw new IllegalArgumentException();
            var saved = files.load(id);
            var meta = ChatCapture.JSON.readTree(saved.metadata());
            String version = meta.path("promptVersion").asString();
            boolean v3 = Scenario.forAnalysisVersion(version) != null;
            if ((!v3 && !LEGACY_VERSIONS.contains(version)) || !id.toString().equals(meta.path("attemptId").asString())
                    || !Scenario.GLM.equals(meta.path("model").asString())) throw new IllegalArgumentException();
            String parser = diagnose && !v3 ? Scenario.ANALYSIS.prompt : version;
            System.out.printf("offline attempt=%s original=%s parser=%s mode=%s%n", id, version, parser,
                    diagnose ? "DIAGNOSTIC_ONLY" : "ORIGINAL");
            if (!meta.path("httpStatus").isIntegralNumber() || meta.path("httpStatus").asLong() != 200) {
                System.out.println("stage=TRANSPORT code=HTTP_FAILURE");
                return 1;
            }
            var review = CloudflareChatProbe.replay(parser, saved.response());
            if (review != null) System.out.println(review);
            System.out.println(diagnose ? "DIAGNOSTIC_MATCH_ONLY" : "VALID");
            return diagnose && !version.equals(parser) ? 2 : 0;
        } catch (CloudflareChatProbe.Rejected failure) {
            System.out.printf("stage=%s code=%s missing=%s extraCount=%d wrapper=%s%n",
                    failure.stage, failure.code, failure.missing, failure.extraCount, failure.templateWrapper);
            return 1;
        } catch (IOException | RuntimeException invalid) {
            System.out.println("stage=INPUT code=INVALID_CAPTURE_OR_VERSION");
            return 2;
        }
    }
}
