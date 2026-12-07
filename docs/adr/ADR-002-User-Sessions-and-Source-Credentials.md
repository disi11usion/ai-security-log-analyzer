# ADR-002 — 人类会话与日志源凭据

- 日期 2026-12-06
- 状态 Accepted，2026-12-06 负责人确认服务端会话
- 追踪 FR-AUTH-01～04、NFR-SEC-01/02/04、AT-01

## 背景

MVP 是同源浏览器应用。登出、账号禁用和角色调整需要让旧会话失效。采集客户端只向绑定的来源写入，并需要独立轮换或撤销。两类身份使用不同的信任入口。

## 决定

- 人类登录使用 Spring Security 与 PostgreSQL 服务端会话，候选实现为 Spring Session JDBC。Cookie 携带随机会话标识。登录轮换标识，注销销毁服务端会话并清除 Cookie，状态变更请求验证 CSRF。
- 受保护请求对照数据库验证账号启用状态与权限版本。禁用、重置密码和角色调整增加账号版本，下一次请求时使旧会话失效。鉴权存储不可用时拒绝受保护操作。
- 机器入口使用来源限定的高熵 Bearer 凭据。固定 ID 用于查找，独立服务端密钥对随机秘密计算 HMAC。轮换原子替换，撤销后的新请求被拒绝，接收事务复核来源启用与凭据状态。
- 登录失败、账号和权限变更、轮换及撤销进入审计。测试覆盖无凭据、角色越权、跨来源提交、注销后重放、浏览器和机器凭据互用及 CSRF 缺失。

## 取舍

服务端会话使注销和撤销可用一次数据库查询判定，代价是每个受保护请求需要访问会话或账号状态，Cookie 写操作需要 CSRF 防护。JWT 方案仍可满足需求，但仅使用短有效期会留下撤销空档，为即时撤销引入令牌版本或撤销存储后也需要服务端状态。本应用已依赖 PostgreSQL，预计可在同一故障域承担会话存储。

SRS 已同步。INIT-005 确定会话清理、账号版本和凭据存储，INIT-008 核验 Boot、Security 与 Session 的稳定兼容组合。

[Spring Session JDBC](https://docs.spring.io/spring-session/reference/configuration/jdbc.html) · [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html) · [Spring Security Logout](https://docs.spring.io/spring-security/reference/servlet/authentication/logout.html)
