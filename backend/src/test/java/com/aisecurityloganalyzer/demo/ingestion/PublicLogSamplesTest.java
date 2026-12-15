package com.aisecurityloganalyzer.demo.ingestion;

import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.log.model.SecurityEvent;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Replays the committed datasets/logs samples through the production parsers and the fixed rule
 * definitions. This pins parser coverage and the expected alert windows without a database; the
 * HTTP and detection-queue path is covered separately by the check-*.py scripts.
 */
class PublicLogSamplesTest {

    private static final Path SAMPLES = Path.of(System.getProperty("user.dir"), "..", "datasets", "logs");

    private record Parsed(List<SecurityEvent> events, int rejected) { }

    private static Parsed parse(String file, Function<String, SecurityEvent> parser) throws IOException {
        var events = new ArrayList<SecurityEvent>();
        int rejected = 0;
        for (String line : Files.readAllLines(SAMPLES.resolve(file), StandardCharsets.UTF_8)) {
            if (line.isBlank()) continue;
            try {
                events.add(parser.apply(line));
            } catch (IllegalArgumentException unsupported) {
                rejected++;
            }
        }
        return new Parsed(events, rejected);
    }

    /** Returns "ip window-start" to event count, only for windows at or above the rule threshold. */
    private static Map<String, Long> alerts(List<SecurityEvent> events, DetectionRule rule) {
        var counts = new TreeMap<String, Long>();
        events.stream().filter(rule::matches)
                .forEach(e -> counts.merge(e.sourceIp() + " " + rule.windowStart(e.eventTime()), 1L, Long::sum));
        counts.values().removeIf(count -> count < rule.definition().threshold());
        return counts;
    }

    @Test
    void loghubOpenSshSampleTriggersSshFailureRuleOnlyForBurstWindows() throws IOException {
        var parsed = parse("loghub-openssh/openssh-2k.sanitized.log",
                line -> SshTextParser.parse(line, 2025, ZoneId.of("Asia/Shanghai")));

        assertEquals(518, parsed.events().size());
        // Session, PAM, disconnect and "Failed none" lines are outside the supported SSH grammar.
        assertEquals(1482, parsed.rejected());
        assertEquals(1, parsed.events().stream().filter(e -> e.type() == SecurityEvent.Type.AUTH_SUCCESS).count());
        assertEquals(new TreeMap<>(Map.ofEntries(
                Map.entry("203.0.113.6 2025-12-09T23:25Z", 26L),
                Map.entry("203.0.113.7 2025-12-09T23:30Z", 7L),
                Map.entry("203.0.113.15 2025-12-10T00:25Z", 15L),
                Map.entry("203.0.113.19 2025-12-10T01:05Z", 6L),
                Map.entry("203.0.113.19 2025-12-10T01:10Z", 11L),
                Map.entry("203.0.113.20 2025-12-10T01:10Z", 30L),
                Map.entry("203.0.113.20 2025-12-10T03:00Z", 16L),
                Map.entry("203.0.113.21 2025-12-10T01:10Z", 25L),
                Map.entry("203.0.113.21 2025-12-10T01:15Z", 54L),
                Map.entry("203.0.113.27 2025-12-10T02:10Z", 6L),
                Map.entry("203.0.113.30 2025-12-10T02:50Z", 16L),
                Map.entry("203.0.113.30 2025-12-10T02:55Z", 141L),
                Map.entry("203.0.113.30 2025-12-10T03:00Z", 129L))),
                alerts(parsed.events(), DetectionRule.SSH_FAILURES));
    }

    @Test
    void elasticNginxSampleTriggersClientErrorRuleIncludingExactThreshold() throws IOException {
        var parsed = parse("elastic-nginx/nginx-access-1200.sanitized.log", NginxCombinedParser::parse);

        assertEquals(1200, parsed.events().size());
        assertEquals(0, parsed.rejected());
        assertEquals(Map.of(), alerts(parsed.events(), DetectionRule.HTTP_REQUESTS));
        assertEquals(new TreeMap<>(Map.of(
                "203.0.113.28 2015-05-30T00:05Z", 30L,
                "203.0.113.3 2015-05-30T03:05Z", 22L,
                "203.0.113.3 2015-05-30T06:05Z", 28L,
                "203.0.113.103 2015-05-30T05:05Z", 20L)),
                alerts(parsed.events(), DetectionRule.HTTP_CLIENT_ERRORS));
    }

    @Test
    void syntheticFloodCoversRequestRateThresholdAndFixedWindowBoundary() throws IOException {
        var parsed = parse("synthetic/nginx-request-flood.log", NginxCombinedParser::parse);

        assertEquals(409, parsed.events().size());
        assertEquals(0, parsed.rejected());
        // 192.0.2.20 sends 119 requests (one below threshold); 192.0.2.30 sends 140 in 20 s split 70/70
        // across a minute boundary, which fixed windows deliberately do not merge.
        assertEquals(Map.of("192.0.2.10 2026-12-10T08:00Z", 150L), alerts(parsed.events(), DetectionRule.HTTP_REQUESTS));
        assertEquals(Map.of(), alerts(parsed.events(), DetectionRule.HTTP_CLIENT_ERRORS));
    }
}
