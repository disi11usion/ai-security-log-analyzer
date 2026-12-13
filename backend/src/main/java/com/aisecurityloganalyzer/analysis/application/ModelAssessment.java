package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Severity;

record ModelAssessment(String summary, String suspectedThreatType, Severity assessedSeverity,
                       String evidenceAlias, String evidenceReason, String alternativeExplanation,
                       String falsePositiveConsideration, String investigationStep, String mitigation,
                       String hypothesis) {}
