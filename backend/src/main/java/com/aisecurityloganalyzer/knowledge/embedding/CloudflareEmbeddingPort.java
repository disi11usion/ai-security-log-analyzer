package com.aisecurityloganalyzer.knowledge.embedding;

import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;
import com.aisecurityloganalyzer.model.cloudflare.Scenario;

import java.util.List;
import java.util.function.Function;

/** Deliberately absent from the web application's bean graph. */
public final class CloudflareEmbeddingPort implements EmbeddingPort {
    private final BgeM3EmbeddingModel model;
    private final Scenario scenario;

    public CloudflareEmbeddingPort(Scenario scenario, Function<byte[], byte[]> exchange) {
        this.scenario = scenario;
        this.model = new BgeM3EmbeddingModel(exchange);
    }

    @Override
    public boolean supports(Space space) {
        return "cloudflare".equals(space.provider()) && Scenario.BGE.equals(space.model())
                && "unpinned".equals(space.modelRevision()) && space.dimensions() == 1024
                && "synthetic-raw-v1".equals(space.preprocessor());
    }

    public List<float[]> probe(Space space) {
        return embed(space, samples(), scenario == Scenario.BATCH ? Purpose.INDEX : Purpose.QUERY);
    }

    private List<String> samples() {
        return switch (scenario) {
            case BATCH -> List.of("Synthetic SSH login failure.", "Synthetic HTTP status 404.");
            case LOOKUP -> List.of("SSH login failure");
            default -> throw new IllegalArgumentException("Unexpected embedding scenario");
        };
    }

    @Override
    public List<float[]> embed(Space space, List<String> texts, Purpose purpose) {
        if (!supports(space) || !samples().equals(texts)
                || purpose != (scenario == Scenario.BATCH ? Purpose.INDEX : Purpose.QUERY)) {
            throw new IllegalArgumentException("Unapproved embedding input");
        }
        return SpringAiEmbeddingAdapter.embed(model, space.dimensions(), samples());
    }
}
