# HTTP 请求频率告警与资源压力

来源：AI Security Log Analyzer 原创合成语料。许可：CC BY 4.0。

## 概念与异常原因

应用层资源压力可能表现为连接积压、响应变慢和错误率上升。RULE-HTTP-001 在同一来源和源 IP 的 1 分钟 UTC 窗内累计 120 次请求时告警。计数涵盖成功与失败，无论背后是突发访问、重试还是异常自动化。

## 调查与误报

按事件时间对比请求数、延迟、响应状态分布和主要脱敏路由，核查是否同时发生缓存失效、发布或依赖抖动。合成情景中，发布后代理地址在一分钟内出现 120 次请求，但大多是成功的健康检查，服务耗时保持稳定。共享网关可能把许多客户端合并到同一个源 IP，固定窗还可能把短时活动切到两个窗口。

## 处理与缓解

在服务负责人确认影响后，结合容量和基线调整入口限流及客户端退避。将基础健康检查与高成本请求分别观察，监控限制触发后的错误与可用性。进行负载回放前先在隔离环境约定窗口和停止标准。

## 参考

- [Application Layer Denial-of-Service Attacks and Defense Mechanisms · ACM Computing Surveys](https://doi.org/10.1145/3448291)
- [OWASP API Security · 资源消耗](https://devguide.owasp.org/en/07-training-education/07-api-top-ten/)
