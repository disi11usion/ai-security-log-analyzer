package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Snapshot;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import org.springframework.stereotype.Component;

@Component
class SecurityQueryBuilder {
    Query build(Snapshot snapshot) {
        DetectionRule rule = DetectionRule.fromCode(snapshot.ruleCode());
        String threat = switch (rule) {
            case SSH_FAILURES, SSH_SPIKE -> "SSH repeated authentication failure brute force login";
            case HTTP_REQUESTS, REQUEST_SPIKE -> "HTTP high request rate request flood traffic baseline rate limiting";
            case HTTP_CLIENT_ERRORS, ERROR_SPIKE -> "HTTP repeated 4xx client error status response";
        };
        String investigation = switch (rule) {
            case SSH_FAILURES, SSH_SPIKE -> "SSH authentication failure authorized maintenance expired credential investigation false positive";
            case HTTP_REQUESTS, REQUEST_SPIKE -> "HTTP traffic spike capacity business activity caching rate investigation false positive";
            case HTTP_CLIENT_ERRORS, ERROR_SPIKE -> "HTTP client error routing deployment configuration investigation false positive";
        };
        if (snapshot.statistics() != null && snapshot.statistics().statusClasses().containsKey(5)) {
            threat += " server errors service availability";
        }
        return new Query(threat + " investigation false positive", investigation);
    }

    record Query(String threat, String investigation) { }
}
