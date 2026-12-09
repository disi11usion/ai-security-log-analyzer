package com.aisecurityloganalyzer.knowledge.embedding;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpringAiEmbeddingAdapterTest {
    @Test
    void ordersProviderResultsByInputIndex() {
        var model = withResults(new Embedding(new float[]{0, 1}, 1), new Embedding(new float[]{1, 0}, 0));
        var vectors = SpringAiEmbeddingAdapter.embed(model, 2, List.of("first", "second"));
        assertArrayEquals(new float[]{1, 0}, vectors.getFirst());
        assertArrayEquals(new float[]{0, 1}, vectors.getLast());
    }

    @Test
    void rejectsInvalidShapeAndComponents() {
        for (float[] invalid : new float[][]{{1}, {0, 0}, {Float.NaN, 1}, {Float.POSITIVE_INFINITY, 1}}) {
            assertThrows(IllegalStateException.class,
                    () -> SpringAiEmbeddingAdapter.embed(withResults(new Embedding(invalid, 0)), 2, List.of("one")));
        }
        var duplicated = withResults(new Embedding(new float[]{0, 1}, 0), new Embedding(new float[]{1, 0}, 0));
        assertThrows(IllegalStateException.class,
                () -> SpringAiEmbeddingAdapter.embed(duplicated, 2, List.of("one", "two")));
    }

    private EmbeddingModel withResults(Embedding... outputs) {
        return new EmbeddingModel() {
            @Override
            public EmbeddingResponse call(EmbeddingRequest request) {
                return new EmbeddingResponse(List.of(outputs));
            }

            @Override
            public float[] embed(Document document) {
                throw new UnsupportedOperationException();
            }
        };
    }
}
