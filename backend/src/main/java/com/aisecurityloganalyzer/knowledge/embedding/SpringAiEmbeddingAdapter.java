package com.aisecurityloganalyzer.knowledge.embedding;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;

import java.util.Arrays;
import java.util.List;

/** Model bridge. A future cloud caller must go through the approved egress and accounting policy first. */
final class SpringAiEmbeddingAdapter {
    private SpringAiEmbeddingAdapter() { }

    static List<float[]> embed(EmbeddingModel model, int dimensions, List<String> texts) {
        var entries = model.call(new EmbeddingRequest(texts, null)).getResults();
        if (entries.size() != texts.size()) {
            throw new IllegalStateException("Embedding response count mismatch");
        }
        float[][] ordered = new float[entries.size()][];
        for (var entry : entries) {
            Integer index = entry.getIndex();
            if (index == null || index < 0 || index >= ordered.length || ordered[index] != null) {
                throw new IllegalStateException("Embedding response index mismatch");
            }
            float[] vector = entry.getOutput();
            validate(vector, dimensions);
            ordered[index] = vector.clone();
        }
        return List.copyOf(Arrays.asList(ordered));
    }

    private static void validate(float[] vector, int dimensions) {
        if (vector == null || vector.length != dimensions) {
            throw new IllegalStateException("Embedding dimension mismatch");
        }
        double squaredNorm = 0;
        for (float entry : vector) {
            if (!Float.isFinite(entry)) {
                throw new IllegalStateException("Non-finite embedding value");
            }
            squaredNorm += (double) entry * entry;
        }
        // pgvector uses float32 components. Bound the norm to keep cosine arithmetic finite.
        if (squaredNorm < Float.MIN_NORMAL || squaredNorm > Float.MAX_VALUE) {
            throw new IllegalStateException("Embedding norm outside supported range");
        }
    }

}
