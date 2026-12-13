package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

final class ChatCapture {
    static final ChatCapture OFF = new ChatCapture(null, List.of());
    static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    private final CaptureFiles files;
    private final List<String> secrets;

    ChatCapture(CaptureFiles files, List<String> secrets) {
        this.files = files;
        this.secrets = List.copyOf(secrets);
    }

    // Only constructed inside the interactive, non-Web evaluation after its other gates.
    static boolean requested(Environment env, Scenario scenario) {
        String enabled = env.getProperty("AI_DEBUG_CAPTURE_ENABLED", "false");
        if ("false".equals(enabled)) return false;
        if (!"true".equals(enabled) || scenario.output == 0 || !CloudflareSmoke.requested(env)
                || !scenario.name().equals(env.getProperty("ai.smoke"))
                || !Arrays.equals(env.getActiveProfiles(), new String[]{"local"})
                || env.containsProperty("CI") || env.containsProperty("GITHUB_ACTIONS")
                || System.getenv("CI") != null || System.getenv("GITHUB_ACTIONS") != null
                || !CaptureFiles.DIR.equals(env.getProperty("AI_DEBUG_CAPTURE_DIR", CaptureFiles.DIR))) {
            throw new IllegalStateException("Local synthetic capture unavailable");
        }
        return true;
    }

    static ChatCapture local(Environment env, Scenario scenario) {
        if (!requested(env, scenario)) return OFF;
        return new ChatCapture(new CaptureFiles(Path.of("")), List.of(
                env.getProperty("DATABASE_PASSWORD", ""), env.getProperty("spring.datasource.password", ""),
                System.getenv().getOrDefault("CLOUDFLARE_API_TOKEN", "")));
    }

    record Metadata(UUID attemptId, UUID approvalId, String model, String promptVersion, int httpStatus,
                    Receipt usage, BigDecimal estimatedNeurons, long elapsedMs, String stage, String outcome,
                    List<String> missing, int extraCount, boolean templateWrapper) {}

    void save(Metadata meta, byte[] body) {
        if (this == OFF || body == null) return;
        try {
            if (body.length > CloudflareTransport.MAX_RESPONSE) throw new IOException();
            String raw = new String(body, StandardCharsets.UTF_8);
            rejectSecret(raw);
            String content = "";
            try {
                var envelope = JSON.readTree(body);
                rejectSecret(JSON.writeValueAsString(envelope));
                var message = envelope.at("/choices/0/message");
                if ("assistant".equals(message.path("role").asString()) && message.path("content").isString()) {
                    content = message.get("content").asString();
                }
            } catch (RuntimeException malformed) {
                // Preserve malformed wire data for parser failures. No usable final content.
            }
            rejectSecret(content);
            files.save(meta.attemptId(), body, content.getBytes(StandardCharsets.UTF_8), JSON.writeValueAsBytes(meta));
        } catch (IOException | RuntimeException failure) {
            LoggerFactory.getLogger(ChatCapture.class).warn("attempt={} DEBUG_CAPTURE_FAILED", meta.attemptId());
        }
    }

    private void rejectSecret(String text) throws IOException {
        var lower = text.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("authorization") || lower.contains("bearer ") || lower.contains("cloudflare_api_token")
                || lower.contains("database_password")
                || secrets.stream().anyMatch(secret -> !secret.isEmpty() && text.contains(secret))) {
            throw new IOException("Unsafe capture");
        }
    }
}
