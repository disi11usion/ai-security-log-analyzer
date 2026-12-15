package com.aisecurityloganalyzer.analysis.model;

import com.aisecurityloganalyzer.detection.model.DetectionRule;
import jakarta.validation.constraints.*;

public record AnalysisPolicy(@Positive long version, @NotNull Boolean enabled,
                             @NotNull Boolean ssh, @NotNull Boolean requests, @NotNull Boolean errors,
                             @NotNull @Pattern(regexp="HIGH|MEDIUM") String minimumSeverity,
                             @NotNull @Min(0) @Max(86400) Integer cooldownSeconds,
                             @NotNull @Min(1) @Max(10000) Integer minHitIncrease,
                             @NotNull @Min(1) @Max(60) Integer perMinute,
                             @NotNull @Min(0) @Max(10000) Integer dailyLimit, Provider provider) {
    public AnalysisPolicy {
        if (provider == null) provider = Provider.MOCK;
    }
    public boolean accepts(DetectionRule rule) {
        if (!enabled || ("HIGH".equals(minimumSeverity) && !"HIGH".equals(rule.definition().severity()))) return false;
        return switch (rule) {
            case SSH_FAILURES, SSH_SPIKE -> ssh;
            case HTTP_REQUESTS, REQUEST_SPIKE -> requests;
            case HTTP_CLIENT_ERRORS, ERROR_SPIKE -> errors;
        };
    }
}
