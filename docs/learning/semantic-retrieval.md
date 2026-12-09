# KB-002 学习笔记 · 向量索引与检索

## 一段文字如何变成候选证据

1. 管理员上传 Markdown 或 TXT。KB-001 保存不可变版本、稳定的分块 ID 和 Unicode 码点区间 `[start, end)`。
2. 管理员请求构建索引。[VectorIndexService](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/application/VectorIndexService.java) 校验最新版本和空间后登记任务。相同文档、版本、空间与发布修订共用一个任务，HTTP 通过 `202` 和 `Location` 返回进度地址。
3. [VectorIndexWorker](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/application/VectorIndexWorker.java) 按批调用 [EmbeddingPort](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/embedding/EmbeddingPort.java)。Spring AI 适配器根据返回的序号对齐结果，写入前校验维度、有限值和范数。
4. [IndexTransactions](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/application/IndexTransactions.java) 在事务内提交每批向量。全量完成后复核文档修订、版本和租约，再切换发布指针。旧构建的部分数据可以留作续跑，查询只会读到已发布的数据。
5. [KnowledgeRetrieval](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/application/KnowledgeRetrieval.java) 是 AI-001 可直接注入的 Java 接口。[VectorSearchSnapshot](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/application/VectorSearchSnapshot.java) 在一致的数据库快照中复核活动空间与授权，再读取候选。结果保留来源 ID、文档、版本、分块、原文定位和发布修订。

## 为什么有模型空间、租约和发布指针

向量维度相同也不代表坐标意义相同。模型空间把供应商、模型、修订、维度、距离和预处理绑定在一起。更换模型时先在独立空间构建索引，通过覆盖校验后切换活动空间。查询在生成查询向量后复核空间，避免向量计算期间遇到切换。

数据库租约用于回收崩溃工作器留下的任务。认领和写入都核对任务所有权，新的工作器可以续跑已保存的批次。Embedding 在事务外运行，调用模型期间不会长时间持有数据库锁。发布指针提供完整的读取边界，新索引失败时，旧的有效发布仍可用于调查。文档撤回和权限变化另外由读路径校验。

## 在 SQL 中比较向量

[search.sql](../../backend/src/main/resources/sql/knowledge-index/search.sql) 先约束活动空间、发布状态、权限和语料类别，再用 pgvector 的 `<=>` 求余弦距离。余弦相似度是两向量点积除以两个范数的乘积，余弦距离为 `1 - 相似度`，越小越靠前。距离相同以分块 UUID 打破并列。精确排序便于验证小规模数据的排序和授权行为。距离仅描述向量的接近程度。

Mock 用英文字词和中文字符特征构造 256 维向量。它可以重复验证跨批次向量写入、排序和来源追溯。真实模型的输入限制以 Tokenizer 的 Token 数量计量，分块的码点长度和 HTTP 查询的 Java 字符计数只是应用侧的不同边界。真实文档、查询出站及计费预留依 [ADR-004](../adr/ADR-004-Cloud-AI-Egress-and-Usage-Ledger.md) 接入。本地 Mock 不需要 API 密钥。

## 本地验证和阅读结果

运行 `cd backend && ./mvnw package`，然后用打包后的后端连接开发库，进入「知识库」上传自己的样本并构建索引。在查询框使用样本文字检查候选出处，观察撤回后结果变化。数据库集成和评估脚本用隔离库运行，具体步骤和实测记录见[开发进度](../PROGRESS.md#kb-002--embedding-与语义检索)。

评估脚本使用同一批中英文配对问题，按源 ID 去重，避免同一篇论文的多个 chunk 重复增加命中数。Hit@5 表示前五块对应的来源中至少一项相关的比例，Recall@5 是被返回的已标注相关来源占比，MRR@5 是第一个相关来源排名倒数的均值。语料类别过滤后没有正例的问题不计入该类别质量指标。p95 表示约 95% 的本地请求耗时不超过该值。

## 复习题

1. 如果新旧模型的维数都是 1,536，向量仍需隔离的原因是什么？
2. 工作器保存第一个批次后进程退出，租约、任务状态和发布指针如何共同保证结果一致？
3. 两个来自同一篇论文的块进入前五时，为什么不能算作两个相关来源？
4. 如果撤回发生在查询向量计算与 SQL 查询之间，哪一层防止返回撤回的正文？
