# QA-001 检索与 RAG 质量研究

| 文献 | 方法和实验条件 | 本项目采用的做法与边界 |
|---|---|---|
| Cormack、Clarke、Büttcher，SIGIR 2009，Reciprocal Rank Fusion | 在 TREC 检索运行结果上融合不同排序，利用排名倒数求和 | 两路输入的量纲不同，用 RRF 比较顺位。k=60 是起点，本地另测 k=10 和候选池宽度。原研究无法证明小型安全语料同样受益。[SIGIR 书目与 DOI](https://dblp.org/rec/conf/sigir/CormackCB09.html) |
| Thakur 等，NeurIPS 2021，BEIR | 在 18 个数据集比较 10 种检索架构的零样本迁移，关键词检索表现稳健 | 保留词项基线，按语料层及语言分开报告，另留未参与调参的场景。公开一般检索任务的分数无法代替实际安全调查评估。[作者论文](https://arxiv.org/abs/2104.08663) |
| Gao 等，EMNLP 2023，ALCE | 开放式问答中分别评价流畅性、答案正确性和引用质量，并区分引用支持与覆盖 | 分开记录来源归属、关键结论覆盖和语义支持。本阶段自动检查有界别名和确定性事实，正文是否支持断言仍需人工核对。[ACL Anthology](https://aclanthology.org/2023.emnlp-main.398/) |
| Es 等，EACL 2024，RAGAs | 用模型评分上下文、答案相关性和忠实度，减少对人工标准答案的依赖 | 采用维度拆分和离线记录格式。当前缺少获批评估模型，对抗语料还可能干扰评分者。[ACL Anthology](https://aclanthology.org/2024.eacl-demo.16/) |
| Saad-Falcon 等，NAACL 2024，ARES | 多任务评估结合合成训练样本、轻量评判模型和少量人工标签 | 后续用独立人工样本校准自动评估。本阶段没有训练评判器，样本量不足以复现论文评判性能。[ACL Anthology](https://aclanthology.org/2024.naacl-long.20/) |
| Lewis 等，NeurIPS 2020，RAG | 将参数记忆与可替换外部索引结合，在知识密集型任务中衡量生成质量 | 独立评估检索和生成，保留索引知识的版本和区间。向量排名质量、引用存在及生成忠实度需要分别验证。[作者论文](https://arxiv.org/abs/2005.11401) |
| Robertson、Zaragoza，FnT IR 2009，BM25 and Beyond | 概率相关框架讨论词项频率、逆文档频率与长度归一化 | 说明朴素词频的限制。V009 使用 PostgreSQL 覆盖密度与字段权重，本次未引入 BM25 或独立检索服务。[出版社 DOI](https://doi.org/10.1561/1500000019) |

系统设计论文仅用于设计。新增八份安全候选的用途、许可和适用限制见[语料质量审查](../../datasets/knowledge/QUALITY_REVIEW.md)。两份新增 CC BY 4.0 手册是项目原创，关联的官方全文维持 reference-only。手册区分官方定义、项目可观测量和待验证假设。

websearch_to_tsquery 的输入由受限词项和代码生成的 OR 组成。ts_rank_cd 根据位置和覆盖密度排序。english 配置归并英语词形并保留常用缩写，中文词典映射由人工条目控制。词典无法覆盖任意中英文语义表达。[检索控制官方文档](https://www.postgresql.org/docs/18/textsearch-controls.html) · [字典官方文档](https://www.postgresql.org/docs/18/textsearch-dictionaries.html)
