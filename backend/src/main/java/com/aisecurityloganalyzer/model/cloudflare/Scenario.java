package com.aisecurityloganalyzer.model.cloudflare;

import java.math.BigDecimal;

/** Closed Stage B manifest. The estimates are planning envelopes, not tokenizer results. */
public enum Scenario {
    BATCH("INDEX", null, 256, 0),
    LOOKUP("QUERY", null, 256, 0),
    PING("CHAT", "ping-v1", 512, 128),
    ANALYSIS("CHAT", "glm-ssh-assessment-v3", 2048, 640);

    public static final String BGE = "@cf/baai/bge-m3";
    public static final String GLM = "@cf/zai-org/glm-4.7-flash";
    public static final String TARIFF = "workers-ai-2026-12-13";
    public final String purpose;
    public final String prompt;
    public final int input;
    public final int output;

    Scenario(String purpose, String prompt, int input, int output) {
        this.purpose = purpose;
        this.prompt = prompt;
        this.input = input;
        this.output = output;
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
