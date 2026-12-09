package com.aisecurityloganalyzer.knowledge.embedding;

import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;

import java.util.List;

public interface EmbeddingPort {
    boolean supports(Space space);
    List<float[]> embed(Space space, List<String> texts);

    /** The provider gate signals that an invocation did not reserve budget or send any input. */
    class BudgetDenied extends RuntimeException { }
}
