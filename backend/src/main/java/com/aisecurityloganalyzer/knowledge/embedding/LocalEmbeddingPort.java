package com.aisecurityloganalyzer.knowledge.embedding;

import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

@Component
final class LocalEmbeddingPort implements EmbeddingPort {
    private final boolean enabled;
    private final BgeM3EmbeddingModel fixture;

    LocalEmbeddingPort(@Value("${knowledge.embedding.enabled:true}") boolean enabled,
                       @Value("${knowledge.embedding.bge-fixture-port:0}") int fixturePort) {
        this.enabled = enabled;
        this.fixture = fixturePort == 0 ? null : BgeM3EmbeddingModel.loopback(fixturePort);
    }

    @Override
    public boolean supports(Space space) {
        if (!enabled || !space.provider().equals("mock")) {
            return false;
        }
        if (BgeM3EmbeddingModel.MODEL.equals(space.model())) {
            return fixture != null && space.dimensions() == BgeM3EmbeddingModel.DIMENSIONS
                    && space.modelRevision().equals("fixture-v1") && space.preprocessor().equals("raw-v1");
        }
        return space.model().equals("lexical-hash")
                && space.modelRevision().equals("1") && space.preprocessor().equals("unicode-terms-v1");
    }

    @Override
    public List<float[]> embed(Space space, List<String> texts) {
        if (!supports(space)) {
            throw new IllegalStateException("Embedding space is disabled");
        }
        EmbeddingModel model = BgeM3EmbeddingModel.MODEL.equals(space.model()) ? fixture : new MockModel(space.dimensions());
        return SpringAiEmbeddingAdapter.embed(model, space.dimensions(), texts);
    }

    private record MockModel(int dimensions) implements EmbeddingModel {
        private static final Pattern TERM = Pattern.compile("(?:[\\p{L}\\p{N}&&[^\\p{IsHan}]]+)|\\p{IsHan}");

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            var texts = request.getInstructions();
            return new EmbeddingResponse(IntStream.range(0, texts.size())
                    .mapToObj(i -> new Embedding(vector(texts.get(i)), i)).toList());
        }

        @Override
        public float[] embed(Document document) {
            return vector(document.getText());
        }

        private float[] vector(String text) {
            float[] result = new float[dimensions];
            String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
            var words = TERM.matcher(normalized);
            if (!words.find()) {
                result[0] = 1;
            } else {
                do {
                    result[Math.floorMod(words.group().hashCode(), dimensions)]++;
                } while (words.find());
            }
            return result;
        }
    }
}
