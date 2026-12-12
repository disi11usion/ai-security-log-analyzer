package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Statistics;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.Category;

import java.util.List;

interface AnalysisModel {
    String version();

    default String promptVersion() { return "evidence-rag-v2"; }

    String analyze(Input input);

    record ObservedEvent(String alias, Integer statusClass) { }
    record KnowledgeExcerpt(String alias, Category category, String title, List<String> headings, String content) { }
    record Input(DetectionRule rule, long hits, int minutes, List<ObservedEvent> events,
                 List<KnowledgeExcerpt> knowledge, boolean sampled, Statistics statistics, List<String> limitations) {
        long observedCount() { return statistics == null ? hits : statistics.observedCount(); }
    }
}
