# LOG-002 学习笔记 · 内置规则、固定窗口与证据

## 把规则定义与写入流程分开

项目采用配置化的枚举表达有限的规则策略。每条规则声明事件类型、可选状态范围、UTC 窗口长度、阈值与严重度。批次编排以同样方式遍历这些定义，不需要为每条规则新增一条导入流程。当前内置规则固定在代码中，便于逐项核对。[规则定义](../../backend/src/main/java/com/aisecurityloganalyzer/detection/model/DetectionRule.java)

以一条 404 为例。它属于 HTTP 请求，也落在 400–499，因此可能影响流量和 4xx 两条规则。先用 `ON CONFLICT DO NOTHING RETURNING` 入库一次，只有新增事件才贡献受影响的规则窗口。使用数据库返回的标准 IP 和实际存储的时间构造分组，避免 IPv6 不同写法或时间精度造成同组重复重算。[写入服务](../../backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java) · [SQL](../../backend/src/main/resources/sql/event/insert-event.sql)

## 固定 UTC 窗口怎么计数

把事件时间换算成 UTC epoch 秒，除以窗口长度并向下取整，就得到窗口起点。SQL 以 `>= start` 与 `< end` 过滤。比如 07:04:59 属于 07:00 起的 5 分钟窗，07:05:00 属于下一个。相同来源和 IP 才共同计数。由于这是固定窗口，横跨边界的活动可能被拆开。

事务从来源行锁开始，随后入库并扫描受影响窗口。按实际入库的行重算 `count(*)`，达到阈值后按来源、IP、规则、窗口起点的唯一键执行 upsert。两个同源批次会依次看到前一个已提交的事件，避免并发时各自漏算。历史样本可回填，当前不应用迟到截止线。[窗口 SQL](../../backend/src/main/resources/sql/event/in-rule-window.sql) · [阈值与冲突更新](../../backend/src/main/resources/sql/alert/threshold-and-conflict.sql)

## 证据为什么要和计数共用条件

按 `(source_id, event_type, source_ip, event_time)` 查出的只是基本窗口。若 4xx 告警的证据查询漏掉状态限制，就会显示同窗的 2xx 等无关记录。计数和证据复用同一个 SQL 片段及状态范围，窗口之外的记录不会混入。告警详情的 `REPEATABLE_READ` 保证单次请求中的命中总数和证据读到同一快照。

详情使用事件时间和 ID 排序，默认 100 条/页，`hasNext` 指示还有证据。120 命中可翻页查看全部记录。不同页请求之间若有新的历史事件入库，OFFSET 页边界可能变化，调查时可从首页刷新。60,000 条合成数据的执行计划显示既有检测索引支持窗口范围与排序。[检测 Repository](../../backend/src/main/java/com/aisecurityloganalyzer/detection/repository/DetectionRepository.java) · [实测执行计划](../DATABASE.md#http-事件与规则查询)

## 复习练习

1. 用两批构造 119 和 120 的边界，让最后一条 404 同时触发两条规则。用日志事件 ID 确认它只存了一次。
2. 把一条记录从窗口末秒移到下个窗口首秒，再使用另一个源 IP 导入。分别预测三个分组中的计数。
3. 解释为什么要对来源加锁，以及为什么仅依靠告警唯一键不足以防并发漏报。运行现有 SSH 回归和 `check-nginx.py` 对照并发断言。[SSH 回归](../../backend/scripts/check-demo.py) · [多规则集成验证](../../backend/scripts/check-nginx.py)
