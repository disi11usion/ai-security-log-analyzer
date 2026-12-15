# KB-001A 学习笔记 · RAG 语料、研究证据和引用

## 一条命中应该能追到什么

知识库需要同时回答“这段话从哪里来”“作者实际说了什么”“它能否支持这个结论”。本项目把英文语料分成同行评审论文、官方技术指南和项目调查手册。论文用于方法与实验证据，指南用于规范和安全实践，手册解释本项目的字段、窗口和调查路径。手册会引用论文和指南，并用固定 Git 提交核对规则，三者有不同证据作用。[来源清单](../../datasets/knowledge/manifest.json) · [引用关系](../../datasets/knowledge/citation-map.json)

## 论文怎么筛选

同行评审说明论文经过相应出版流程。预印本可以帮助发现研究，但版本、全文许可和评审状态需要单独核实。DOI 是持久标识，本身不能证明质量、许可或文本版本。JCR 提供按年度发布的期刊引文指标，SJR 衡量期刊所获引文及来源影响，CCF 推荐目录按计算机子领域列出期刊和会议。它们都不能代替对单篇论文的数据、基线、指标、实验设计、限制和可复现性的阅读。[Crossref](https://www.crossref.org/documentation/metadata-plus/) · [JCR](https://clarivate.com/academia-government/scientific-and-academic-research/research-funding-analytics/journal-citation-reports/) · [SCImago](https://www.scimagojr.com/) · [CCF 推荐目录](https://www.ccf.org.cn/Academic_Evaluation/By_category/)

项目评分把相关性、实验设计、出版与评审、可复现性、影响力和时效性分开。影响力无法独立核实的项目保留未知。学术评分和全文授权是两道独立门槛。只检查 DOI 记录也可能漏掉后续更正，需结合版权版本和撤稿信息核查。[评分与排除记录](../../datasets/knowledge/QUALITY_REVIEW.md)

## 原文、格式和许可

开放阅读表示可以访问某个版本，公开再分发和转换取决于该版本的许可。CC BY 要署名并说明变化，CC BY-SA 的改编继续适用相同的许可条件。作者预印本和出版社版本可能有不同许可。PMC JATS 提供明确的正文、表格、公式和参考文献结构，适合无模型转换。转换保留原英文、标示省略的图像资产，并保留原始下载与导入文件的 SHA-256。若图表、注释或附件有独立权利，按具体内容核对。[第三方许可](../../datasets/knowledge/THIRD_PARTY_LICENSES.md) · [转换工具](../../datasets/knowledge/tools/convert_jats.py)

## 避免语料污染

导入清单只纳入有独立来源、经过许可审查的英文正文。按 DOI 和哈希检查重复来源，把书目、许可、评估问答和人工记录与正文分开。论文中的实验结果不能沿用到本项目数据，告警计数也不构成攻击证明。导入文档以后仍是数据，未来的向量检索与模型分析需要另外做出站检查和引用核验。

同一论文分册共享 source ID、DOI 和有序章节范围，不应被算成多篇来源。上传后查看 `CHUNKED`、分块数和原文区间；脚本可以在隔离库对包括 Emoji 和公式的文本逐块回切。日常研究时先运行离线检查，结果与 PostgreSQL 实际验证应分开记录。[验证步骤](../../datasets/knowledge/README.md)

## 怎么比较语料价值

使用 30 组中英文配对问题，在以后分别运行论文、指南、手册和组合语料。按同一来源合并多块结果，再比较 Hit@5、Recall@K、MRR、延迟和重复比例。对某个语料层没有可用相关答案的问题单独统计，亦可用于测试是否有合理的无结果响应。AI-001 再检查引用是否真的支持结论、事实正确性、建议可执行性和无依据结论比例。[独立评估集](../../datasets/evaluation/knowledge-retrieval/README.md)

## 复习题

1. 为什么一篇可以免费下载的 IEEE 论文可能只能进入参考清单？怎样核实同一论文另一版本的许可？
2. 从 4xx 手册选一句事实。追踪它对应的 source ID、原始章节和代码版本。再找出同段中的调查假设。
3. 一篇论文分成四个文件并返回三个相邻分块。计算来源级 Hit@5 时该论文应该算几条？
4. 两组英文查询都命中了，中文只命中一组。除了 Embedding 模型，还应核查哪些语料与标注因素？

## KB-003 和 DATA-001 · 2026-12-15 的联调

- [语料导入器](../../backend/scripts/check-knowledge-corpus.py) 校验登录会话所在的隔离库。全量导入使用 `--index --record-counts`，已包含原始 41 份、QA 追加 2 份和 KB-003 追加 7 份。只有完成内容回切和索引检查后才写入清单。
- [清单](../../datasets/knowledge/manifest.json)中的文件哈希负责匹配来源。用 Java 实测 7 份新文档共 477 块，全部 50 份共 3,623 块。Chrome 搜索 `T1110 Brute Force` 命中 STD-ATTACK-001。单次命中只能确认检索可用，不能推断整体召回率。
- [日志回放](../../backend/scripts/check-public-samples.py) 按每批最多 100 行和稳定的请求键导入。三份样本共生成 13 个 SSH、4 个 HTTP 4xx 和 1 个 HTTP 请求量告警。项目库与演示库分离，来源水位和登录会话也各自独立。

独立练习：用相同查询分别在标准指南和调查手册中检索，检查命中来源和分块位置，解释为何相似内容的排序会变化。

建议提交信息 `docs(knowledge): record KB-003 chunk counts and sample replay verification`
