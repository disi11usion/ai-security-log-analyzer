package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.knowledge.model.Retrieval.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RankFusionTest {
    private final UUID version = UUID.randomUUID();

    @Test
    void fusesRanksAndBackfillsDistinctSources() {
        Hit first = hit(1, "one", 0);
        Hit overlapping = hit(2, "one", 10);
        Hit other = hit(3, "two", 0);
        Hit third = hit(4, "three", 0);
        var results = RankFusion.select(List.of(first, overlapping, other),
                List.of(new LexicalHit(other, 3), new LexicalHit(first, 4), new LexicalHit(third, 2)),
                new SearchOptions(Mode.HYBRID, true, 1, 2, 20, 60), 3);
        assertEquals(List.of("one", "two", "three"), results.stream().map(Hit::sourceId).toList());
        assertEquals(1.0 / 61 + 1.0 / 62, results.getFirst().ranking().fusionScore());
        assertTrue(RankFusion.select(List.of(first), List.of(), SearchOptions.QA_DEFAULT, 5).isEmpty());
    }

    @Test
    void resolvesEqualFusionScoresByChunkIdAndRejectsOverlap() {
        Hit first = hit(1, "one", 0);
        Hit second = hit(2, "one", 5);
        Hit third = hit(3, "one", 200);
        var options = new SearchOptions(Mode.HYBRID, true, 2, 0, 20, 60);
        var results = RankFusion.select(List.of(first, second, third), List.of(new LexicalHit(second, 2),
                new LexicalHit(first, 2)), options, 3);
        assertEquals(List.of(first.chunkId(), third.chunkId()), results.stream().map(Hit::chunkId).toList());
    }

    @Test
    void projectsSecurityTermsWithoutConflatingMechanisms() throws Exception {
        var terminology = new SecurityTerminology();
        assertEquals("ssh authentication failure password spraying", terminology.normalize("ＳＳＨ认证失败，密码喷洒", true).terms());
        assertEquals("credential stuffing", terminology.normalize("撞库", true).terms());
        assertEquals("ssh OR token", terminology.normalize("ssh OR -token", false).disjunction());
        assertTrue(terminology.normalize("撞库", false).terms().isEmpty());
    }

    private Hit hit(int id, String source, int start) {
        UUID uuid = new UUID(0,id);
        return new Hit(source, Category.PLAYBOOK, uuid, version, 1, uuid, uuid, 1, "title", "source", "CC0",
                List.of(), "fixture", start, start + 100, .25, null);
    }
}
