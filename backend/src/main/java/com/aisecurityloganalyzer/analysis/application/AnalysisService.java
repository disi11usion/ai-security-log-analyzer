package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import com.aisecurityloganalyzer.analysis.model.Provider;
import com.aisecurityloganalyzer.analysis.repository.AnalysisRepository;
import com.aisecurityloganalyzer.analysis.repository.AutomationRepository;
import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import com.aisecurityloganalyzer.detection.application.AlertQueryService;
import com.aisecurityloganalyzer.evaluation.cloudflare.CloudBudget;
import com.aisecurityloganalyzer.evaluation.cloudflare.WebCloud;
import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class AnalysisService {
    private final AnalysisRepository jobs;
    private final AnalysisEvidenceBuilder evidence;
    private final AlertQueryService alerts;
    private final AnalysisKnowledge knowledge;
    private final JsonMapper json;
    private final AnalysisModel model;
    private final WebCloud cloud;
    private final CloudBudget budget;
    private final AutomationRepository policies;

    AnalysisService(AnalysisRepository jobs, AnalysisEvidenceBuilder evidence, AlertQueryService alerts,
                    AnalysisKnowledge knowledge, JsonMapper json, AnalysisModel model, WebCloud cloud,
                    CloudBudget budget, AutomationRepository policies) {
        this.cloud = cloud;
        this.budget = budget;
        this.policies = policies;
        this.jobs = jobs;
        this.evidence = evidence;
        this.alerts = alerts;
        this.knowledge = knowledge;
        this.json = json;
        this.model = model;
    }

    public WebCloud.Status cloudStatus(UUID alert) { return cloud.status(alert); }

    public Summary request(UUID alertId, UUID key, AccountPrincipal account, UUID parentId, Provider provider) {
        if (provider.cloud() && !policies.admin(account)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        String version = provider.model(model.version());
        String prompt = provider.prompt(model.promptVersion());
        UUID id = jobs.findRequest(alertId, account.id(), key).orElseGet(() -> {
            if (parentId != null && !jobs.belongsTo(parentId,alertId))
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            if (provider.cloud()) {
                var status = cloudStatus(alertId);
                if (!status.eligible() || !cloud.supports(provider,false))
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN);
                if (status.blocked() || status.used() >= status.limit())
                    throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
            }
            String snapshot = json.writeValueAsString(evidence.build(alertId));
            return jobs.enqueue(alertId, account.id(), account.version(), key, snapshot, sha256(snapshot),
                    version, prompt, parentId);
        });
        Summary saved = jobs.detail(id).orElseThrow().summary();
        boolean cloudRequest = provider.cloud() || Scenario.GLM.equals(saved.modelVersion());
        boolean mismatch = !version.equals(saved.modelVersion()) || !prompt.equals(saved.promptVersion());
        if (!java.util.Objects.equals(saved.parentId(),parentId) || (cloudRequest && mismatch))
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        return saved;
    }

    public Page history(UUID alertId, int page, int size) {
        if (alerts.find(alertId, 0, 1).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var decision = jobs.decision(alertId);
        var items = jobs.history(alertId, size + 1, (long) page * size);
        return new Page(items.stream().limit(size).toList(), page, size, items.size() > size, decision.orElse(null));
    }

    public Detail detail(UUID id) {
        Detail stored = jobs.detail(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean live = Scenario.GLM.equals(stored.summary().modelVersion());
        var usage = live ? budget.usage(id) : stored.usage();
        Result result = stored.result();
        if (result == null) {
            return new Detail(stored.summary(),stored.evidence(),null,List.of(),usage);
        }
        List<ContextCitation> context = result.context() == null ? List.of() : result.context();
        var candidates = java.util.stream.Stream.concat(result.citations().stream(), context.stream().map(ContextCitation::citation))
                .distinct().toList();
        var allowed = java.util.Set.copyOf(knowledge.available(candidates));
        var available = result.citations().stream().filter(allowed::contains).toList();
        var invalid = result.citations().stream().filter(citation -> !allowed.contains(citation)).map(Citation::alias).toList();
        var visibleContext = context.stream().filter(ref -> allowed.contains(ref.citation())).toList();
        // A generated narrative can paraphrase even an uncited excerpt.
        if ((live || ChatAnalysisModel.VERSION.equals(stored.summary().modelVersion())) && allowed.size() != candidates.size()) {
            var hidden = candidates.stream().filter(ref -> !allowed.contains(ref)).map(Citation::alias).distinct().toList();
            return new Detail(stored.summary(), stored.evidence(), null, hidden, usage);
        }
        return new Detail(stored.summary(), stored.evidence(),
                new Result(result.retrievalOutcome(), result.embeddingSpaceId(), available, result.output(),
                        visibleContext, result.contextLimitations()), invalid, usage);
    }

    static String sha256(String snapshot) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(snapshot.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }
}
