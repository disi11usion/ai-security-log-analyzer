package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Citation;
import com.aisecurityloganalyzer.knowledge.application.KnowledgeCitationAccess;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
class AnalysisKnowledge {
    private final KnowledgeCitationAccess access;

    AnalysisKnowledge(KnowledgeCitationAccess access) {
        this.access = access;
    }

    List<Citation> available(List<Citation> citations) {
        var allowed = new HashMap<UUID, Set<UUID>>();
        citations.stream().collect(Collectors.groupingBy(Citation::indexId)).forEach((index, refs) ->
                allowed.put(index, access.sharedChunks(index, refs.stream().map(Citation::chunkId).toList())));
        return citations.stream().filter(c -> allowed.get(c.indexId()).contains(c.chunkId())).toList();
    }
}
