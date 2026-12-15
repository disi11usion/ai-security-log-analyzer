# ANO-001A · 如何复算一个窗口的 Z-Score

2026-12-15 · 对应 FR-ANO-01/02、DR-08、AT-11 的离线部分。例子只使用合成数据。在 `backend` 下执行 `./mvnw -Dtest=AnomalyReplayTest test` 即可重放。

## 从一条判断看输入

[AnomalyReplayTest](../../backend/src/test/java/com/aisecurityloganalyzer/anomaly/AnomalyReplayTest.java) 构造同一来源的 31 个连续五分钟窗口，最后一个窗口开始于 2026-12-15 00:00 UTC。前三十窗的 SSH 失败量重复 2、3、4 各十次，当前窗为 8。三项计数分别评分，输出如下。

| 指标 | 当前 | 历史均值 | 样本标准差 | Z | 结果 |
|---|---:|---:|---:|---:|---|
| SSH 失败量 | 8 | 3 | 0.830 | 6.021 | ANOMALY |
| HTTP 请求量 | 20 | 21 | 0.830 | -1.204 | NORMAL |
| HTTP 4xx 量 | 1 | 1 | 0 | 空 | ZERO_VARIANCE |

SSH 的离差平方和为 20，样本标准差为 √(20/29)。当前比均值多 5 次，5 除以标准差约为 6.021。这个数只描述相对历史的偏离，不能直接解读为攻击概率或风险等级。

## 五个实现要点

1. **事件时间与可见时间分开。** [CountWindow](../../backend/src/main/java/com/aisecurityloganalyzer/anomaly/CountWindow.java) 只接收上游已判为 COUNTED 的最小投影。按来源和事件时间选取 UTC 半开窗，同一事件 UUID 去重，只读取修订发布时已经计入的事件。HTTP 400 和 499 同时增加请求量与 4xx 量。身份相同但内容冲突会拒绝计算。
2. **覆盖由上游证明。** 仅在确认覆盖且已封窗时调用 `complete`。完整但无事件记为 COMPLETE_ZERO。只有 SSH 成功的窗是 COMPLETE，三项计数仍为零。MISSING 和 INCOMPLETE 没有计数，缺失绝不能降低历史均值。手动导入不提供覆盖证明。
3. **历史快照按时点选择。** [ZScore.evaluate](../../backend/src/main/java/com/aisecurityloganalyzer/anomaly/ZScore.java) 先按来源、完整策略、时间范围及 `availableAt ≤ asOf` 筛选。每窗选最高可见修订，再排除不完整窗，最后把当前窗和历史分开。若后来发现采集故障，最新修订可以撤销旧窗的资格。结果保存不可变、按时间排序的历史和当前修订，可按原时点复算。
4. **先用整数相减。** 令 S 为总和、Q 为平方和、n 为样本数。样本方差等于 `(nQ − S²) / (n(n−1))`，观测差值等于 `(nx − S) / n`。先用 BigInteger 算分子，再转 double 做除法和开方。若一开始就转 double，接近 Long.MAX_VALUE 的相邻计数可能变成相同值。均值展示仍受浮点精度限制，复算应取原始计数。
5. **版本化策略和纯函数。** [BaselinePolicy](../../backend/src/main/java/com/aisecurityloganalyzer/anomaly/BaselinePolicy.java) 的默认版本为 `counts-v1`，窗口分钟数须整除一天。算法 `count-z-v1` 回看七天，样本少于 30 或标准差不超过 1e-9 时返回空分数和原因。可评分时只有 Z ≥ 3 标记异常。参数可在 Java 调用时替换，尚未暴露运行时配置。

## 测试与取舍

[窗口测试](../../backend/src/test/java/com/aisecurityloganalyzer/anomaly/CountWindowTest.java) 覆盖去重、状态码、时间边界及无效输入。[评分测试](../../backend/src/test/java/com/aisecurityloganalyzer/anomaly/ZScoreTest.java) 覆盖冷启动、七天边界、阈值、极大值、乱序、冲突、跨来源、策略隔离和撤销修订。合成回放把两个步骤串起来。

在 backend 下执行 `./mvnw -o -B -ntp -Pcoverage verify`，94 项全部通过，其中新增 12 项。JaCoCo 的 anomaly 包覆盖 112/112 行、121/130 分支。根目录 `python3 backend/scripts/check-core.py` 的 10 套隔离集成通过（49.9 秒），验证原业务未出现已测回归。统计模块本身没有数据库接入。

按单窗去重需保存该窗的事件 ID 和投影。对 r 条可见修订和 w 个不同窗口，修订筛选与排序约为 O(r log(w+1))，存储为 O(r+w)。默认最多 2016 个历史窗，修订数量仍由调用方控制。纯函数便于复现，但输入范围、保存期限及运行诊断需在 ANO-001B 接入时验证。这里的结果只验证算法行为，尚未完成标签评估、告警、自动分析和实际采集覆盖。

## 独立练习

写一个回放用例，让一个高计数历史窗在评分一分钟后被标记为不完整。分别计算两个时点的样本量与均值，再按第一个时点重放。断言第一次的快照完全不变。

## 面试自检

- 为什么不能把缺失的五分钟窗补成零？
- 如果先过滤完整性再选最高修订，会产生什么偏差？
- 为什么样本方差使用 n−1，只有一个样本时如何表示结果？
- 一个恒定基线出现大幅上升，为什么仍可能由固定规则发现？
- 如果以后接入 HTTP 4xx 比例，哪些输入需要新增分母校验？

建议提交信息 `feat(anomaly): score versioned count windows against historical baselines`
