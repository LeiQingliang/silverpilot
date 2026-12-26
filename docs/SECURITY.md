# 安全设计、审计范围与剩余风险

本文件记录已实现控制和仍需外部基础设施完成的事项。它不是“零漏洞”声明，也不能替代独立渗透测试、合规评估或生产安全运营。

## 1. 威胁与控制矩阵

| 风险 | 当前控制 | 验证方式 | 剩余风险 |
| --- | --- | --- | --- |
| 弱密码存储 | 种子库使用 BCrypt cost 12；启动迁移旧明文并幂等更新 | 单元测试 + 容器库检查 60 字符 BCrypt | 演示密码公开，生产必须删除/改密并增加密码策略 |
| JWT 伪造或过期 | HMAC256、签发方、有效期、账号状态与会话版本校验，启动拒绝短于 32 字符的密钥 | `JWTInterceptor` 与 `AccountLifecycleTests` | 暂无单令牌撤销列表和自动密钥轮换服务 |
| 越权/IDOR | 每次请求按 JWT userId 查库；角色与资源所有权在业务入口校验 | Controller/Service 测试与 Agent ownership 用例 | 自定义授权代码需要持续做端点级回归 |
| 暴力登录/验证码滥用 | IP + 规范化账号窗口限流；Redis TTL + 原子 GETDEL 一次性验证；发放故障时有界本地降级 | 单元测试 + 真实 Redis/凭据/JWT smoke | 多实例且 Redis 故障时已发放的本地验证码不能跨实例验证 |
| CSRF | 不使用 Cookie 会话；JWT 由 JS 以 Header 发送；CORS 不允许凭证 | 配置审计 | 一旦改为 Cookie 认证必须引入 CSRF Token/SameSite |
| CORS | 明确 origin allowlist、有限方法/Headers、`allowCredentials=false` | 配置与响应头检查 | 生产域名必须显式配置，禁止通配符 |
| SQL 注入/误操作 | MyBatis 参数绑定；动态条件使用 MyBatis-Plus Lambda 列引用；分页上限 100；全表更新/删除由 BlockAttack 拦截 | Mapper 合约、拦截器配置与全量集成测试 | 新增 XML 时仍需禁止 `${}` 接收用户输入；批量维护必须提供明确条件 |
| XSS/点击劫持 | Vue 默认转义；Nginx CSP、`nosniff`、`DENY`、Referrer/Permissions Policy | Docker HTTP Header 验收 | CSP 仍允许 inline style 以兼容 Element Plus，应逐步收紧 |
| 文件上传 | 仅 staff、类别 allowlist、大小限制、UUID 文件名、规范化路径；图片解码验证 | `FileUploadUtils` 审计 | PDF/Office/视频无恶意内容扫描；生产应使用隔离对象存储 |
| 路径穿越 | 不使用原始文件名保存；目标 normalize 后必须位于 base path | 代码审计 | 静态资源目前由应用提供，生产需独立下载域与内容策略 |
| 密钥泄露 | 仅环境变量/被忽略本地文件；前端无模型 Key；日志不保存 Prompt/附件 | Git staged secret scan | 聊天中曾公开过的 Key 应立即在供应商侧轮换 |
| Prompt 注入/数据外带 | 系统协议、敏感模式拒绝、PII 脱敏、工具 allowlist、JWT 所有权 | 安全单测 + injection/secret 评测 | LLM 防注入不是绝对保证，敏感业务仍需人工确认 |
| 未授权 Agent 写入 | 写工具只产生 `PENDING`；随机令牌、所有权、TTL、原子抢占、幂等 | `AgentActionServiceTests` + 在线取消/确认冒烟 | 生产需增加高风险动作分级审批和通知 |
| MCP 越权 | 独立高熵 API Key；只读非个人工具；不复用模型/JWT secret | MCP 测试与 smoke | 云端需 HTTPS、网关限流、密钥轮换与来源限制 |
| 依赖漏洞 | npm audit、Docker Scout、OWASP 镜像缓存 + 强制离线 Dependency-Check、固定运行镜像版本 | Java SCA 报告与 `docs/VALIDATION_REPORT.md` | 扫描结果会随时间变化，必须在 CI/发布前刷新并复扫 |

## 2. 身份与授权

- [后端路由](../SourceCode/cecsmsServe-springboot/src/main/java/com/cecsmsserve/util/JWTInterceptorConfig.java)默认要求会话验证，注册、登录、验证码、静态资源、基础健康与信息端点等按清单处理。MCP 有独立鉴权。[Railway 公网入口](../deploy/railway/nginx.conf.template)只转发指定的健康检查路径，阻止外部访问 MCP 和其他管理端点。
- `JWTInterceptor` 接受标准 `Authorization: Bearer`，兼容旧前端 `token` Header；
- token subject 仅作为用户 ID，每次请求重新从数据库读取用户与角色，避免信任客户端 `roleId`；
- 角色：管理员 `1`、社区工作者 `2`、医生 `3`、普通用户 `4`；
- 用户资料、健康报告、服务/助餐订单和活动报名按角色或所有权检查；
- Agent 工具不接受可改变身份的 `userId` 参数。

当前项目使用轻量自定义 JWT Interceptor，而不是完整 Spring Security FilterChain。这减少了迁移对原业务的破坏，但也意味着新增端点必须显式设计角色与所有权规则；生产扩展时建议迁移到集中式声明授权并补充契约测试。

## 3. 密码与种子数据

`database/a_old.sql` 仅包含 BCrypt 哈希。`LegacyPasswordMigration` 用于升级已有本地卷中的旧明文，更新带旧值条件以避免并发覆盖，并可通过 `CECSMS_MIGRATE_LEGACY_PASSWORDS=false` 关闭。

[公开演示站](../README.md#在线体验)允许共享账号查看演示数据和使用受限 AI 问答。该环境在服务端启用只读策略，限制资料返回并禁止共享账号确认写操作。管理员演示界面不授予共享账号完整管理权限。新建环境需单独核对只读策略和账号范围。接入真实业务前应移除共享身份和种子用户，启用独立管理员账号，评估强密码、锁定与多因素认证策略。

新密码须至少 8 个字符且 UTF-8 编码最多 72 字节，旧演示账号登录仍兼容 6 个字符。登录只返回必要身份信息及会话令牌。服务端逐次核验账号状态和会话版本，停用账号、修改密码或角色会使原会话失效。

登录和注册共用浏览器 Web Crypto 生成的 16 字节随机挑战标识。浏览器无法取得安全随机数或验证码图片加载失败时，表单阻止提交并提示重试。挑战标识只用于定位验证码，答案由服务端使用 `SecureRandom` 生成并一次性校验。生成部署密钥时应使用独立的高熵随机值。仅满足长度约束不足以保证密钥质量。

## 4. API 与浏览器边界

后端所有响应设置：

```text
X-Content-Type-Options: nosniff
X-Frame-Options: DENY
Referrer-Policy: strict-origin-when-cross-origin
Permissions-Policy: camera=(), geolocation=(), microphone=(self)
Content-Security-Policy: default-src 'none'; ...
```

HTTPS 请求额外设置 HSTS；登录、Agent 和 MCP 响应设置 `Cache-Control: no-store`。Nginx 前端有适合 SPA 的 CSP，并仅允许同源脚本、连接和资源。

开发环境 CORS 默认只允许 `localhost/127.0.0.1:8081`。Docker 全栈根据配置只允许 `8082`。不要在生产配置 `*`。

组合拓扑中的 Nginx 是边缘入口，会用真实 TCP 连接地址覆盖客户传入的 `X-Forwarded-For`；容器后端才开启 native forwarded-header 解析。如果在它前面增加云负载均衡，需要以明确网段配置 Nginx `real_ip`，不得相信任意客户提供的转发 Header。

## 5. 数据、日志与 AI 隐私

- `agent_run` 不保存原始问题、模型回答、图片或思维链；
- `agent_action` 在终态清除原始工具参数；
- 日志包含 request ID、状态和必要错误，不应打印 Authorization、Provider response body 或完整个人健康数据；
- 外部模型请求前对身份证、手机号、邮箱进行脱敏，并阻止疑似密钥/私钥文本；
- 健康报告 AI 分析只有报告本人、医生或管理员可以调用。

若用于真实养老服务，还需要完成个人信息影响评估、最小必要字段、授权/撤回机制、数据保留与删除、跨境传输评估、供应商数据处理协议和审计访问流程。

## 6. 容器安全

- MySQL、Redis、后端和前端端口只绑定 `127.0.0.1`；
- Redis 启用密码与 AOF；数据库和上传使用命名卷；
- 后端/前端运行阶段使用非 root 用户；
- 后端在 Ubuntu 26.04 LTS 根文件系统中移除未使用且存在已修复 CVE 的 Pebble helper，再压平最终运行层，避免被删除内容残留在历史层；
- Nginx 使用固定的 `1.30.9-alpine3.24-slim` stable 版本，减少运行包；
- MySQL 基于官方 `9.7.4.1` LTS，移除未使用的 `mysql-shell`，并用 Go 1.27.5 重编译仅用于降权的 `gosu`，最终镜像压平并保留官方 entrypoint 契约；
- Redis 8.2.13 Extended 使用官方源码 SHA-256 校验构建，最终层固定 Alpine 3.24.4 并升级安全修复；入口脚本只修正 `/data` 权限，随后以 UID 999 启动 Redis；
- Compose 不包含真实密钥，变量由被忽略的 `.env.docker` 注入；
- 健康检查和 `depends_on.condition=service_healthy` 约束启动顺序。

本地 Compose 网络不应直接当作互联网生产边界。上线前仍需只开放 HTTPS、禁止数据库/Redis 公网端口、使用托管密钥、镜像签名/SBOM、只读根文件系统评估与运行时监控。

## 7. 扫描与报告

[CodeQL](../.github/workflows/codeql.yml) 在主分支提交、以主分支为目标的合并请求以及每日 UTC 18:23 检查 Java 和 JavaScript。定时检查取默认分支，实际运行时间取决于 GitHub 调度。发布前核对两种语言的最新检查结果。仓库长期不活跃时，请检查计划任务是否仍启用。

属性测试使用固定种子，失败后应保存经过脱敏的最小样例并加入回归测试。静态或动态检查中确认可利用且影响达到中等或以上的问题须及时处理，修复和复验完成前暂停受影响版本的发布。若涉及未公开漏洞，按第 8 节的方式私密跟进。

可复核的扫描结果记录在 [VALIDATION_REPORT.md](VALIDATION_REPORT.md)。扫描时间点之后新披露的 CVE 不会自动反映在旧报告中；每次发布前至少重跑：

```powershell
cd SourceCode\cecsmsui-vue
npm audit --json

docker scout cves --only-severity critical,high silverpilot-backend:latest
docker scout cves --only-severity critical,high silverpilot-frontend:latest
docker scout cves --only-severity critical,high silverpilot-mysql:9.7.4.1
docker scout cves --only-severity critical,high silverpilot-redis:8.2.13
```

Java SCA 使用 `scripts/invoke-dependency-check.ps1` 分离有界镜像更新与强制离线扫描；缓存必须通过时间、版本和 SHA-256 验证。更新超时且没有 168 小时内的已验证缓存时必须失败，不能写成通过。完整设计与维护规则见 [Java 依赖漏洞扫描](JAVA_DEPENDENCY_CHECK.md)。

## 安全评审清单

评审时先选一个具体操作，说明谁可以发起、服务端如何决定是否允许，以及失败后应保留什么状态。以下问题对应 [OpenSSF 的安全设计原则](https://www.bestpractices.dev/en/criteria/0?details=true#know_secure_design)。上面的风险矩阵列出常见错误、应对办法与验证范围。

| 设计原则 | 用 SilverPilot 核对 |
| --- | --- |
| 机制简明 | 网页和 AI 的同一项业务是否共用服务端校验，避免两套规则逐渐偏离？ |
| 默认安全 | 无法确认身份、权限或操作状态时，是否拒绝写入？ |
| 逐次鉴权 | 创建待确认操作后，确认与取消时是否再次核实当前用户和资源归属？ |
| 公开设计 | 即使代码和接口公开，访问控制是否仍依赖受保护、可轮换的凭据？ |
| 权限分离 | 涉及用户数据的变更是否同时需要合法身份、资源权限和对应的操作确认？ |
| 最小权限 | 演示账号、普通用户、管理人员和只读工具是否只获得必要权限？ |
| 减少共享 | 会话、临时文件和缓存记录是否按用户或特定操作隔离？ |
| 易于使用 | 用户能否分清预览、等待确认、已执行和失败，能否在执行前取消？ |
| 限制攻击面 | 新服务是否只开放必需的入口，数据库和缓存是否保留在私网？ |
| 允许列表校验 | 服务端是否限制可选的工具、参数、状态转换和上传类别？ |

在评审记录中写下涉及的代码、对应测试和仍需验证的行为。代码和测试可以说明项目如何防范常见错误，个人知识项仍由主力开发者本人确认。

## 8. 漏洞报告

不要在公开 Issue 中粘贴真实凭据、用户数据或可直接利用的生产细节。请按根目录 [`SECURITY.md`](../SECURITY.md) 使用 GitHub Private Vulnerability Reporting；支持版本、报告内容和尽力而为的响应目标均以该策略为准。
