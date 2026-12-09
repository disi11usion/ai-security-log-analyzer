package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.Category;

import java.util.List;

interface AnalysisModel {
    String version();

    String analyze(Input input);

    record ObservedEvent(String alias, Integer statusClass) { }
    record KnowledgeHint(String alias, Category category) { }
    record Input(DetectionRule rule, long hits, int minutes, List<ObservedEvent> events,
                 List<KnowledgeHint> knowledge, boolean sampled) { }
}
