package com.aisecurityloganalyzer.knowledge.embedding;

import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BgeM3EmbeddingModelTest {
    private static final JsonMapper JSON = new JsonMapper();
    private static final String MODEL = "@cf/baai/bge-m3";

    @Test
    void sendsOnlyEmbeddingFieldsAndOrdersByIndex() {
        var texts = List.of("first", "second");
        var model = new BgeM3EmbeddingModel(body -> {
            assertEquals(JSON.valueToTree(Map.of("model", MODEL, "input", texts, "encoding_format", "float")),
                    JSON.readTree(body));
            return JSON.writeValueAsBytes(Map.of("model", MODEL, "data", List.of(
                    Map.of("index", 1, "embedding", vector(1)), Map.of("index", 0, "embedding", vector(0)))));
        });
        var result = SpringAiEmbeddingAdapter.embed(model, 1024, texts);
        assertArrayEquals(vector(0), result.getFirst());
        assertArrayEquals(vector(1), result.getLast());
    }

    @Test
    void rejectsMismatchedOrMalformedPayloadWithoutEchoingBody() {
        for (var response : List.of(
                Map.of("model", "other", "data", List.of(Map.of("index", 0, "embedding", vector(0)))),
                Map.of("model", MODEL, "data", List.of()),
                Map.of("model", MODEL, "data", List.of(Map.of("index", 0, "embedding", new float[]{1}))),
                Map.of("model", MODEL, "data", List.of(Map.of("index", "0", "embedding", vector(0)))),
                Map.of("model", MODEL, "data", List.of(Map.of("index", 0, "embedding", new float[1024]))))) {
            reject(JSON.writeValueAsBytes(response));
        }
        reject("synthetic-private-body".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        reject(new byte[1024 * 1024 + 1]);
    }

    @Test
    void fixtureIsOptInAndCannotRepresentACloudSpace() {
        var candidate = space("mock", 1024);
        assertFalse(new LocalEmbeddingPort(true, 0, null).supports(candidate));
        assertFalse(new LocalEmbeddingPort(false, 12345, null).supports(candidate));
        var port = new LocalEmbeddingPort(true, 12345, null);
        assertTrue(port.supports(candidate));
        assertFalse(port.supports(space("cloudflare", 1024)));
        assertFalse(port.supports(space("mock", 256)));
        assertThrows(IllegalStateException.class, () -> port.embed(space("cloudflare", 1024), List.of("test"), EmbeddingPort.Purpose.QUERY));
    }

    @Test
    void sensitiveBatchNeverReachesTransport() {
        var model = new BgeM3EmbeddingModel(body -> fail("Unexpected send"));
        for (var value : List.of("password=test", "user@example.invalid", "10.0.0.1", "fd00::1", "Bearer test")) {
            assertThrows(IllegalArgumentException.class, () ->
                    SpringAiEmbeddingAdapter.embed(model, 1024, List.of("safe", value)));
        }
    }

    private static void reject(byte[] response) {
        var model = new BgeM3EmbeddingModel(body -> response);
        var error = assertThrows(IllegalStateException.class,
                () -> SpringAiEmbeddingAdapter.embed(model, 1024, List.of("query")));
        assertFalse(error.getMessage().contains("synthetic-private"));
        assertNull(error.getCause());
    }

    private static float[] vector(int index) {
        var result = new float[1024];
        result[index] = 1;
        return result;
    }

    private static Space space(String provider, int dimensions) {
        return new Space(UUID.randomUUID(), provider, MODEL, "fixture-v1", dimensions, "raw-v1", false);
    }
}
