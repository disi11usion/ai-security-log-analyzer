package com.aisecurityloganalyzer.model.cloudflare;

import java.math.BigDecimal;

/** Closed synthetic evaluation manifest. The estimates are planning envelopes, not tokenizer results. */
public enum Scenario {
    BATCH("INDEX", null, 256, 0),
    LOOKUP("QUERY", null, 256, 0),
    PING("CHAT", "ping-v1", 512, 128),
    ANALYSIS("", 5, 5, 5),
    SSH_C2("-c2", 5, 20, 20),
    SSH_C3("-c3", 1, 20, 20),
    SSH_C4("-c4", 5, 20, 5),
    SSH_C5("-c5", 10, 6, 6),
    SSH_C6("-c6", 5, 12, 12);

    public static final String BGE = "@cf/baai/bge-m3";
    public static final String GLM = "@cf/zai-org/glm-4.7-flash";
    public static final String TARIFF = "workers-ai-2026-12-13";
    public record SshWindow(int minutes, int observed, int samples) {}
    public final SshWindow window;
    public final String purpose;
    public final String prompt;
    public final int input;
    public final int output;

    Scenario(String purpose, String prompt, int input, int output) {
        this(purpose, prompt, input, output, null);
    }

    Scenario(String suffix, int minutes, int observed, int samples) {
        this("CHAT", "glm-ssh-assessment-v3" + suffix, 2048, 640, new SshWindow(minutes, observed, samples));
    }

    Scenario(String purpose, String prompt, int input, int output, SshWindow window) {
        this.window = window;
        this.purpose = purpose;
        this.prompt = prompt;
        this.input = input;
        this.output = output;
    }

    // V011 admits one analysis per approval. A case suffix identifies the replay context.
    public String ledgerScenario() { return window == null ? name() : "ANALYSIS"; }

    public static Scenario forAnalysisVersion(String version) {
        for (var scenario : values()) {
            if (scenario.window != null && scenario.prompt.equals(version)) return scenario;
        }
        return null;
    }

    public String model() { return output == 0 ? BGE : GLM; }
    public String path() { return output == 0 ? "/embeddings" : "/chat/completions"; }

    // https://developers.cloudflare.com/workers-ai/platform/pricing/
    public BigDecimal neurons(long in, long out) {
        if (in < 0 || out < 0) throw new IllegalArgumentException();
        return BigDecimal.valueOf(in).multiply(BigDecimal.valueOf(output == 0 ? 1075 : 5500))
                .add(BigDecimal.valueOf(out).multiply(BigDecimal.valueOf(36400))).movePointLeft(6);
    }

    public BigDecimal reserve() { return neurons(input, output); }
    public static BigDecimal equivalentUsd(BigDecimal neurons) { return neurons.multiply(new BigDecimal("0.000011")); }

    public void checkSize(int bytes) {
        // Extra allowance for template/special tokens; ordinary inference remains disabled.
        if (bytes <= 0 || bytes + 64L > input || input > 8000 || output > 2000) {
            throw new IllegalArgumentException("Synthetic request outside reviewed envelope");
        }
    }
}
