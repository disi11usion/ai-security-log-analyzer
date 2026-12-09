package com.aisecurityloganalyzer.detection.application;

import com.aisecurityloganalyzer.detection.model.AlertEvidence;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.detection.model.SecurityAlert;
import com.aisecurityloganalyzer.detection.model.WindowEvidence;
import com.aisecurityloganalyzer.detection.repository.DetectionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AlertQueryService {

    private final DetectionRepository alerts;

    AlertQueryService(DetectionRepository alerts) {
        this.alerts = alerts;
    }

    public List<SecurityAlert> listRecent() {
        return alerts.listRecent();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<AlertDetails> find(UUID id, int page, int size) {
        long offset = (long) page * size;
        return alerts.findById(id).map(stored -> {
            SecurityAlert alert = stored.alert();
            DetectionRule rule = DetectionRule.fromCode(alert.ruleCode());
            List<AlertEvidence> evidence = alerts.listEvidence(stored, rule, size, offset);
            return new AlertDetails(alert, evidence, page, size, offset + evidence.size() < alert.hitCount());
        });
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<WindowEvidence> analyzeWindow(UUID id, int sampleSize) {
        return alerts.findById(id).map(stored -> alerts.analyzeWindow(stored,
                DetectionRule.fromCode(stored.alert().ruleCode()), sampleSize));
    }

    public record AlertDetails(SecurityAlert alert, List<AlertEvidence> evidence, int page, int size, boolean hasNext) { }
}
