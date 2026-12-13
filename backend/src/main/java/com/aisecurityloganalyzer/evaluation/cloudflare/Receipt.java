package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;

import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;

record Receipt(long input, long output, Long reasoning) {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    static final class InvalidReceipt extends RuntimeException {}

    // Only embeddings may omit usage. Malformed or mismatched receipts never qualify.
    static Optional<Receipt> parse(Scenario scenario, byte[] body) {
        try {
            var root = JSON.readTree(body);
            if (!scenario.model().equals(root.path("model").asString()) || root.has("error")) throw new InvalidReceipt();
            var usage = root.path("usage");
            if (scenario.output == 0 && !root.hasNonNull("usage")) return Optional.empty();
            long input = count(usage.path("prompt_tokens"));
            long output = scenario.output == 0 && !usage.has("completion_tokens")
                    ? 0 : count(usage.path("completion_tokens"));
            var details = usage.path("completion_tokens_details");
            Long reasoning = details.has("reasoning_tokens") ? count(details.path("reasoning_tokens")) : null;
            if (input == 0 || usage.has("total_tokens") && count(usage.path("total_tokens")) != Math.addExact(input, output)) {
                throw new InvalidReceipt();
            }
            return Optional.of(new Receipt(input, output, reasoning));
        } catch (RuntimeException invalid) {
            // Provider data and parser exceptions must not reach application logs.
            throw new InvalidReceipt();
        }
    }

    private static long count(JsonNode value) {
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.asLong() < 0) throw new IllegalArgumentException();
        return value.asLong();
    }

    boolean exceeds(Scenario scenario) {
        return input > scenario.input || output > scenario.output || reasoning != null && reasoning > output;
    }
}
