package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import java.util.List;

/** Narrow mapping for the single-reference, no-knowledge trial only. */
final class AnalysisAssembler {
    static Output assemble(ModelAssessment assessment, Snapshot snapshot, AnalysisModel.Input input) {
        long observed = snapshot.statistics() == null ? snapshot.hitCount() : snapshot.statistics().observedCount();
        if (input.rule() != DetectionRule.SSH_FAILURES || !snapshot.ruleCode().equals(input.rule().definition().code())
                || !input.knowledge().isEmpty() || input.limitations().isEmpty()
                || input.hits() != snapshot.hitCount() || input.minutes() != snapshot.windowMinutes()
                || input.observedCount() != observed || input.sampled() != snapshot.sampled()
                || !input.events().equals(snapshot.events().stream()
                    .map(e -> new AnalysisModel.ObservedEvent(e.alias(), e.statusClass())).toList())
                || snapshot.events().stream().filter(e -> e.alias().equals(assessment.evidenceAlias())).count() != 1) {
            throw new CloudflareChatProbe.Rejected("ASSEMBLY", "ASSEMBLY_FAILED");
        }
        var facts = new ObservedFacts(snapshot.hitCount(), observed, snapshot.events().size(), snapshot.windowMinutes(), "WINDOW");
        var evidence = List.of(new Reference(assessment.evidenceAlias(), assessment.evidenceReason()));
        var hypothesis = new Hypothesis(assessment.hypothesis(), Confirmation.UNCONFIRMED,
                evidence.stream().map(Reference::alias).toList(), List.of());
        return new Output(assessment.summary(), assessment.suspectedThreatType(), assessment.assessedSeverity(),
                evidence, List.of(), List.of(assessment.alternativeExplanation()), List.of(assessment.falsePositiveConsideration()),
                List.of(assessment.investigationStep()), List.of(assessment.mitigation()), List.copyOf(input.limitations()),
                new Claims(facts, hypothesis));
    }
}
