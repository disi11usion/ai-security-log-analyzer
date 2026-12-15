package com.aisecurityloganalyzer.knowledge.embedding;

import java.util.List;
import java.util.function.Function;

/** A single 1024-dimensional space for the query and its short-lived candidate vectors. */
public final class CloudReranker {
    private CloudReranker() {}

    public static int best(List<String> inputs, Function<byte[],byte[]> exchange) {
        if (inputs.size()<2 || inputs.size()>4) throw new IllegalArgumentException("Invalid candidate count");
        var vectors = SpringAiEmbeddingAdapter.embed(new BgeM3EmbeddingModel(exchange),1024,inputs);
        double max = -Double.MAX_VALUE;
        int best = -1;
        for (int i=1; i<vectors.size(); i++) {
            double dot=0, norm=0, queryNorm=0;
            for (int j=0; j<1024; j++) {
                double x=vectors.getFirst()[j], y=vectors.get(i)[j];
                dot+=x*y;
                norm+=y*y;
                queryNorm+=x*x;
            }
            double score=dot/Math.sqrt(norm*queryNorm);
            if (score>max) {
                max=score;
                best=i-1;
            }
        }
        return best;
    }
}
