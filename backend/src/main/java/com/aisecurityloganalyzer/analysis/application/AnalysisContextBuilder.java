package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.knowledge.application.KnowledgeCitationAccess;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.Hit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Set;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Component
class AnalysisContextBuilder {
    static final int EXCERPT_LIMIT = 700;
    static final int TOTAL_LIMIT = 2500;
    static final int MAX_EXCERPTS = 5;
    private final KnowledgeCitationAccess citationAccess;

    AnalysisContextBuilder(KnowledgeCitationAccess citationAccess) {
        this.citationAccess = citationAccess;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    Prepared build(Snapshot snapshot, List<Hit> candidates) {
        var eligible = new HashMap<UUID, Set<UUID>>();
        candidates.stream().collect(Collectors.groupingBy(Hit::indexId)).forEach((index, hits) ->
                eligible.put(index, citationAccess.currentChunks(index, hits.stream().map(Hit::chunkId).toList())));
        return prepare(snapshot, candidates, hit -> eligible.getOrDefault(hit.indexId(), Set.of()).contains(hit.chunkId()));
    }

    static Prepared prepare(Snapshot snapshot, List<Hit> candidates, Predicate<Hit> accepted) {
        var excerpts = new ArrayList<AnalysisModel.KnowledgeExcerpt>();
        var citations = new ArrayList<ContextCitation>();
        int remaining = TOTAL_LIMIT;
        for (Hit hit : candidates) {
            if (!accepted.test(hit) || excerpts.size() == MAX_EXCERPTS || remaining == 0) {
                continue;
            }
            int points = hit.content().codePointCount(0, hit.content().length());
            if (points != hit.sourceEnd() - hit.sourceStart() || points == 0) {
                continue;
            }
            int length = Math.min(points, Math.min(EXCERPT_LIMIT, remaining));
            String alias = "K" + (excerpts.size() + 1);
            excerpts.add(new AnalysisModel.KnowledgeExcerpt(alias, hit.category(), truncate(hit.title(), 140),
                    hit.headingPath().stream().limit(4).map(heading -> truncate(heading, 100)).toList(),
                    truncate(hit.content(), length)));
            citations.add(new ContextCitation(new Citation(alias, hit.sourceId(), hit.documentId(), hit.versionId(), hit.chunkId(),
                    hit.indexId(), hit.publicationRevision(), hit.sourceStart(), hit.sourceStart() + length),
                    hit.sourceEnd(), length < points));
            remaining -= length;
        }
        var limits = new ArrayList<String>();
        DetectionRule rule = DetectionRule.fromCode(snapshot.ruleCode());
        if (rule == DetectionRule.SSH_FAILURES || rule == DetectionRule.SSH_SPIKE) {
            limits.add("当前告警证据没有可核验的账号或登录会话关联，无法确认攻击是否成功。");
        }
        if (snapshot.statistics() != null && snapshot.hitCount() != snapshot.statistics().observedCount()) {
            limits.add("已记录的告警命中数与当前可读取的事件数不同，窗口统计仅反映当前可读事件。");
        }
        if (snapshot.sampled()) {
            limits.add("窗口统计基于所有当前合格事件，日志证据列表是最多 20 条的时间与状态分层样本。");
        }
        if (candidates.size() > citations.size() || citations.stream().anyMatch(ContextCitation::truncated)) {
            limits.add("知识候选因资格或上下文预算被省略或截短。");
        }
        if (excerpts.isEmpty()) {
            limits.add("没有可引用的知识片段，本次仅使用告警证据。");
        }
        var events = snapshot.events().stream().map(e -> new AnalysisModel.ObservedEvent(e.alias(), e.statusClass())).toList();
        return new Prepared(new AnalysisModel.Input(rule, snapshot.hitCount(), snapshot.windowMinutes(), events,
                List.copyOf(excerpts), snapshot.sampled(), snapshot.statistics(), List.copyOf(limits)), List.copyOf(citations));
    }

    private static String truncate(String text, int maximum) {
        return text.substring(0, text.offsetByCodePoints(0, Math.min(text.codePointCount(0, text.length()), maximum)));
    }

    record Prepared(AnalysisModel.Input input, List<ContextCitation> citations) { }
}
