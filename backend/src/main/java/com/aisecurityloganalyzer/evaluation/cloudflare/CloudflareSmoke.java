package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;

import com.aisecurityloganalyzer.knowledge.repository.VectorIndexRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** Explicit operator-only evaluation. Never replace the beans used by scheduled jobs. */
@Component
final class CloudflareSmoke implements ApplicationRunner {
    private final Environment env;
    private final CloudflareLedger ledger;
    private final VectorIndexRepository indexes;

    CloudflareSmoke(Environment env, CloudflareLedger ledger, VectorIndexRepository indexes) {
        this.env = env;
        this.ledger = ledger;
        this.indexes = indexes;
    }

    static boolean requested(Environment env) {
        var provider = env.getProperty("AI_PROVIDER", "mock");
        var enabled = env.getProperty("AI_CLOUD_ENABLED", "false");
        if ("mock".equals(provider) && "false".equals(enabled) && !env.containsProperty("ai.smoke")) return false;
        if (!"cloudflare".equals(provider) || !"true".equals(enabled)
                || !"none".equals(env.getProperty("spring.main.web-application-type"))
                || !Scenario.BGE.equals(env.getProperty("AI_EMBEDDING_MODEL", Scenario.BGE))
                || !Scenario.GLM.equals(env.getProperty("AI_CHAT_MODEL", Scenario.GLM))
                || !"0".equals(env.getProperty("analysis.chat.fixture-port", "0"))
                || !"0".equals(env.getProperty("knowledge.embedding.bge-fixture-port", "0"))
                || !env.containsProperty("ai.smoke") || !env.containsProperty("ai.approval")) {
            throw new IllegalStateException("Cloudflare requires isolated approved evaluation mode");
        }
        return true;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!requested(env)) return;
        if (!args.containsOption("ai.smoke") || !args.containsOption("ai.approval")
                || System.console() == null || System.getProperty("jdk.httpclient.HttpClient.log") != null
                || System.getProperty("javax.net.debug") != null || System.getProperty("jdk.httpclient.enableAllMethodRetry") != null
                || System.getProperty("jdk.internal.httpclient.disableHostnameVerification") != null
                || !Boolean.getBoolean("jdk.httpclient.disableRetryConnect")) {
            throw new IllegalStateException("Unsafe process settings or missing terminal");
        }
        Scenario trial = Scenario.valueOf(env.getRequiredProperty("ai.smoke"));
        UUID approval = UUID.fromString(env.getRequiredProperty("ai.approval"));
        if (trial == Scenario.LOOKUP || LocalDate.now(ZoneOffset.UTC).isAfter(LocalDate.of(2026,12,29))) {
            throw new IllegalStateException("Scenario or tariff requires fresh review");
        }
        boolean captureEnabled = ChatCapture.requested(env, trial);
        var confirmation = "FREE " + trial + " " + approval + (captureEnabled ? " CAPTURE" : "");
        String typed = System.console().readLine("Confirm owner approval, Workers Free, available quota and tariff. Type %s%n", confirmation);
        if (!confirmation.equals(typed)) throw new IllegalStateException("No operator confirmation");
        if (!LocalTime.now(ZoneOffset.UTC).isBefore(LocalTime.of(23,59))) {
            throw new IllegalStateException("Too close to UTC quota rollover");
        }
        var capture = captureEnabled ? ChatCapture.local(env, trial) : ChatCapture.OFF;
        var transport = new CloudflareTransport(System.getenv("CLOUDFLARE_ACCOUNT_ID"), System.getenv("CLOUDFLARE_API_TOKEN"));
        var space = indexes.spaces().stream().filter(s -> "cloudflare".equals(s.provider())
                && Scenario.BGE.equals(s.model()) && !s.active()).findFirst().orElseThrow();
        var review = new ProbeExecutor(ledger, transport::send, capture).run(approval, trial, space);
        if (review != null && trial != Scenario.ANALYSIS) System.console().printf("%s%n", review);
    }
}
