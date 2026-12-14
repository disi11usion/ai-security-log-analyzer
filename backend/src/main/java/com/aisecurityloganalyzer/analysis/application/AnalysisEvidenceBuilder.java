package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Event;
import com.aisecurityloganalyzer.analysis.model.Analysis.Snapshot;
import com.aisecurityloganalyzer.analysis.model.Analysis.Statistics;
import com.aisecurityloganalyzer.detection.application.AlertQueryService;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.ZoneOffset;
import java.util.UUID;
import java.util.TreeMap;
import java.util.Collections;
import java.util.stream.IntStream;

@Component
class AnalysisEvidenceBuilder {
    private static final int MAX_EVIDENCE = 20;
    private final AlertQueryService alerts;

    AnalysisEvidenceBuilder(AlertQueryService alerts) {
        this.alerts = alerts;
    }

    Snapshot build(UUID alertId) {
        var details = alerts.analyzeWindow(alertId, MAX_EVIDENCE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var alert = details.alert();
        var rule = DetectionRule.fromCode(alert.ruleCode()).definition();
        var events = IntStream.range(0, details.sample().size()).mapToObj(index -> {
            var evidence = details.sample().get(index);
            return new Event("E" + (index + 1), evidence.id(), evidence.time(),
                    evidence.status() == null ? null : evidence.status() / 100);
        }).toList();
        var full = details.statistics();
        var classes = new TreeMap<Integer, Long>();
        full.statusCounts().forEach((status, count) -> classes.merge(status / 100, count, Long::sum));
        var statistics = new Statistics("TIME_STATUS_STRATIFIED", 1, full.observedCount(),
                full.observedCount() - events.size(), full.firstEvent(), full.lastEvent(), full.minuteCounts(),
                full.statusCounts(), Collections.unmodifiableMap(classes), full.methodCounts());
        return new Snapshot(alert.signal()==null ? 2 : 3, rule.code(), rule.severity(), alert.windowStart().withOffsetSameInstant(ZoneOffset.UTC),
                rule.windowMinutes(), rule.threshold(), alert.hitCount(), statistics.omittedCount() > 0, events, statistics, alert.signal());
    }
}
