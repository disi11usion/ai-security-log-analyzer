package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import java.util.List;

/** Only Java assembles facts and references. Keep the isolated probe contract narrow. */
final class AnalysisAssembler {
    static Output assemble(ModelAssessment assessment, Snapshot snapshot, AnalysisModel.Input input) {
        if (input.rule() != DetectionRule.SSH_FAILURES || !input.knowledge().isEmpty())
            throw new CloudflareChatProbe.Rejected("ASSEMBLY", "ASSEMBLY_FAILED");
        return assemble(assessment,snapshot,input,List.of());
    }

    static Output assemble(ModelAssessment assessment, Snapshot snapshot, AnalysisModel.Input input, List<Reference> refs) {
        long observed = snapshot.statistics() == null ? snapshot.hitCount() : snapshot.statistics().observedCount();
        if (!snapshot.ruleCode().equals(input.rule().definition().code()) || input.limitations().isEmpty()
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
                evidence.stream().map(Reference::alias).toList(), refs.stream().map(Reference::alias).toList());
        return new Output(assessment.summary(), assessment.suspectedThreatType(), assessment.assessedSeverity(),
                evidence, refs, List.of(assessment.alternativeExplanation()), List.of(assessment.falsePositiveConsideration()),
                List.of(assessment.investigationStep()), List.of(assessment.mitigation()), List.copyOf(input.limitations()),
                new Claims(facts, hypothesis));
    }
}
