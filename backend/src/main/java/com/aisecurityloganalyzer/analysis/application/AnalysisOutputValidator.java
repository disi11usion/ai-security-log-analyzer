package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Output;
import com.aisecurityloganalyzer.analysis.model.Analysis.Reference;
import com.aisecurityloganalyzer.analysis.model.Analysis.Severity;
import com.aisecurityloganalyzer.analysis.model.Analysis.Snapshot;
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
            "recommendedInvestigationSteps", "recommendedMitigations", "limitations", "claims");
    private final JsonMapper json = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    Output validate(String raw, Snapshot snapshot, AnalysisModel.Input context) {
        Set<String> logs = context.events().stream().map(AnalysisModel.ObservedEvent::alias).collect(java.util.stream.Collectors.toSet());
        Set<String> knowledge = context.knowledge().stream().map(AnalysisModel.KnowledgeExcerpt::alias).collect(java.util.stream.Collectors.toSet());
        require(snapshot.events().stream().allMatch(event -> !event.time().isBefore(snapshot.windowStart())
                && event.time().isBefore(snapshot.windowStart().plusMinutes(snapshot.windowMinutes()))));
        require(raw != null && raw.length() <= 24_000);
        try {
            JsonNode root = json.readTree(raw);
            if (!root.isObject() || !Set.copyOf(root.propertyNames()).equals(FIELDS)) {
                throw new InvalidOutput(Check.FIELDS, FieldMismatch.describe(root, FIELDS));
            }
            text(root.path("summary"), 2000);
            text(root.path("suspectedThreatType"), 500);
            text(root.path("assessedSeverity"), 20);
            require(java.util.Arrays.stream(Severity.values())
                    .anyMatch(severity -> severity.name().equals(root.path("assessedSeverity").asString())), Check.SEVERITY);
            for (String field : TEXT_LISTS) {
                JsonNode list = root.path(field);
                require(list.isArray() && !list.isEmpty() && list.size() <= 10);
                list.forEach(value -> text(value, 500));
            }
            referenceShape(root.path("evidence"), 1, 20);
            referenceShape(root.path("knowledgeReferences"), 0, 10);
            claimShape(root.path("claims"), snapshot, context);
            Output output = json.treeToValue(root, Output.class);
            references(output.evidence(), logs);
            references(output.knowledgeReferences(), knowledge);
            var hypothesis = output.claims().hypothesis();
            require(new HashSet<>(hypothesis.logAliases()).equals(aliases(output.evidence())), Check.ALIAS_MATCH);
            require(new HashSet<>(hypothesis.knowledgeAliases()).equals(aliases(output.knowledgeReferences())), Check.ALIAS_MATCH);
            require(output.limitations().containsAll(context.limitations()), Check.LIMITATIONS);
            return output;
        } catch (tools.jackson.core.JacksonException malformed) {
            throw new InvalidOutput(Check.JSON);
        }
    }

    private static void claimShape(JsonNode claims, Snapshot snapshot, AnalysisModel.Input context) {
        require(fields(claims, "observed", "hypothesis"), Check.CLAIMS);
        JsonNode observed = claims.path("observed");
        require(fields(observed, "alertHits", "observedEvents", "sampleSize", "windowMinutes", "evidenceAlias"), Check.OBSERVED);
        exactNumber(observed.path("alertHits"), snapshot.hitCount());
        exactNumber(observed.path("observedEvents"), context.observedCount());
        exactNumber(observed.path("sampleSize"), snapshot.events().size());
        exactNumber(observed.path("windowMinutes"), snapshot.windowMinutes());
        require(observed.path("evidenceAlias").isString() && "WINDOW".equals(observed.path("evidenceAlias").asString()), Check.OBSERVED);
        JsonNode hypothesis = claims.path("hypothesis");
        require(fields(hypothesis, "description", "status", "logAliases", "knowledgeAliases"), Check.HYPOTHESIS);
        text(hypothesis.path("description"), 500);
        require(hypothesis.path("status").isString() && "UNCONFIRMED".equals(hypothesis.path("status").asString()), Check.HYPOTHESIS);
        aliasShape(hypothesis.path("logAliases"), 1, 20);
        aliasShape(hypothesis.path("knowledgeAliases"), 0, 10);
    }

    private static Set<String> aliases(List<Reference> refs) {
        return refs.stream().map(Reference::alias).collect(java.util.stream.Collectors.toSet());
    }

    private static boolean fields(JsonNode node, String... expected) {
        return node.isObject() && Set.copyOf(node.propertyNames()).equals(Set.of(expected));
    }

    private static void exactNumber(JsonNode node, long expected) {
        require(node.isIntegralNumber() && node.canConvertToLong() && node.asLong() == expected, Check.OBSERVED);
    }

    private static void aliasShape(JsonNode array, int min, int max) {
        require(array.isArray() && array.size() >= min && array.size() <= max);
        var seen = new HashSet<String>();
        for (JsonNode alias : array) {
            text(alias, 12);
            require(seen.add(alias.asString()));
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
            require(allowed.contains(reference.alias()) && unique.add(reference.alias()), Check.REFERENCE);
        }
    }

    private static void require(boolean condition) {
        require(condition, Check.SHAPE);
    }

    private static void require(boolean condition, Check check) {
        if (!condition) throw new InvalidOutput(check);
    }

    enum Check { JSON, FIELDS, SHAPE, SEVERITY, CLAIMS, OBSERVED, HYPOTHESIS, REFERENCE, ALIAS_MATCH, LIMITATIONS }

    // Only local contract names can reach diagnostics. Never retain unknown keys or values.
    record FieldMismatch(boolean object, boolean templateWrapper, List<String> missing, int extraCount) {
        static FieldMismatch describe(JsonNode root, Set<String> expected) {
            var missing = expected.stream().filter(key -> !root.has(key)).sorted().toList();
            int extra = root.isObject() ? root.size() - (expected.size() - missing.size()) : 0;
            return new FieldMismatch(root.isObject(), root.size() == 1 && root.path("template").isObject(), missing, extra);
        }
    }

    static final class InvalidOutput extends RuntimeException {
        final Check check;
        final FieldMismatch fields;
        InvalidOutput() { this(Check.SHAPE); }
        InvalidOutput(Check check) { this(check, null); }
        private InvalidOutput(Check check, FieldMismatch fields) {
            this.check = check;
            this.fields = fields;
        }
    }
}
