# AI-002A · 用回环服务验证 BGE-M3 向量空间

2026-12-12，基线 `dev@3a9941c`。对应 FR-KB-02～04、NFR-SEC-03、NFR-COST-01 和 AT-05 的接口与隔离部分。目标是让同一篇合成文档在两个空间独立构建和发布，保留回退能力。供应商比较、数据政策和待核事项见 [ADR-001](../adr/ADR-001-AI-Provider-Selection.md)。

## 源码与设计

1. [LocalEmbeddingPort](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/embedding/LocalEmbeddingPort.java) 按空间选择模型。默认仍是 lexical-hash。仅测试启动器设置回环端口，且要求 provider=mock、模型 @cf/baai/bge-m3、修订 fixture-v1、1024 维和 raw-v1 同时匹配。真实向量不能复用这个空间，即使维数相同。
2. [BgeM3EmbeddingModel](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/embedding/BgeM3EmbeddingModel.java) 实现 Spring AI EmbeddingModel。仅向 127.0.0.1 的 /ai/v1/embeddings POST model、input、encoding_format=float。关闭代理和自动跳转，无密钥，连接 1 秒、读取 3 秒，沿用调用器 5 秒等待上限。最多 24 条，响应上限 1 MiB，均为本地工程限制。
3. 适配器检查响应模型、条数、索引类型和向量元素类型。复用 SpringAiEmbeddingAdapter 校验索引唯一性、有限数与非零范数并按输入顺序重排。这样乱序响应也能与分块正确对应。错误不回显正文。
4. 复用 V007 的空间、索引和发布指针。管理员给 reindex 指定 spaceId，READY 后才能尝试 activate。[切换 SQL](../../backend/src/main/resources/sql/knowledge-index/activate.sql) 在目录锁保护下验证旧空间的每个已发布文档在新空间都有足够新的修订。回退也须通过同一检查。旧向量暂时占用空间，换取重建时可读和快速回退。
5. [本机替身](../../backend/scripts/bge_fixture.py) 根据合成词生成两个不同方向的单位向量并倒序返回。它只在一次性向量测试库启用，不向开发库写测试空间。未新增迁移或业务 API。

## 验证与结果

从仓库根目录运行。使用 Java 25、PostgreSQL 19.0、pgvector 1.0.0。

```sh
(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)
python3 backend/scripts/quality-report.py
python3 backend/scripts/check-core.py
```

- 25 个 JUnit 测试通过，无失败或跳过。全后端单测行 467/1637，分支 267/783。离线构建需要已缓存依赖。[模型测试](../../backend/src/test/java/com/aisecurityloganalyzer/knowledge/embedding/BgeM3EmbeddingModelTest.java) 验证字段白名单、乱序、错误模型或维度、超大与畸形响应、禁用和空间不匹配。
- demo、mock-analysis、[vector-retrieval](../../backend/scripts/check-vector-retrieval.py) 三套隔离测试通过，每库 9 条迁移。错误维度索引最终 FAILED、处理数 0，旧结果保持可读。候选未就绪或版本落后返回 409。成功切换后检索命中新索引，回退后结果与原空间一致。
- 429、307 和错误维度的查询均返回 DEPENDENCY_UNAVAILABLE 和空结果，替身未收到重定向请求。索引失败沿用原有受限重试与 INDEXING_FAILED，不记录原始响应。原有 Mock 分析及权限回归通过。
- 仅自审。未运行本次远端 CI、真实出站、真实 Hit@5、计费或性能测试。当前不提供云端地址配置。AI-002C 仍需落实脱敏、令牌上限、授权、预算预留、用量记录及错误分类。不能以本地向量排名推断真实模型效果。

## 独立练习

为同样是 1024 维但预处理版本不同的空间写一条拒绝测试，并证明不会发出 HTTP 请求。

## 面试问题

1. 两个模型维度相同，为什么仍不能混合做余弦检索？
2. 如何防止乱序批量响应把向量写给错误的分块？
3. 为什么不能用候选空间中 READY 任务数量判断是否允许发布？
4. 客户端遇到超时，怎样避免重复请求带来重复费用？

建议提交 `feat(knowledge): verify BGE-M3 embedding and space switching with a loopback fixture`。
