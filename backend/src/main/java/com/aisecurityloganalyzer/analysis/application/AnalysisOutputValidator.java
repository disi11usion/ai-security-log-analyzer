package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Output;
import com.aisecurityloganalyzer.analysis.model.Analysis.Reference;
import com.aisecurityloganalyzer.analysis.model.Analysis.Severity;
import org.springframework.stereotype.Component;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
class AnalysisOutputValidator {
    private static final Set<String> TEXT_LISTS = Set.of("alternativeExplanations", "falsePositiveConsiderations",
            "recommendedInvestigationSteps", "recommendedMitigations", "limitations");
    private static final Set<String> FIELDS = Set.of("summary", "suspectedThreatType", "assessedSeverity", "evidence",
            "knowledgeReferences", "alternativeExplanations", "falsePositiveConsiderations",
            "recommendedInvestigationSteps", "recommendedMitigations", "limitations");
    private final JsonMapper json = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    Output validate(String raw, Set<String> logs, Set<String> knowledge) {
        require(raw != null && raw.length() <= 24_000);
        try {
            JsonNode root = json.readTree(raw);
            require(root.isObject() && Set.copyOf(root.propertyNames()).equals(FIELDS));
            text(root.path("summary"), 2000);
            text(root.path("suspectedThreatType"), 500);
            text(root.path("assessedSeverity"), 20);
            require(java.util.Arrays.stream(Severity.values())
                    .anyMatch(severity -> severity.name().equals(root.path("assessedSeverity").asString())));
            for (String field : TEXT_LISTS) {
                JsonNode list = root.path(field);
                require(list.isArray() && !list.isEmpty() && list.size() <= 10);
                list.forEach(value -> text(value, 500));
            }
            referenceShape(root.path("evidence"), 1, 20);
            referenceShape(root.path("knowledgeReferences"), 0, 10);
            Output output = json.treeToValue(root, Output.class);
            references(output.evidence(), logs);
            references(output.knowledgeReferences(), knowledge);
            return output;
        } catch (tools.jackson.core.JacksonException malformed) {
            throw new InvalidOutput();
        }
    }

    private static void referenceShape(JsonNode array, int min, int max) {
        require(array.isArray() && array.size() >= min && array.size() <= max);
        for (JsonNode value : array) {
            require(value.isObject() && Set.copyOf(value.propertyNames()).equals(Set.of("alias", "reason")));
            text(value.path("alias"), 12);
            text(value.path("reason"), 500);
        }
    }

    private static void text(JsonNode value, int max) {
        require(value.isString() && !value.asString().isBlank() && value.asString().length() <= max
                && value.asString().indexOf('\0') < 0);
    }

    private static void references(List<Reference> references, Set<String> allowed) {
        var unique = new HashSet<String>();
        for (Reference reference : references) {
            require(allowed.contains(reference.alias()) && unique.add(reference.alias()));
        }
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new InvalidOutput();
        }
    }

    static final class InvalidOutput extends RuntimeException { }
}
