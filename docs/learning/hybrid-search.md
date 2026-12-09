# 混合检索

[VectorSearchSnapshot](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/application/VectorSearchSnapshot.java) 在可重复读事务中确认认证版本和活动模型空间。两路候选使用相同发布边界，先过滤可见性再取前 K。向量分支复用 pgvector 精确余弦，[全文 SQL](../../backend/src/main/resources/sql/knowledge-index/search-lexical.sql) 使用 @@ 和 ts_rank_cd。V009 把标题、标题路径和正文写入加权 tsvector 并建立 GIN。

[SecurityTerminology](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/application/SecurityTerminology.java) 将常见中文术语映射为英文词项。撞库和密码喷洒有不同映射。词典来源为 MITRE ATT&CK 机制分类、HTTP 标准及项目调查术语，以 security-terms-v1.tsv 管理。

在知识库用三种模式查询同一中英混合表达，核对原文定位和语料筛选，用 [Python 评估](../../backend/scripts/evaluate-qa-retrieval.py) 比较四种语料范围。复习题：为什么覆盖密度排序不能称为 BM25？全文检索怎样执行撤回限制？
