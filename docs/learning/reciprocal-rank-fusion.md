# Reciprocal Rank Fusion

RRF 把每路排名转换为 1/(k+r)，同一分块若两路均命中则求和。向量余弦和全文覆盖密度量纲不同，RRF 以两者的顺位为输入。

[RankFusion](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/application/RankFusion.java) 按分块 UUID 合并，同分以稳定 ID 打破。过滤后继续扫描候选池，按来源限制和版本内重叠取候选。开发集比较 10 与 60 的平滑项，以及每路 20 与 40 个候选。[实验报告](../evaluation/qa-001-results.md)

使用 ./mvnw -Dtest=RankFusionTest test 检查并列。复习题：手算向量第 1、全文第 2 的分块，解释为什么先取 Top-5 再按来源去重可能返回少于五个来源。
