# AUTH-001 学习笔记 · Spring Security 与 PostgreSQL 会话

## 一次请求经过哪些组件

Spring Session 的 Servlet Filter 先把原生 `HttpSession` 接口接到 PostgreSQL。Spring Security 的 Filter Chain 随后从会话恢复 `SecurityContext`。账号检查过滤器在 CSRF 与角色判断之前校验账号是否启用、权限版本是否相同，以及是否已超过 8 小时。通过过滤器后才进入日志或告警控制器。[过滤器配置](../../backend/src/main/java/com/aisecurityloganalyzer/auth/security/AuthSecurityConfiguration.java) · [账号检查](../../backend/src/main/java/com/aisecurityloganalyzer/auth/security/SessionAccountFilter.java)

`SecurityContext` 是当前请求的安全上下文，`Authentication` 是其中的认证结果。Spring Security 的用户名密码过滤器从表单构造待认证对象，认证提供者通过 `UserDetailsService` 查询用户名，再交给 `PasswordEncoder.matches` 校验。认证成功的对象包含 principal 和角色，密码哈希会从 principal 中清除。当前用户接口从这个 principal 读用户名和角色。[账号加载](../../backend/src/main/java/com/aisecurityloganalyzer/auth/application/AccountCredentials.java) · [Principal](../../backend/src/main/java/com/aisecurityloganalyzer/auth/application/AccountPrincipal.java) · [AuthController](../../backend/src/main/java/com/aisecurityloganalyzer/auth/api/AuthController.java)

`hasRole("ADMIN")` 查找的权限名是 `ROLE_ADMIN`。当前 ADMIN 和 ANALYST 可调用相同的合成日志业务接口，使用只读管理员接口验证角色不足的 403。前端路由保护改善访问体验，真正的权限检查在服务端。[前端路由](../../frontend/src/app/router.tsx)

## BCrypt 怎么验证密码

初始管理员创建时，`BCryptPasswordEncoder.encode` 生成随机盐并将盐、成本和结果写入同一个编码字符串。登录时 `matches` 根据保存的盐和成本重新计算。相同密码多次编码通常产生不同结果，因此不能通过重新调用 `encode` 再直接比较两个字符串。成本因子设置为 12，成本提高会增加尝试密码的计算开销，同时提高每次正常登录的 CPU 消耗。密码长度按 UTF-8 字节约束，因为 BCrypt 的输入上限是 72 字节。[密码编码配置](../../backend/src/main/java/com/aisecurityloganalyzer/auth/security/PasswordConfiguration.java) · [本地初始化](../../backend/src/main/java/com/aisecurityloganalyzer/auth/application/AdminBootstrap.java)

用户记录及权限均由 JdbcClient 参数化查询。本地初始化以事务保存新用户及 ADMIN 角色，唯一用户名保证重启时不会覆盖同名记录。[Repository](../../backend/src/main/java/com/aisecurityloganalyzer/auth/repository/UserAccountRepository.java) · [认证 SQL](../../backend/src/main/resources/sql/auth)

## Cookie 与服务端 Session

浏览器保存的是会话 ID。数据库保存会话的有效期和属性，每次请求携带 Cookie，后端据此恢复认证状态。Cookie 设置 `HttpOnly`、`SameSite=Lax` 与仅当前主机的作用域。HTTPS 请求使用 `Secure`，本机 HTTP 用于开发，前端无需把认证凭据写入 LocalStorage。

登录成功时换发 ID，防止攻击者预先固定匿名会话 ID 后接管登录。注销删除当前会话，旧 ID 即使被重放也无法取回属性。会话空闲过期时间为 30 分钟，登录时间属性用于判断 8 小时上限。角色、密码或启用状态变化时，触发器在同一数据库事务递增账号版本。旧会话在下一次请求时被拒绝并销毁。这种方式每次认证请求多一次按主键读取，换来下一次请求即可看到已提交的撤权。[V004 迁移](../../backend/src/main/resources/db/migration/V004__user_accounts_and_sessions.sql)

## CSRF 在阻止哪种请求

Cookie 会被浏览器自动附带到适用的请求上。CSRF 防护要求执行写入操作的页面先从同源接口读取 Token，再放进请求头。Spring Security 在会话中保留预期值，核对请求头中的值后才允许写操作。同源策略限制其他站点读取 Token，`SameSite=Lax` 进一步限制跨站携带 Cookie。登录接口同样需要 Token，防止第三方将受害者登录到攻击者账号。登录和注销会清理旧 Token，前端写请求开始时重新获取。多一次本地请求的代价换取了较简单的 Token 更新逻辑。[前端 HTTP 客户端](../../frontend/src/shared/api/http-client.ts) · [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html)

## 验证与复习

- 按 README 配置独立的合成测试库，运行认证脚本。对照 401（未登录、无效密码、旧会话）和 403（角色不符或 CSRF 不通过）的断言。[认证 HTTP 测试](../../backend/scripts/check-auth.py)
- 在浏览器开发者工具中查看登录的 `Set-Cookie`，比较登录前后的会话 ID。想一想，同源页面为什么可以拿到 CSRF Token，脚本为什么读不到会话 Cookie。
- 找到将角色关系变化转成 `auth_version` 变化的触发器。试解释如果只在登录时查询角色，已登录的 ANALYST 在被撤权后还能访问多久。
- 解释登录时轮换 ID、注销时删除会话和限制绝对时长分别处在哪个组件，三项措施各自影响哪些请求。
