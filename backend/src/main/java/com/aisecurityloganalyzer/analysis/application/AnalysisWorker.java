package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import com.aisecurityloganalyzer.analysis.repository.AnalysisRepository;
import com.aisecurityloganalyzer.auth.repository.UserAccountRepository;
import com.aisecurityloganalyzer.knowledge.application.KnowledgeRetrieval;
import com.aisecurityloganalyzer.knowledge.model.Retrieval;
import com.aisecurityloganalyzer.model.FixtureLedger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import com.aisecurityloganalyzer.common.WorkerPool;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

@Component
@ConditionalOnWebApplication
class AnalysisWorker extends WorkerPool {
    private static final Logger LOGGER = LoggerFactory.getLogger(AnalysisWorker.class);
    private final AnalysisRepository jobs;
    private final UserAccountRepository accounts;
    private final KnowledgeRetrieval retrieval;
    private final AnalysisContextBuilder contexts;
    private final SecurityQueryBuilder queries;
    private final AnalysisModel model;
    private final AnalysisOutputValidator validator;
    private final boolean enabled;

    AnalysisWorker(AnalysisRepository jobs, UserAccountRepository accounts, KnowledgeRetrieval retrieval,
                   AnalysisContextBuilder contexts, SecurityQueryBuilder queries, AnalysisModel model, AnalysisOutputValidator validator,
                   @Value("${analysis.mock.enabled:true}") boolean enabled, Environment env) {
        super("analysis",1,500,env);
        this.jobs = jobs;
        this.accounts = accounts;
        this.retrieval = retrieval;
        this.contexts = contexts;
        this.queries = queries;
        this.model = model;
        this.validator = validator;
        this.enabled = enabled;
    }

    @Override protected void runOne() {
        jobs.claim().ifPresent(this::analyze);
    }

    private void analyze(Work work) {
        try (var pulse = new LeasePulse(() -> jobs.renew(work))) {
            if (!authorized(work)) {
                skip(work, work.automatic() ? "POLICY_CHANGED" : "REQUESTER_REVOKED");
                return;
            }
            if (!enabled) {
                skip(work, "MODEL_DISABLED");
                return;
            }
            if (!model.version().equals(work.modelVersion()) || !model.promptVersion().equals(work.promptVersion())) {
                skip(work, "CONFIG_VERSION_UNAVAILABLE");
                return;
            }
            Snapshot snapshot = work.snapshot();
            if (snapshot.events().isEmpty()) {
                skip(work, "NO_EVIDENCE");
                return;
            }
            if (work.automatic() && !(model instanceof MockAnalysisModel)) {
                skip(work, "MOCK_REQUIRED");
                return;
            }
            String verdict = jobs.admit(work);
            if ("LEASE_LOST".equals(verdict)) throw new LeasePulse.Lost();
            if (!"ALLOWED".equals(verdict)) {
                skip(work,verdict);
                return;
            }
            var query = queries.build(snapshot);
            pulse.checkpoint();
            var matches = retrieval.search(KnowledgeRetrieval.Subject.automation(), Retrieval.Purpose.ALERT_ANALYSIS,
                    query.threat(), null, 5, Retrieval.SearchOptions.QA_DEFAULT);
            pulse.checkpoint();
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
            var context = contexts.build(snapshot, matches.items());
            pulse.checkpoint();
            if (!authorized(work)) {
                skip(work, work.automatic() ? "POLICY_CHANGED" : "REQUESTER_REVOKED");
                return;
            }
            String raw = model.analyze(context.input());
            pulse.checkpoint();
            Output output = validator.validate(raw, snapshot, context.input());
            Set<String> usedAliases = output.knowledgeReferences().stream().map(Reference::alias).collect(Collectors.toSet());
            var used = context.citations().stream().map(ContextCitation::citation)
                    .filter(c -> usedAliases.contains(c.alias())).toList();
            if (!authorized(work)) {
                skip(work, work.automatic() ? "POLICY_CHANGED" : "REQUESTER_REVOKED");
                return;
            }
            pulse.finish();
            jobs.complete(work, Status.SUCCEEDED, null, new Result(matches.outcome().name(),
                    matches.space() == null ? null : matches.space().id(), used, output, context.citations(), context.input().limitations()));
        } catch (LeasePulse.Lost lost) {
            LOGGER.warn("Analysis id={} LEASE_LOST",work.id());
        } catch (FixtureLedger.BudgetDenied denied) {
            skip(work, "BUDGET_DENIED");
        } catch (AnalysisOutputValidator.InvalidOutput invalid) {
            fail(work, "INVALID_MODEL_OUTPUT");
        } catch (RuntimeException unavailable) {
            if (Thread.currentThread().isInterrupted()) return;
            LOGGER.warn("Analysis failed for {} ({})", work.id(), unavailable.getClass().getSimpleName());
            fail(work, "ANALYSIS_FAILED");
        }
    }

    private boolean authorized(Work work) {
        return work.automatic() ? jobs.policyActive(work)
                : accounts.isSessionCurrent(work.requestedBy(),work.authorizationVersion());
    }

    private void skip(Work work, String reason) {
        jobs.complete(work, Status.SKIPPED, reason, null);
    }

    private void fail(Work work, String reason) {
        jobs.complete(work, Status.FAILED, reason, null);
    }
}
