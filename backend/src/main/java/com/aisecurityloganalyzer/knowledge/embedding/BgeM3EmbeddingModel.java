package com.aisecurityloganalyzer.knowledge.embedding;

import com.aisecurityloganalyzer.common.LoopbackFixture;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Workers AI OpenAI-compatible contract. Only a loopback fixture is wired in AI-002A. */
final class BgeM3EmbeddingModel implements EmbeddingModel {
    static final String MODEL = "@cf/baai/bge-m3";
    static final int DIMENSIONS = 1024;
    private static final int MAX_RESPONSE = 1024 * 1024;
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private final Function<byte[], byte[]> exchange;

    BgeM3EmbeddingModel(Function<byte[], byte[]> exchange) {
        this.exchange = exchange;
    }

    static BgeM3EmbeddingModel loopback(int port) {
        return new BgeM3EmbeddingModel(LoopbackFixture.EMBEDDINGS.client(port));
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        var input = request.getInstructions();
        if (input.isEmpty() || input.size() > 24 || input.stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("Invalid embedding batch");
        }
        byte[] body = JSON.writeValueAsBytes(Map.of("model", MODEL, "input", input, "encoding_format", "float"));
        byte[] response = exchange.apply(body);
        try {
            require(response.length <= MAX_RESPONSE);
            var root = JSON.readTree(response);
            require(!root.has("error") && MODEL.equals(root.path("model").asString()));
            var data = root.path("data");
            require(data.isArray() && data.size() == input.size());
            var entries = new ArrayList<Embedding>();
            for (var row : data) {
                var index = row.path("index");
                var values = row.path("embedding");
                require(index.isIntegralNumber() && index.canConvertToInt());
                require(values.isArray() && values.size() == DIMENSIONS);
                float[] vector = new float[DIMENSIONS];
                for (int i = 0; i < DIMENSIONS; i++) {
                    require(values.get(i).isNumber());
                    vector[i] = values.get(i).floatValue();
                }
                entries.add(new Embedding(vector, index.intValue()));
            }
            return new EmbeddingResponse(entries);
        } catch (RuntimeException invalid) {
            // Jackson exceptions may contain fragments of untrusted provider output.
            throw new IllegalStateException("Invalid BGE-M3 embedding response");
        }
    }

    private static void require(boolean valid) {
        if (!valid) {
            throw new IllegalArgumentException();
        }
    }

    @Override
    public float[] embed(Document document) {
        return SpringAiEmbeddingAdapter.embed(this, DIMENSIONS, List.of(document.getText())).getFirst();
    }
}
