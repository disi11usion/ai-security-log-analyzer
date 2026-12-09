package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.knowledge.model.Retrieval.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class RankFusion {
    private RankFusion() { }

    static List<Hit> select(List<Hit> vector, List<LexicalHit> lexical, SearchOptions options, int topK) {
        Map<UUID, Ranked> candidates = new LinkedHashMap<>();
        for (int i = 0; i < vector.size(); i++) {
            Hit hit = vector.get(i);
            Ranked candidate = new Ranked(hit);
            candidate.vectorRank = i + 1;
            candidates.put(hit.chunkId(), candidate);
        }
        for (int i = 0; i < lexical.size(); i++) {
            LexicalHit hit = lexical.get(i);
            Ranked candidate = candidates.computeIfAbsent(hit.hit().chunkId(), id -> new Ranked(hit.hit()));
            candidate.lexicalRank = i + 1;
            candidate.terms = hit.matchedTerms();
        }
        var ordered = new ArrayList<>(candidates.values());
        if (options.mode() == Mode.HYBRID) {
            ordered.sort(Comparator.<Ranked>comparingDouble(candidate -> candidate.score(options.rrfK())).reversed()
                    .thenComparing(candidate -> candidate.hit.chunkId().toString()));
        }
        var sources = new HashMap<String, List<Hit>>();
        var selected = new ArrayList<Hit>();
        for (Ranked candidate : ordered) {
            if (candidate.terms < options.minimumTerms()) {
                continue;
            }
            Hit hit = candidate.hit;
            var sameSource = sources.computeIfAbsent(hit.sourceId(), source -> new ArrayList<>());
            if (options.sourceLimit() > 0 && (sameSource.size() == options.sourceLimit()
                    || sameSource.stream().anyMatch(previous -> overlap(previous, hit)))) {
                continue;
            }
            sameSource.add(hit);
            selected.add(hit.withRanking(hit.distance(), new Ranking(candidate.vectorRank, candidate.lexicalRank,
                    options.mode() == Mode.HYBRID ? candidate.score(options.rrfK()) : null, candidate.terms)));
            if (selected.size() == topK) {
                break;
            }
        }
        return List.copyOf(selected);
    }

    private static boolean overlap(Hit left, Hit right) {
        if (!left.versionId().equals(right.versionId())) {
            return false;
        }
        int intersection = Math.min(left.sourceEnd(), right.sourceEnd()) - Math.max(left.sourceStart(), right.sourceStart());
        return intersection * 2 >= Math.min(left.sourceEnd() - left.sourceStart(), right.sourceEnd() - right.sourceStart());
    }

    private static final class Ranked {
        private final Hit hit;
        private Integer vectorRank;
        private Integer lexicalRank;
        private int terms;

        private Ranked(Hit hit) { this.hit = hit; }

        private double score(int k) {
            return reciprocal(vectorRank, k) + reciprocal(lexicalRank, k);
        }

        private static double reciprocal(Integer rank, int k) {
            return rank == null ? 0 : 1.0 / (k + rank);
        }
    }
}
