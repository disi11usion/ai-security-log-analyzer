package com.aisecurityloganalyzer.demo.application;

import com.aisecurityloganalyzer.demo.model.SshAlert;
import com.aisecurityloganalyzer.demo.model.SshEvent;
import com.aisecurityloganalyzer.demo.model.SshEvidence;
import com.aisecurityloganalyzer.demo.repository.LogSourceRepository;
import com.aisecurityloganalyzer.demo.repository.SshAlertRepository;
import com.aisecurityloganalyzer.demo.repository.SshEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class SshDemoService {

    private static final int WINDOW_MINUTES = 5;
    private static final int FAILURE_THRESHOLD = 5;
    private static final String RULE_CODE = "RULE-SSH-001";

    private final LogSourceRepository sources;
    private final SshEventRepository events;
    private final SshAlertRepository alerts;

    SshDemoService(LogSourceRepository sources, SshEventRepository events, SshAlertRepository alerts) {
        this.sources = sources;
        this.events = events;
        this.alerts = alerts;
    }

    @Transactional
    public ImportResult importEvents(String sourceKey, List<SshEvent> batch) {
        if (batch.isEmpty()) {
            return new ImportResult(0, 0, 0);
        }

        // Hold the source row lock until all events and alerts have been written.
        UUID sourceId = sources.ensureAndLock(sourceKey);
        var windows = new LinkedHashSet<SshEventRepository.Window>();
        int accepted = 0;
        for (SshEvent event : batch) {
            var inserted = events.insert(sourceId, event, WINDOW_MINUTES);
            if (inserted.isPresent()) {
                accepted++;
                if (event.type() == SshEvent.Type.AUTH_FAILURE) {
                    windows.add(inserted.get());
                }
            }
        }

        int alertsUpdated = 0;
        for (var window : windows) {
            alertsUpdated += alerts.upsert(sourceId, window.sourceIp(), RULE_CODE, SshEvent.Type.AUTH_FAILURE,
                    window.start(), window.start().plusMinutes(WINDOW_MINUTES), FAILURE_THRESHOLD);
        }
        return new ImportResult(accepted, batch.size() - accepted, alertsUpdated);
    }

    public List<SshAlert> alerts() {
        return alerts.listRecent();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<AlertDetails> alert(UUID alertId) {
        return alerts.findById(alertId)
                .map(alert -> new AlertDetails(alert, events.listEvidence(
                        alert.sourceKey(), alert.sourceIp(), SshEvent.Type.AUTH_FAILURE,
                        alert.windowStart(), alert.windowStart().plusMinutes(WINDOW_MINUTES))));
    }

    public record ImportResult(int accepted, int duplicate, int alertsUpdated) { }
    public record AlertDetails(SshAlert alert, List<SshEvidence> evidence) { }
}
