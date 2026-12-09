# 告警证据采样

[AnalysisEvidenceBuilder](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisEvidenceBuilder.java) 在同一窗口快照读取统计和样本。[聚合 SQL](../../backend/src/main/resources/sql/event/window-analysis-stats.sql) 计算当前可读次数、首尾时间、分钟、状态码和 HTTP 方法。[采样 SQL](../../backend/src/main/resources/sql/event/window-analysis-sample.sql) 优先保留首尾，然后按分钟和状态等级轮选。同一时间用 UUID 排序。上限 20 条，遗漏数量写入快照。

旧版 JSONB 保留原语义，新增快照使用 v2 和采样策略 v1。SHA-256 对该版本规范序列化结果计算。有迟到日志时，重新分析可能得到新指纹。运行 [Python 夹具评估](../../backend/scripts/evaluate-qa-analysis.py) 核对聚合和采样。复习题：告警命中数与现存窗口记录不一致时，如何解释？
