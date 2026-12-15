package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.AnalysisPolicy;
import com.aisecurityloganalyzer.analysis.repository.AutomationRepository.Intent;
import com.aisecurityloganalyzer.analysis.repository.AutomationRepository;
import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.evaluation.cloudflare.WebCloud;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.UUID;

@Service
public class AutomationService {
    private final AutomationRepository store;
    private final AnalysisEvidenceBuilder evidence;
    private final AnalysisModel model;
    private final JsonMapper json;
    private final WebCloud cloud;

    AutomationService(AutomationRepository store, AnalysisEvidenceBuilder evidence, AnalysisModel model, JsonMapper json, WebCloud cloud) {
        this.store = store;
        this.evidence = evidence;
        this.model = model;
        this.json = json;
        this.cloud = cloud;
    }

    public AnalysisPolicy current() { return store.current(); }

    @Transactional(timeout=5)
    public AnalysisPolicy update(AnalysisPolicy policy, AccountPrincipal actor) {
        if (!store.admin(actor)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (policy.enabled() && Arrays.stream(DetectionRule.values()).noneMatch(policy::accepts))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (!store.lockVersion(policy.version())) throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (policy.enabled() && policy.provider().cloud() && !cloud.supports(policy.provider(),true))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        store.revise(policy,actor);
        return store.current();
    }

    // Called in the dispatcher's short transaction. No retrieval or inference under locks.
    void schedule(Intent intent) {
        var policy = store.current();
        if (!policy.enabled() || policy.version() != intent.policyVersion()) {
            store.finish(intent,null,"POLICY_CHANGED");
            return;
        }
        if (!(model instanceof MockAnalysisModel)) {
            store.finish(intent,null,"MOCK_REQUIRED");
            return;
        }
        if (!policy.accepts(DetectionRule.fromCode(intent.ruleCode()))) {
            store.finish(intent,null,"FILTERED");
            return;
        }
        if (intent.hits() != intent.hitCount()) {
            store.finish(intent,null,"SUPERSEDED");
            return;
        }
        String version = policy.provider().model(model.version());
        String prompt = policy.provider().prompt(model.promptVersion());
        var shared = store.sharedSignal(intent,version,prompt);
        if (shared.isPresent()) {
            store.finish(intent,shared.get(),"SHARED_EVIDENCE");
            return;
        }
        var members = store.group(intent, policy.accepts(DetectionRule.HTTP_REQUESTS)
                && policy.accepts(DetectionRule.HTTP_CLIENT_ERRORS));
        UUID primary = members.getFirst().id();
        var previous = store.previous(primary,policy.cooldownSeconds());
        String revision = AnalysisService.sha256(json.writeValueAsString(members));
        if (!previous.isEmpty()) {
            var last = previous.getFirst();
            if (last.modelVersion().equals(version) && last.promptVersion().equals(prompt)) {
                if (last.groupRevision().equals(revision)) {
                    store.finish(intent,null,"DUPLICATE");
                    return;
                }
                boolean significant = members.stream().anyMatch(member -> previous.stream().noneMatch(old ->
                        old.alertId().equals(member.id()) && member.hitCount()-old.hitCount()<policy.minHitIncrease()));
                if (!significant) {
                    store.finish(intent,null,"BELOW_DELTA");
                    return;
                }
            }
            if (last.cooling()) {
                store.defer(intent,last.eligibleAt());
                return;
            }
        }
        String snapshot = json.writeValueAsString(evidence.build(primary));
        var job = store.enqueue(members,policy.version(),revision,snapshot,AnalysisService.sha256(snapshot),
                version,prompt);
        store.finish(intent,job.orElse(null),job.isEmpty() ? "DUPLICATE" : previous.isEmpty() ? "FIRST_MATCH" : "REVISION");
    }
}
