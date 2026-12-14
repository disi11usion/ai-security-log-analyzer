package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import com.aisecurityloganalyzer.analysis.repository.AnalysisRepository;
import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import com.aisecurityloganalyzer.detection.application.AlertQueryService;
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

    AnalysisService(AnalysisRepository jobs, AnalysisEvidenceBuilder evidence, AlertQueryService alerts,
                    AnalysisKnowledge knowledge, JsonMapper json, AnalysisModel model) {
        this.jobs = jobs;
        this.evidence = evidence;
        this.alerts = alerts;
        this.knowledge = knowledge;
        this.json = json;
        this.model = model;
    }

    public Summary request(UUID alertId, UUID key, AccountPrincipal account, UUID parentId) {
        UUID id = jobs.findRequest(alertId, account.id(), key).orElseGet(() -> {
            if (parentId != null && !jobs.belongsTo(parentId,alertId))
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            String snapshot = json.writeValueAsString(evidence.build(alertId));
            return jobs.enqueue(alertId, account.id(), account.version(), key, snapshot, sha256(snapshot),
                    model.version(), model.promptVersion(), parentId);
        });
        Summary saved = jobs.detail(id).orElseThrow().summary();
        if (!java.util.Objects.equals(saved.parentId(),parentId)) throw new ResponseStatusException(HttpStatus.CONFLICT);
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
        Result result = stored.result();
        if (result == null) {
            return stored;
        }
        List<ContextCitation> context = result.context() == null ? List.of() : result.context();
        var candidates = java.util.stream.Stream.concat(result.citations().stream(), context.stream().map(ContextCitation::citation))
                .distinct().toList();
        var allowed = java.util.Set.copyOf(knowledge.available(candidates));
        var available = result.citations().stream().filter(allowed::contains).toList();
        var invalid = result.citations().stream().filter(citation -> !allowed.contains(citation)).map(Citation::alias).toList();
        var visibleContext = context.stream().filter(ref -> allowed.contains(ref.citation())).toList();
        // A generated narrative can paraphrase even an uncited excerpt.
        if (ChatAnalysisModel.VERSION.equals(stored.summary().modelVersion()) && allowed.size() != candidates.size()) {
            var hidden = candidates.stream().filter(ref -> !allowed.contains(ref)).map(Citation::alias).distinct().toList();
            return new Detail(stored.summary(), stored.evidence(), null, hidden);
        }
        return new Detail(stored.summary(), stored.evidence(),
                new Result(result.retrievalOutcome(), result.embeddingSpaceId(), available, result.output(),
                        visibleContext, result.contextLimitations()), invalid);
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
