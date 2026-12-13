package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Severity;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static com.aisecurityloganalyzer.analysis.application.CloudflareChatProbe.Rejected;

final class ModelAssessmentValidator {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
    private static final Set<String> FIELDS = Arrays.stream(ModelAssessment.class.getRecordComponents())
            .map(java.lang.reflect.RecordComponent::getName).collect(Collectors.toUnmodifiableSet());

    static ModelAssessment validate(String content, AnalysisModel.Input input) {
        if (content == null || content.isBlank()) throw new Rejected("MODEL", "INVALID_JSON");
        if (content.length() > 24000) throw new Rejected("MODEL", "INVALID_SHAPE");
        try {
            var node = JSON.readTree(content);
            if (!node.isObject() || !FIELDS.equals(Set.copyOf(node.propertyNames()))) {
                throw new Rejected("MODEL", "INVALID_FIELDS", AnalysisOutputValidator.FieldMismatch.describe(node, FIELDS));
            }
            for (String field : FIELDS) {
                var value = node.path(field);
                int limit = switch (field) {
                    case "summary" -> 2000;
                    case "evidenceAlias" -> 12;
                    case "assessedSeverity" -> 20;
                    default -> 500;
                };
                if (!value.isString() || value.asString().isBlank() || value.asString().length() > limit
                        || value.asString().indexOf(0) >= 0) throw new Rejected("MODEL", "INVALID_SHAPE");
            }
            if (Arrays.stream(Severity.values()).noneMatch(s -> s.name().equals(node.get("assessedSeverity").asString()))) {
                throw new Rejected("MODEL", "INVALID_SEVERITY");
            }
            var result = JSON.treeToValue(node, ModelAssessment.class);
            if (input.events().stream().noneMatch(e -> e.alias().equals(result.evidenceAlias()))) {
                throw new Rejected("MODEL", "INVALID_REFERENCE");
            }
            return result;
        } catch (JacksonException malformed) {
            throw new Rejected("MODEL", "INVALID_JSON");
        }
    }
}
