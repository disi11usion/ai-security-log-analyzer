# DATA-001 公开日志测试样本

## 源码入口

- [datasets/logs/README.md](../../datasets/logs/README.md)：样本说明、导入约定、脱敏与许可。
- [datasets/logs/manifest.json](../../datasets/logs/manifest.json)：来源、哈希和预期告警。
- [datasets/logs/tools/build_samples.py](../../datasets/logs/tools/build_samples.py)：从固定上游版本重建样本。
- `backend/src/test/.../demo/ingestion/PublicLogSamplesTest.java`：不连数据库的解析与规则回归。
- [backend/scripts/check-public-samples.py](../../backend/scripts/check-public-samples.py)：HTTP 端到端回放。

## 核心要点

1. **真实数据补的是“分布”，合成数据补的是“边界”**。Loghub 带来真实攻击节奏、大量无关行和同一 IP 跨窗口持续攻击；合成数据精确构造 119/120、跨分钟边界这种公开数据里碰不到的情况。两者互补，不互相替代。
2. **测试预期要有独立的计算来源**。告警窗口先用一份独立 Python 正则实现算出，再让 Java 测试用生产解析器重算，两边一致才写入 manifest。如果只用被测代码生成预期值，测试只能证明“代码和自己一致”。
3. **脱敏要保持分析语义**。IP 映射必须一对一且在文件内稳定，否则按 (来源, IP, 窗口) 分组的告警会合并或分裂。映射目标用 RFC 5737 文档地址，保证不会碰到真实主机。反向解析主机名会内嵌 IP，要整体替换，只替换 IP 字面量会漏。
4. **可复现靠“固定版本 + 哈希”**。上游 URL 固定到提交 SHA，脚本拒绝哈希不符的输入，输出哈希写进 manifest。上游以后改动文件，构建会直接失败，而不是悄悄产出不同样本。
5. **导入约束决定样本形态**。每批 100 行 / 64 KiB、同来源按时间顺序、5 分钟迟到容差，所以样本必须排好序，回放脚本按序切批并用确定性的幂等键，重跑不会重复入库。

## 测试设计与实际结果

- 单元层：3 个测试分别锁定 SSH 解析计数和 13 个告警窗口，Nginx 4 个 4xx 窗口（含恰好 20 次的边界），合成样本 1 个洪泛窗口和两个反例。`./mvnw test` 97 项全部通过。
- 端到端：PostgreSQL 18.7 + pgvector 0.8.6 空库回放，计入事件数、迟到 0、未来 0、告警与 manifest 完全一致，重复运行结果不变。项目基线是 PG 19，本次环境较低，结论需在基线环境复验。

## 练习

给 `synthetic` 再加一组场景：同一 IP 在 5 分钟窗口内产生 19 次 404 和 1 次 500，确认 RULE-HTTP-002 不告警。先改 `build_samples.py`，再更新 manifest 与 Java 测试的预期值。提示：先想清楚 500 落在哪个 `StatusRange`。

## 面试题

1. 为什么测试数据的预期值不能由被测代码本身生成？
2. 对日志做假名化时，哪些字段必须保持一致映射？为什么不能随机替换？
3. 固定窗口和滑动窗口在 140 次 / 20 秒跨分钟边界的场景下结果有何不同？各自的成本是什么？
4. 引入第三方数据集时要检查哪些许可条款？“仅限研究用途”对开源作品集意味着什么？
5. 幂等键为什么要由内容哈希和批次序号确定性地生成？

## 局限

样本只覆盖固定规则，统计检测需要 LOG-003B 的覆盖证明。没有通用 JSON 日志样本。Loghub 许可限研究或学术用途。

## 建议提交信息

```
test(datasets): add sanitized Loghub/Elastic log samples with expected alerts
```
