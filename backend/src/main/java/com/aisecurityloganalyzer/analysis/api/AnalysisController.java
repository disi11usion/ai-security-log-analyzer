package com.aisecurityloganalyzer.analysis.api;

import com.aisecurityloganalyzer.analysis.application.AnalysisService;
import com.aisecurityloganalyzer.analysis.application.AutomationService;
import com.aisecurityloganalyzer.analysis.model.AnalysisPolicy;
import jakarta.validation.Valid;
import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import com.aisecurityloganalyzer.analysis.model.Provider;
import com.aisecurityloganalyzer.evaluation.cloudflare.WebCloud;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
class AnalysisController {
    private final AnalysisService analyses;

    private final AutomationService automation;

    AnalysisController(AnalysisService analyses, AutomationService automation) {
        this.analyses = analyses;
        this.automation = automation;
    }

    @GetMapping("/alerts/{alertId}/cloud-status")
    WebCloud.Status status(@PathVariable UUID alertId) {
        return analyses.cloudStatus(alertId);
    }

    @GetMapping("/analysis-policies")
    AnalysisPolicy policy() {
        return automation.current();
    }

    @PatchMapping("/analysis-policies/1")
    AnalysisPolicy update(@Valid @RequestBody AnalysisPolicy policy, @AuthenticationPrincipal AccountPrincipal actor) {
        return automation.update(policy,actor);
    }

    @PostMapping("/alerts/{alertId}/analyses")
    ResponseEntity<Summary> create(@PathVariable UUID alertId, @RequestHeader("Idempotency-Key") UUID request,
                                   @RequestParam(defaultValue="MOCK") Provider provider,
                                   @RequestParam(required=false) UUID parentId, @AuthenticationPrincipal AccountPrincipal account) {
        Summary job = analyses.request(alertId, request, account, parentId, provider);
        return ResponseEntity.accepted().location(URI.create("/api/v1/analyses/" + job.id())).body(job);
    }

    @GetMapping("/alerts/{alertId}/analyses")
    Page history(@PathVariable UUID alertId, @RequestParam(defaultValue = "0") @Min(0) int page,
                 @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return analyses.history(alertId, page, size);
    }

    @GetMapping("/analyses/{id}")
    Detail detail(@PathVariable UUID id) {
        return analyses.detail(id);
    }
}
