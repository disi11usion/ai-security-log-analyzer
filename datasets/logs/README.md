# 日志测试样本（DATA-001）

本目录提供三份可直接导入的日志样本，用来回归解析器和三条固定规则。两份来自公开数据集并做了脱敏，一份是合成数据，只补公开数据覆盖不到的场景。[manifest.json](manifest.json) 记录每份文件的来源、哈希、导入方式和预期告警，是本目录的权威清单。

| 样本 | 来源与许可 | 行数 | 解析 | 预期固定规则告警 |
|---|---|---:|---|---|
| [loghub-openssh](loghub-openssh/openssh-2k.sanitized.log) | [Loghub](https://github.com/logpai/loghub) `OpenSSH_2k.log`，Loghub 许可（见下文） | 2,000 | 接受 518 / 拒绝 1,482 | RULE-SSH-001 × 13 |
| [elastic-nginx](elastic-nginx/nginx-access-1200.sanitized.log) | [elastic/examples](https://github.com/elastic/examples) `nginx_logs` 第 36,001–37,200 行，Apache-2.0 | 1,200 | 接受 1,200 | RULE-HTTP-002 × 4 |
| [synthetic](synthetic/nginx-request-flood.log) | 本项目生成 | 409 | 接受 409 | RULE-HTTP-001 × 1 |

## 每份样本覆盖什么

- **loghub-openssh**。真实实验室 SSH 服务器在约 4 小时内收到的暴力破解流量，含 `Failed password`、`invalid user`、一次 `Accepted password`，以及大量会话、PAM、断开和 `Failed none` 行。解析器只接受密码和公钥认证结果，其余 1,482 行按设计拒绝，可用来检查导入回执中的逐行错误。13 个告警窗口覆盖从刚到阈值（6 次）到 141 次的不同强度，同一 IP 跨相邻窗口持续攻击的情况也有。
- **elastic-nginx**。2015 年一台下载服务器的 Nginx Combined 日志，以 404 和 304 为主。4 个 4xx 告警窗口中有一个恰好 20 次，正好验证 `>=` 阈值边界。另外有 5 个“IP + 窗口”组合有 15–19 次 4xx，用来验证接近阈值时不误报。请求频率始终远低于 120 次/分钟，所以 RULE-HTTP-001 不会触发。
- **synthetic**。公开 Nginx 样本里找不到 120 次/分钟的请求洪泛，因此生成了三组流量：`192.0.2.10` 在一个对齐分钟内 150 次请求，产生告警；`192.0.2.20` 发 119 次，比阈值少一次；`192.0.2.30` 在 20 秒内发 140 次，但被分钟边界切成 70 + 70，按固定窗口设计不告警。最后这组用来展示固定窗口的已知局限，并不是缺陷。

## 导入方式

导入接口每批最多 100 行、64 KiB，每个来源必须按时间顺序导入，否则早于水位 5 分钟以上的事件会被标为 `TOO_LATE`。三份文件都已按时间排序，按 100 行切分后依次提交即可。

- SSH 样本使用传统 syslog 时间戳，没有年份和时区。Loghub 没有公布采集年份，本项目统一约定导入参数为 `year=2025&zone=Asia/Shanghai`（服务器名 LabSZ 推测位于深圳）。预期告警窗口按这个约定计算，换参数后窗口会整体平移。
- Nginx 样本的时间戳带 UTC 偏移，不需要额外参数。
- 每份样本使用独立的来源键（见 manifest 的 `sourceKey`），避免水位互相影响。
- 两份 Nginx 样本的时间在过去，SSH 样本在 2025 年，都不会触发 `FUTURE_EVENT_TIME`。

自动回放脚本会按上面的规则切批、带确定性的 `Idempotency-Key` 提交、等待检测完成，再把告警列表与 manifest 比对。重复运行会命中同一批次，不会重复入库。数据库必须是空的测试库：

```sh
AUTH_TEST_USERNAME=... AUTH_TEST_PASSWORD=... \
  python3 backend/scripts/check-public-samples.py --port <port>
```

不连数据库时，`PublicLogSamplesTest` 用生产解析器和 `DetectionRule` 定义直接重算告警窗口，随 `./mvnw test` 运行。

## 脱敏

原始 Loghub 数据**未做任何匿名化**，包含真实客户端 IP、反向解析主机名和实验室账号。处理规则如下，由 [tools/build_samples.py](tools/build_samples.py) 实现：

- 每个 IPv4 地址按首次出现顺序映射为固定的 RFC 5737 文档地址（`203.0.113.0/24`、`198.51.100.0/24`、`192.0.2.0/24`），同一地址在文件内保持一致，告警分组不受影响。SSH 样本 30 个地址，Nginx 样本 122 个。
- SSH 中 `getaddrinfo for <主机名>` 和 `rhost=<主机名>` 的主机名常内嵌 IP（如 `customer-1-2-3-4-sta...`），整体替换为 `host-N.example.invalid`，共 6 个。
- 唯一一次成功登录的实验室账号改为 `labuser`。
- 攻击者尝试的用户名（root、admin、oracle 等）、主机名 LabSZ、端口、进程号和 User-Agent 保留，它们不指向个人，且对调查有用。
- 生成后检查过：输出中不含任何原始 IP，也不含原始反向解析域名。

本目录不保存任何原始上游文件。

## 复现

构建脚本只读本地文件，并拒绝 SHA-256 与固定上游版本不一致的输入：

```sh
mkdir -p /tmp/upstream
curl -fL -o /tmp/upstream/OpenSSH_2k.log \
  https://raw.githubusercontent.com/logpai/loghub/dd61d0952749ee7963bde24220d1be5ede023033/OpenSSH/OpenSSH_2k.log
curl -fL -o /tmp/upstream/nginx_logs \
  "https://raw.githubusercontent.com/elastic/examples/6d86454ebb7a850bcd7e80abe86fe683370018a6/Common%20Data%20Formats/nginx_logs/nginx_logs"
python3 -I datasets/logs/tools/build_samples.py \
  --openssh /tmp/upstream/OpenSSH_2k.log --nginx /tmp/upstream/nginx_logs
```

输出哈希应与 manifest 一致。

## 许可

- **Loghub**：数据集可免费用于研究或学术工作，任何使用或分发都要注明仓库地址并引用 Zhu et al., *Loghub: A Large Collection of System Log Datasets for AI-driven Log Analytics*, ISSRE 2023，且所有副本须附带许可声明。完整声明见 [loghub-openssh/LICENSE](loghub-openssh/LICENSE)。本项目是学习和作品集项目，若将来用于商业用途，需要重新评估或移除该样本。
- **Elastic examples**：Apache-2.0。许可全文和修改说明见 [elastic-nginx/LICENSE](elastic-nginx/LICENSE) 与 [elastic-nginx/NOTICE](elastic-nginx/NOTICE)。
- **合成样本和构建脚本**：随本项目许可。

## 局限

- 统计检测（ANO-*）需要连续覆盖证明和至少 30 个历史窗口，属于 LOG-003B 范围。这些样本导入后只验证固定规则，不会产生统计告警。
- 没有 JSON 通用日志样本，因为当前 JSON 接口只接收合成的 SSH 失败事件。
- 计划内的 SecRepo（CC BY 4.0）和 Zenodo 上的大型 Web 访问日志，因当前构建环境网络不可达未纳入，可在本机按同样流程补充。
