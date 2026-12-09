package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import com.aisecurityloganalyzer.analysis.repository.AnalysisRepository;
import com.aisecurityloganalyzer.auth.repository.UserAccountRepository;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.knowledge.application.KnowledgeRetrieval;
import com.aisecurityloganalyzer.knowledge.model.Retrieval;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@ConditionalOnWebApplication
class AnalysisWorker {
    static final String CONTEXT_VERSION = "evidence-rag-v1";
    private static final Logger LOGGER = LoggerFactory.getLogger(AnalysisWorker.class);
    private final AnalysisRepository jobs;
    private final UserAccountRepository accounts;
    private final KnowledgeRetrieval retrieval;
    private final AnalysisKnowledge knowledge;
    private final AnalysisModel model;
    private final AnalysisOutputValidator validator;
    private final boolean enabled;

    AnalysisWorker(AnalysisRepository jobs, UserAccountRepository accounts, KnowledgeRetrieval retrieval,
                   AnalysisKnowledge knowledge, AnalysisModel model, AnalysisOutputValidator validator,
                   @Value("${analysis.mock.enabled:true}") boolean enabled) {
        this.jobs = jobs;
        this.accounts = accounts;
        this.retrieval = retrieval;
        this.knowledge = knowledge;
        this.model = model;
        this.validator = validator;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelay = 500)
    void runOne() {
        jobs.claim().ifPresent(this::analyze);
    }

    private void analyze(Work work) {
        try {
            if (!accounts.isSessionCurrent(work.requestedBy(), work.authorizationVersion())) {
                skip(work, "REQUESTER_REVOKED");
                return;
            }
            if (!enabled) {
                skip(work, "MODEL_DISABLED");
                return;
            }
            if (!model.version().equals(work.modelVersion()) || !CONTEXT_VERSION.equals(work.promptVersion())) {
                skip(work, "CONFIG_VERSION_UNAVAILABLE");
                return;
            }
            Snapshot snapshot = work.snapshot();
            if (snapshot.events().isEmpty()) {
                skip(work, "NO_EVIDENCE");
                return;
            }
            DetectionRule rule = DetectionRule.fromCode(snapshot.ruleCode());
            var matches = retrieval.search(KnowledgeRetrieval.Subject.automation(), Retrieval.Purpose.ALERT_ANALYSIS,
                    searchQuery(rule, snapshot), null, 5);
            switch (matches.outcome()) {
                case DEPENDENCY_UNAVAILABLE, SPACE_CHANGED -> {
                    fail(work, "RETRIEVAL_UNAVAILABLE");
                    return;
                }
                case BUDGET_DENIED -> {
                    skip(work, "BUDGET_DENIED");
                    return;
                }
                default -> { }
            }
            var candidates = new ArrayList<Citation>();
            var categories = new java.util.HashMap<String, Retrieval.Category>();
            var sources = new HashSet<String>();
            for (var hit : matches.items()) {
                if (sources.add(hit.sourceId())) {
                    String alias = "K" + (candidates.size() + 1);
                    candidates.add(new Citation(alias, hit.sourceId(), hit.documentId(), hit.versionId(), hit.chunkId(),
                            hit.indexId(), hit.publicationRevision(), hit.sourceStart(), hit.sourceEnd()));
                    categories.put(alias, hit.category());
                }
            }

            var citations = knowledge.available(candidates);
            var hints = citations.stream().map(c -> new AnalysisModel.KnowledgeHint(c.alias(), categories.get(c.alias()))).toList();
            var events = snapshot.events().stream().map(e -> new AnalysisModel.ObservedEvent(e.alias(), e.statusClass())).toList();
            String raw = model.analyze(new AnalysisModel.Input(rule, snapshot.hitCount(), snapshot.windowMinutes(),
                    events, hints, snapshot.sampled()));
            Output output = validator.validate(raw, events.stream().map(AnalysisModel.ObservedEvent::alias).collect(Collectors.toSet()),
                    hints.stream().map(AnalysisModel.KnowledgeHint::alias).collect(Collectors.toSet()));
            Set<String> cited = output.knowledgeReferences().stream().map(Reference::alias).collect(Collectors.toSet());
            var used = citations.stream().filter(c -> cited.contains(c.alias())).toList();
            if (!accounts.isSessionCurrent(work.requestedBy(), work.authorizationVersion())) {
                skip(work, "REQUESTER_REVOKED");
                return;
            }
            jobs.complete(work, Status.SUCCEEDED, null, new Result(matches.outcome().name(),
                    matches.space() == null ? null : matches.space().id(), used, output));
        } catch (AnalysisOutputValidator.InvalidOutput invalid) {
            fail(work, "INVALID_MODEL_OUTPUT");
        } catch (RuntimeException unavailable) {
            LOGGER.warn("Mock analysis failed for {} ({})", work.id(), unavailable.getClass().getSimpleName());
            fail(work, "ANALYSIS_FAILED");
        }
    }

    private static String searchQuery(DetectionRule rule, Snapshot snapshot) {
        String query = switch (rule) {
            case SSH_FAILURES -> "SSH repeated authentication failure brute force login investigation false positive";
            case HTTP_REQUESTS -> "HTTP high request rate request flood traffic baseline investigation rate limiting";
            case HTTP_CLIENT_ERRORS -> "HTTP repeated 4xx client error status response investigation false positive";
        };
        boolean hasServerErrors = snapshot.events().stream().anyMatch(event -> Integer.valueOf(5).equals(event.statusClass()));
        return hasServerErrors ? query + " server errors service availability" : query;
    }

    private void skip(Work work, String reason) {
        jobs.complete(work, Status.SKIPPED, reason, null);
    }

    private void fail(Work work, String reason) {
        jobs.complete(work, Status.FAILED, reason, null);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication
    @EnableScheduling
    static class Scheduling { }
}
