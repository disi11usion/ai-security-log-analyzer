package com.aisecurityloganalyzer.detection.api;

import com.aisecurityloganalyzer.detection.application.AlertQueryService;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.detection.model.SecurityAlert;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/demo")
class AlertController {

    private final AlertQueryService alerts;

    AlertController(AlertQueryService alerts) {
        this.alerts = alerts;
    }

    @GetMapping("/rules")
    List<DetectionRule.Definition> rules() {
        return Arrays.stream(DetectionRule.values()).map(DetectionRule::definition).toList();
    }

    @GetMapping("/alerts")
    List<SecurityAlert> alerts() {
        return alerts.listRecent();
    }

    @GetMapping("/alerts/{id}")
    ResponseEntity<AlertQueryService.AlertDetails> alert(@PathVariable UUID id,
                                                        @RequestParam(defaultValue = "0") @Min(0) int page,
                                                        @RequestParam(defaultValue = "100") @Min(1) @Max(200) int size) {
        return ResponseEntity.of(alerts.find(id, page, size));
    }
}
