package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Event;
import com.aisecurityloganalyzer.analysis.model.Analysis.Snapshot;
import com.aisecurityloganalyzer.detection.application.AlertQueryService;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.ZoneOffset;
import java.util.UUID;
import java.util.stream.IntStream;

@Component
class AnalysisEvidenceBuilder {
    private static final int MAX_EVIDENCE = 20;
    private final AlertQueryService alerts;

    AnalysisEvidenceBuilder(AlertQueryService alerts) {
        this.alerts = alerts;
    }

    Snapshot build(UUID alertId) {
        var details = alerts.find(alertId, 0, MAX_EVIDENCE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var alert = details.alert();
        var rule = DetectionRule.fromCode(alert.ruleCode()).definition();
        var events = IntStream.range(0, details.evidence().size()).mapToObj(index -> {
            var evidence = details.evidence().get(index);
            return new Event("E" + (index + 1), evidence.id(), evidence.eventTime().withOffsetSameInstant(ZoneOffset.UTC),
                    evidence.httpStatus() == null ? null : evidence.httpStatus() / 100);
        }).toList();
        return new Snapshot(1, rule.code(), rule.severity(), alert.windowStart().withOffsetSameInstant(ZoneOffset.UTC),
                rule.windowMinutes(), rule.threshold(), alert.hitCount(), details.hasNext(), events);
    }
}
