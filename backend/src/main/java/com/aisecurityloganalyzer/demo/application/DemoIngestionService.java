package com.aisecurityloganalyzer.demo.application;

import com.aisecurityloganalyzer.demo.repository.LogSourceRepository;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.detection.repository.DetectionRepository;
import com.aisecurityloganalyzer.log.model.SecurityEvent;
import com.aisecurityloganalyzer.log.repository.SecurityEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class DemoIngestionService {

    private final LogSourceRepository sources;
    private final SecurityEventRepository events;
    private final DetectionRepository alerts;

    DemoIngestionService(LogSourceRepository sources, SecurityEventRepository events, DetectionRepository alerts) {
        this.sources = sources;
        this.events = events;
        this.alerts = alerts;
    }

    @Transactional
    public ImportResult importEvents(String sourceKey, List<SecurityEvent> batch) {
        if (batch.isEmpty()) {
            return new ImportResult(0, 0, 0);
        }

        UUID sourceId = sources.ensureAndLock(sourceKey);
        var windows = new LinkedHashSet<RuleWindow>();
        int accepted = 0;
        for (SecurityEvent event : batch) {
            var inserted = events.insert(sourceId, event);
            if (inserted.isPresent()) {
                accepted++;
                collectWindows(windows, event, inserted.get());
            }
        }

        int alertsUpdated = 0;
        for (RuleWindow window : windows) {
            alertsUpdated += alerts.upsert(sourceId, window.sourceIp(), window.rule(), window.start());
        }
        return new ImportResult(accepted, batch.size() - accepted, alertsUpdated);
    }

    private static void collectWindows(Set<RuleWindow> windows, SecurityEvent event,
                                       SecurityEventRepository.InsertedEvent inserted) {
        for (DetectionRule rule : DetectionRule.values()) {
            if (rule.matches(event)) {
                windows.add(new RuleWindow(rule, inserted.sourceIp(), rule.windowStart(inserted.eventTime())));
            }
        }
    }

    private record RuleWindow(DetectionRule rule, String sourceIp, OffsetDateTime start) { }

    public record ImportResult(int accepted, int duplicate, int alertsUpdated) { }
}
